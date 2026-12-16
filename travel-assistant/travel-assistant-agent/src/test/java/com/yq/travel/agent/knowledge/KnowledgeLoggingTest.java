package com.yq.travel.agent.knowledge;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.yq.travel.agent.AgentLogCapture;
import com.yq.travel.agent.knowledge.TravelVectorSearch.Candidate;
import com.yq.travel.dao.visitor.TravelEvidenceDAO;
import com.yq.travel.dao.visitor.TravelEvidenceDAO.Hit;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 离线验证命中明细、隐私开关以及检索超时和中断，不实际请求供应商。 */
class KnowledgeLoggingTest {

    /** 只打印实际采用的 FAQ 或文档，来源链接和电话不能导致整段正文丢失。 */
    @Test
    void logsOnlyPublishedEvidenceAndPreservesOriginalValues() throws IOException {
        TravelEvidenceDAO dao = mock(TravelEvidenceDAO.class);
        TravelVectorSearch vectors = mock(TravelVectorSearch.class);
        KnowledgeService service = new KnowledgeService(dao, vectors);
        MockEnvironment env = new MockEnvironment().withProperty("travel.agent.model-log.details", "true");
        env.setActiveProfiles("dev");
        service.configureLogging(env);
        float[] vector = {0.321F};
        String query = "游客输入不应出现在命中日志";
        when(dao.findExactFaq(query)).thenReturn(new Hit("几点开门？", "上午九点。", null, null));
        when(vectors.embed(query)).thenReturn(vector);
        when(vectors.query(vector, true)).thenReturn(List.of(new Candidate(1, 2, 3)));
        when(dao.findIndexedFaq(1, 2, 3))
                .thenReturn(new Hit("长沙展馆怎么预约？", "提前预约。", null, null))
                .thenReturn(new Hit("其他城市的问答", "不应采用的答案", null, null));
        when(vectors.query(vector, false)).thenReturn(List.of(new Candidate(7, 2, 8), new Candidate(9, 3, 10)));
        String original = "【推荐】参观长沙展馆。\n咨询电话：13800138000。开放时间详见 https://test.invalid/?token=private";
        when(dao.findChunk("长沙", 9, 10, 3))
                .thenReturn(new Hit("长沙指南.md", original, "第4段", "公告 https://test.invalid/article"));
        try (AgentLogCapture capture = new AgentLogCapture()) {
            assertEquals("上午九点。", service.exact(query).text());
            assertEquals("提前预约。", service.retrieve(query, "长沙").text());
            assertEquals(original, service.retrieve(query, "长沙").text());
            String logs = capture.messages();
            assertTrue(logs.contains("知识库命中【精确FAQ】：标准问题=几点开门？，答案=上午九点。"));
            assertTrue(logs.contains("知识库命中【相似FAQ】：标准问题=长沙展馆怎么预约？，答案=提前预约。"));
            assertTrue(logs.lines().anyMatch(line -> line.contains("知识库命中【RAG文档】：文档ID=10，分片ID=9")
                    && line.contains("长沙指南.md") && line.contains("第4段") && line.contains("来源=公告")
                    && line.contains("参观长沙展馆") && line.contains("开放时间详见")));
            assertEquals(3, logs.lines().filter(line -> line.contains("知识库命中【")).count());
            assertFalse(logs.contains("13800138000"));
            assertFalse(logs.contains("test.invalid"));
            assertFalse(logs.contains("private"));
            assertFalse(logs.contains("不应"));
        }
    }

    /** 生产环境以及关闭问题日志或模型明细时，已发布问答也只记录命中状态。 */
    @Test
    void neverLogsAnswersWhenDetailsAreDisabled() {
        TravelEvidenceDAO dao = mock(TravelEvidenceDAO.class);
        when(dao.findExactFaq("提问")).thenReturn(new Hit("标准问法", "私有答案", null, null));
        KnowledgeService service = new KnowledgeService(dao, mock(TravelVectorSearch.class));
        try (AgentLogCapture capture = new AgentLogCapture()) {
            for (String mode : List.of("prod", "question", "details")) {
                MockEnvironment env = new MockEnvironment()
                        .withProperty("travel.agent.model-log.details", String.valueOf(!mode.equals("details")))
                        .withProperty("travel.api.log-question", String.valueOf(!mode.equals("question")));
                env.setActiveProfiles("dev", mode);
                service.configureLogging(env);
                assertEquals("私有答案", service.exact("提问").text());
            }
            assertTrue(capture.messages().contains("精确匹配完成，已命中"));
            assertFalse(capture.messages().contains("标准问法"));
            assertFalse(capture.messages().contains("私有答案"));
        }
    }

    /**
     * 校验 SDK 包装异常、FAQ 总超时和文档中断能分别定位，且日志不含输入或异常详情。
     *
     * @throws IOException 构造模拟向量请求失败时抛出
     */
    @Test
    void distinguishesRetrievalFailuresWithoutLoggingPayloads() throws IOException {
        TravelVectorSearch vectors = mock(TravelVectorSearch.class);
        KnowledgeService service = new KnowledgeService(mock(TravelEvidenceDAO.class), vectors);
        String question = "用户输入不得记录";
        float[] vector = {0.123456F};
        when(vectors.embed(question))
                .thenThrow(new IllegalStateException("异常内容不得记录", new InterruptedIOException("timeout")))
                .thenReturn(vector);
        when(vectors.query(vector, true))
                .thenThrow(new InterruptedIOException("timeout"))
                .thenReturn(List.of());
        when(vectors.query(vector, false)).thenThrow(new InterruptedIOException("interrupted"));

        Logger logger = (Logger) LoggerFactory.getLogger(KnowledgeService.class);
        ListAppender<ILoggingEvent> events = new ListAppender<>();
        events.start();
        logger.addAppender(events);
        try {
            assertNull(service.exact(question));
            for (int i = 0; i < 3; i++) {
                assertNull(service.retrieve(question, "城市不得记录"));
            }
            String messages = events.list.stream().map(ILoggingEvent::getFormattedMessage)
                    .collect(Collectors.joining("\n"));
            assertTrue(messages.contains("开始在本地知识库精确匹配 FAQ"));
            assertTrue(messages.contains("本地知识库 FAQ 精确匹配完成，未命中，耗时"));
            assertTrue(messages.contains("Embedding 问题向量化失败，原因：请求超时"));
            assertTrue(messages.contains("Qdrant FAQ 向量检索失败，原因：请求超时"));
            assertTrue(messages.contains("Qdrant 文档向量检索失败，原因：线程中断"));
            assertTrue(messages.contains("异常类型InterruptedIOException，耗时"));
            assertFalse(messages.contains("="));
            assertFalse(messages.contains("不得记录"));
            assertFalse(messages.contains("0.123456"));
            assertTrue(events.list.stream().allMatch(event -> event.getThrowableProxy() == null));
        } finally {
            logger.detachAppender(events);
            events.stop();
        }
    }

}
