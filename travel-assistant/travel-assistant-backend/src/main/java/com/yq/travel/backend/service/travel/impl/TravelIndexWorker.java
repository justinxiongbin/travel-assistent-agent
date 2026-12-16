package com.yq.travel.backend.service.travel.impl;

import com.yq.travel.backend.service.travel.vector.TravelVectors;
import com.yq.travel.backend.service.travel.vector.TravelVectors.Entry;
import com.yq.travel.backend.service.travel.vector.TravelVectors.Kind;
import com.yq.travel.dao.travel.TravelDocumentDAO;
import com.yq.travel.dao.travel.TravelFaqDAO;
import com.yq.travel.dao.travel.TravelIndexDAO;
import com.yq.travel.entity.domain.travel.TravelDocumentChunkDO;
import com.yq.travel.entity.domain.travel.TravelIndexJobDO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 使用主记录中的状态和批次抢占任务。数据库锁只覆盖状态更新和片段入库，
 * 不跨越 MinIO、Embedding、Qdrant 请求。失败留给原行重建，不无限循环计费。
 */
@Slf4j
@Component
@RequiredArgsConstructor
class TravelIndexWorker {
    private static final int BATCH_SIZE = 8;
    private final TravelIndexDAO index;
    private final TravelFaqDAO faqs;
    private final TravelDocumentDAO documents;
    private final TravelDocumentStorage storage;
    private final TravelVectors vectors;
    private final TransactionTemplate transaction;
    private final Map<Kind, Long> verifiedThrough = new EnumMap<>(Kind.class);

    @Scheduled(initialDelay = 5000, fixedDelay = 5000)
    void consume() {
        if (!vectors.ready()) {
            return;
        }
        for (Kind kind : Kind.values()) {
            boolean document = kind == Kind.DOCUMENT;
            for (long id : index.deleted(document)) {
                try {
                    vectors.delete(kind, id, Long.MAX_VALUE);
                    if (document) {
                        index.removeOldChunks(id, Long.MAX_VALUE);
                    }
                    index.markClean(document, id);
                } catch (RuntimeException ex) {
                    // 保留清理标记，下次重试；检索层已按 MySQL 软删标记排除。
                    log.warn("旅游索引清理待重试: {} #{} {}", kind, id, ex.getClass().getSimpleName());
                }
            }
            for (var job : index.pending(document)) {
                consumePending(kind, job);
            }
        }
    }

    /** 只认领指定 ID、批次和写入人的待处理任务；初始化工具不扫描清理队列。 */
    void consumePending(Kind kind, TravelIndexJobDO job) {
        if (index.claim(kind == Kind.DOCUMENT, job) == 1) {
            new Batch(kind, job).process();
        }
    }

    /** 轮转核对已就绪记录，包含重新启用的文档；查不到服务时绝不假定向量数为 0。 */
    @Scheduled(initialDelay = 30000, fixedDelay = 60000)
    void reconcile() {
        if (!vectors.ready()) {
            return;
        }
        for (Kind kind : Kind.values()) {
            boolean document = kind == Kind.DOCUMENT;
            index.recover(document);
            var job = index.nextReady(document, verifiedThrough.getOrDefault(kind, 0L));
            if (job == null) {
                verifiedThrough.put(kind, 0L);
                continue;
            }
            try {
                int expected = document ? documents.countChunks(job.id()) : 1 + faqs.queryVariants(List.of(job.id())).size();
                if (expected == 0 || vectors.count(kind, job.id(), job.indexRevision()) != expected) {
                    index.requeueMissing(document, job);
                }
            } catch (RuntimeException ex) {
                log.warn("旅游索引巡检暂不可用: {} #{} {}", kind, job.id(), ex.getClass().getSimpleName());
            }
            verifiedThrough.put(kind, job.id());
        }
    }

    private static final class Superseded extends RuntimeException {}

    private final class Batch {
        private final Kind kind;
        private final boolean document;
        private final TravelIndexJobDO job;
        private String stage = "清理旧批次";
        private int percent = 5;

        private Batch(Kind kind, TravelIndexJobDO job) {
            this.kind = kind;
            this.document = kind == Kind.DOCUMENT;
            this.job = job;
        }

        void process() {
            try {
                if (job.updateBy() == null || job.updateBy() <= 0) {
                    throw new TravelDocumentParser.InvalidDocument("索引任务缺少有效的操作人，请重新提交");
                }
                if (job.indexRevision() > 1) {
                    retry(() -> {
                        vectors.delete(kind, job.id(), job.indexRevision());
                        return null;
                    });
                }
                var entries = document ? documentEntries() : faqEntries();
                stage = "向量化或写入向量库";
                for (int i = 0; i < entries.size(); i += BATCH_SIZE) {
                    int end = Math.min(entries.size(), i + BATCH_SIZE);
                    var batch = entries.subList(i, end);
                    retry(() -> {
                        vectors.upsert(kind, batch);
                        return null;
                    });
                    progress(document ? 3 : 1, 40 + 55 * end / entries.size());
                }
                stage = "校验批次向量数";
                if (retry(() -> vectors.count(kind, job.id(), job.indexRevision())) != entries.size()) {
                    throw new IllegalStateException("批次向量数不匹配");
                }
                progress(document ? 4 : 2, 100);
            } catch (Superseded ignored) {
                abandon();
            } catch (RuntimeException ex) {
                String reason = ex instanceof TravelDocumentParser.InvalidDocument ? ex.getMessage()
                        : stage + "失败，请检查服务配置或资料后重建索引";
                log.warn("旅游索引失败: {} #{} 批次{} {} {}", kind, job.id(), job.indexRevision(),
                        stage, ex.getClass().getSimpleName());
                if (index.progress(document, job, document ? 5 : 3, percent, reason) != 1) {
                    abandon();
                }
            }
        }

