package com.yq.travel.agent.knowledge;

import com.yq.travel.agent.common.AgentLogPolicy;
import com.yq.travel.agent.knowledge.TravelVectorSearch.Candidate;
import com.yq.travel.dao.visitor.TravelEvidenceDAO;
import com.yq.travel.dao.visitor.TravelEvidenceDAO.Hit;
import com.yq.travel.entity.dto.visitor.Evidence;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.yq.travel.agent.common.AgentLogPolicy.evidence;

/** 先用向量检索找相关记录的编号，再从 MySQL 读取已发布的问答或文档原文。精确 FAQ 直接查 MySQL。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeService {

    private final TravelEvidenceDAO dao;

    private final TravelVectorSearch vectors;

    private boolean logDetails;

    /** 与对话明细使用同一开关，独立构造时默认不记录原文。 */
    @Autowired
    void configureLogging(Environment environment) {
        logDetails = AgentLogPolicy.detailsEnabled(environment);
    }

    /**
     * 直接用用户的原问题查本地 FAQ，不联网。明细日志只显示已发布的标准问答，不另存用户原话。
     *
     * @param question 本轮问题
     * @return 命中时返回已发布答案，否则返回 null
     */
    public Evidence exact(String question) {
        long started = System.nanoTime();
        log.info("开始在本地知识库精确匹配 FAQ");
        try {
            Hit hit = dao.findExactFaq(question);
            log.info("本地知识库 FAQ 精确匹配完成，{}，耗时{}ms", hit == null ? "未命中" : "已命中", elapsedMs(started));
            return hit == null ? null : faq(hit, "精确FAQ");
        } catch (RuntimeException ex) {
            log.warn("本地知识库 FAQ 精确匹配失败，异常类型{}，耗时{}ms", ex.getClass().getSimpleName(), elapsedMs(started));
            throw ex;
        }
    }

    /**
     * 把问题转成向量，先找相似 FAQ。没有合适的答案且知道城市时，再找该城市的攻略文档。
     *
     * @param query 已获授权的本轮问题
     * @param city 限定的城市，未指定时不查文档
     * @return 第一条通过检查的标准问答或文档片段；未找到或检索失败时返回 null
     */
    public Evidence retrieve(String query, String city) {
        String target = city == null ? null : city.replaceFirst("市$", "");
        String stage = "Embedding 问题向量化";
        long started = System.nanoTime();
        try {
            float[] vector = vectors.embed(query);
            if (vector == null) {
                return null;
            }
            // 用问题向量在 Qdrant 找相似问答，再到 MySQL 核对版本和城市。检索和核对各自计时。
            stage = "Qdrant FAQ 向量检索";
            started = System.nanoTime();
            List<Candidate> candidates = vectors.query(vector, true);
            stage = "本地知识库 FAQ 核验";
            started = System.nanoTime();
            log.info("开始在本地知识库核验{}条 FAQ 候选", candidates.size());
            Evidence answer = verifyFaq(candidates, target);
            log.info("本地知识库 FAQ 核验完成，{}，耗时{}ms", answer == null ? "未命中" : "已命中", elapsedMs(started));
            if (answer != null || target == null) {
                if (answer == null) {
                    log.info("未指定城市，跳过同城文档检索");
                }
                return answer;
            }

            stage = "Qdrant 文档向量检索";
            started = System.nanoTime();
            candidates = vectors.query(vector, false);
            stage = "本地知识库文档核验";
            started = System.nanoTime();
            log.info("开始在本地知识库核验{}条文档候选", candidates.size());
            Evidence document = verifyDocument(candidates, target);
            log.info("本地知识库文档核验完成，{}，耗时{}ms", document == null ? "未命中" : "已命中", elapsedMs(started));
            return document;
        } catch (IOException | RuntimeException ex) {
            // 检索失败就返回空结果。只记录失败的步骤和原因，不打印可能含有用户问题的原始异常。
            log.warn("{}失败，原因：{}，异常类型{}，耗时{}ms，本次不采用知识库资料",
                    stage, failureReason(ex), ex.getClass().getSimpleName(), elapsedMs(started));
            return null;
        }
    }

    /**
     * 按相似度依次查问答原文。指定城市时，标准问题或答案必须提到该城市，避免套用其他城市的答案。
     *
     * @param candidates 向量服务按相似度给出的候选
     * @param target 规范化的城市名，可为空
     * @return 第一条符合要求的 FAQ，未找到时返回 null
     */
    private Evidence verifyFaq(List<Candidate> candidates, String target) {
        for (Candidate key : candidates) {
            Hit hit = dao.findIndexedFaq(key.id(), key.revision(), key.relatedId());
            if (hit != null && (target == null || hit.title().contains(target) || hit.content().contains(target))) {
                return faq(hit, "相似FAQ");
            }
        }
        return null;
    }

    /**
     * 按文档和片段编号查 MySQL，确认城市、发布状态和批次符合要求，再拼出文档名、段落位置和来源。
     *
     * @param candidates 文档分片候选
     * @param target 规范化的城市名
     * @return 首条有效文档证据，未找到时返回 null
     */
    private Evidence verifyDocument(List<Candidate> candidates, String target) {
        for (Candidate key : candidates) {
            Hit hit = dao.findChunk(target, key.id(), key.relatedId(), key.revision());
            if (hit != null) {
                // 只打印实际采用的这一段，其他候选文档不会传给模型。
                if (logDetails) {
                    log.info("知识库命中【RAG文档】：文档ID={}，分片ID={}，文档名={}，位置={}，来源={}，片段={}",
                            key.relatedId(), key.id(), evidence(hit.title()), evidence(hit.locator()),
                            evidence(hit.source()), evidence(hit.content()));
                }
                String reference = Stream.of(hit.title(), hit.locator(), hit.source())
                        .filter(value -> value != null && !value.isBlank())
                        .collect(Collectors.joining(" · "));
                return new Evidence(hit.content(), reference, false);
            }
        }
        return null;
    }

    /**
     * 识别 SDK 包装的超时或中断，不把所有 InterruptedIOException 都归为请求超时。
     *
     * @param error 检索捕获的异常
     * @return 不含外部输入的固定故障类别
     */
    private static String failureReason(Throwable error) {
        // 同时限制遍历深度，防止第三方异常的 cause 循环。
        for (int depth = 0; error != null && depth < 8; depth++, error = error.getCause()) {
            if (error instanceof SocketTimeoutException) {
                return "连接或读写超时";
            }
            if (error instanceof InterruptedException) {
                return "线程中断";
            }
            if (error instanceof TimeoutException || error instanceof InterruptedIOException
                    && ("timeout".equals(error.getMessage()) || "deadline reached".equals(error.getMessage()))) {
                return "请求超时";
            }
            if (error instanceof InterruptedIOException) {
                return Thread.currentThread().isInterrupted() || "interrupted".equals(error.getMessage())
                        ? "线程中断" : "读写中断";
            }
        }
        return "未能取得有效结果";
    }

    /**
     * 计算当前阶段经过的毫秒数，不受系统时间校正影响。
     *
     * @param started 阶段开始时的单调时钟读数
     * @return 已用毫秒数
     */
    private static long elapsedMs(long started) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }

    /**
     * 组装已经核验的 FAQ 来源。
     *
     * @param hit 已发布的问答记录
     * @param match 精确匹配或向量检索核验后的相似问答
     * @return 可供回答使用的证据
     */
    private Evidence faq(Hit hit, String match) {
        if (logDetails) {
            log.info("知识库命中【{}】：标准问题={}，答案={}", match, evidence(hit.title()), evidence(hit.content()));
        }
        return new Evidence(hit.content(), "常见问答 · " + hit.title(), true);
    }

}
