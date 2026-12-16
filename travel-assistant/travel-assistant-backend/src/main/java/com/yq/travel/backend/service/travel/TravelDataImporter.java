package com.yq.travel.backend.service.travel;

import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.framework.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 仅导入随应用发布的公开资料。每次写入均经过原有业务服务的独立事务和审计；
 * 不在 MinIO 上传期间持有整批事务，失败后再次执行只补缺项。
 */
@Service
@RequiredArgsConstructor
public class TravelDataImporter {
    private final TravelKnowledgeBaseService knowledgeBases;
    private final TravelFaqService faqs;
    private final TravelSensitiveWordService words;
    private final TravelDocumentService documents;
    private final JdbcTemplate db;

    public record Summary(int inserted, int skipped, String message) {}

    public synchronized Summary importData() {
        Long operator = SecurityUtils.getUserId();
        if (operator == null || operator <= 0) throw new BusinessException("请用后台管理员身份操作");
        return new TravelSeedCatalog(db, knowledgeBases::insert,
                faqs::insert, words::insert, documents::upload).apply();
    }
}