        private List<Entry> faqEntries() {
            stage = "读取标准问答";
            var faq = faqs.queryById(job.id());
            if (faq == null || !job.indexRevision().equals(faq.getIndexRevision())) {
                throw new Superseded();
            }
            String prefix = "faq:" + job.id() + ":" + job.indexRevision() + ":";
            List<Entry> entries = new ArrayList<>();
            entries.add(new Entry(prefix + "main", faq.getQuestion(),
                    faqPayload(faq.getCategory(), 0L, "MAIN")));
            for (var variant : faqs.queryVariants(List.of(job.id()))) {
                entries.add(new Entry(prefix + "variant:" + variant.id(), variant.question(),
                        faqPayload(faq.getCategory(), variant.id(), "VARIANT")));
            }
            return entries;
        }

        private Map<String, Object> faqPayload(String category, long variantId, String type) {
            return Map.of("faq_id", job.id(), "index_revision", job.indexRevision(), "category", category,
                    "variant_id", variantId, "question_type", type);
        }

        private List<Entry> documentEntries() {
            stage = "读取攻略原件";
            var doc = documents.queryById(job.id());
            if (doc == null || !job.indexRevision().equals(doc.getIndexRevision())) {
                throw new Superseded();
            }
            byte[] bytes = retry(() -> storage.read(doc.getObjectKey()));
            stage = "解析攻略文档";
            var parts = TravelDocumentParser.parse(doc.getFileType(), bytes);
            progress(2, 25);
            stage = "文档分块";
            var chunks = TravelDocumentParser.split(parts);
            transaction.executeWithoutResult(status -> {
                // 这次状态写入也会锁住主记录；如果管理员已经重建，本批不再写入片段。
                progress(3, 40);
                index.removeOldChunks(job.id(), job.indexRevision());
                List<TravelDocumentChunkDO> rows = new ArrayList<>();
                for (int i = 0; i < chunks.size(); i++) {
                    var row = new TravelDocumentChunkDO();
                    row.setChunkNo(i + 1);
                    row.setContent(chunks.get(i).text());
                    row.setSourceLocator(chunks.get(i).locator());
                    rows.add(row);
                    if (rows.size() == 100 || i + 1 == chunks.size()) {
                        if (index.insertChunks(job, rows) != rows.size()) {
                            throw new IllegalStateException("片段入库数量不符");
                        }
                        rows.clear();
                    }
                }
            });
            List<Entry> entries = new ArrayList<>();
            for (var chunk : index.chunks(job)) {
                String key = "chunk:" + job.id() + ":" + job.indexRevision() + ":" + chunk.getId();
                // 向量输入补足景点和章节背景；MySQL 片段仍保留原文。
                String text = doc.getFileName() + "\n" + chunk.getSourceLocator() + "\n" + chunk.getContent();
                entries.add(new Entry(key, text, Map.of(
                        "district_id", doc.getDistrictId(), "knowledge_base_id", doc.getKnowledgeBaseId(),
                        "document_id", job.id(), "index_revision", job.indexRevision(), "chunk_id", chunk.getId(),
                        "chunk_no", chunk.getChunkNo())));
            }
            if (entries.size() != chunks.size()) {
                throw new IllegalStateException("片段读取数量不符");
            }
            return entries;
        }

        private void progress(int state, int value) {
            // MySQL 启用 useAffectedRows 时，同一秒重复汇报相同进度可能返回 0。
            if (index.progress(document, job, state, value, null) != 1
                    && (value == 100 || !index.active(document, job))) {
                throw new Superseded();
            }
            percent = value;
        }

        private <T> T retry(Supplier<T> action) {
            for (int attempt = 0; ; attempt++) {
                if (!index.active(document, job)) {
                    throw new Superseded();
                }
                try {
                    return action.get();
                } catch (RuntimeException ex) {
                    if (attempt >= 2 || Thread.currentThread().isInterrupted()) {
                        throw ex;
                    }
                    try {
                        Thread.sleep(250L << attempt);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw ex;
                    }
                }
            }
        }

        private void abandon() {
            // 停用时为下一次启用排队；若已删除或有新批次，条件更新不命中。
            if (index.release(document, job) == 0 && index.stillCurrent(document, job)) {
                // 若最终状态已提交，仅客户端未收到响应，不得误删当前有效向量。
                return;
            }
            try {
                vectors.delete(kind, job.id(), (long) job.indexRevision() + 1);
            } catch (RuntimeException ex) {
                log.warn("旧批次清理待重试: {} #{} {}", kind, job.id(), ex.getClass().getSimpleName());
            }
        }
    }
}
