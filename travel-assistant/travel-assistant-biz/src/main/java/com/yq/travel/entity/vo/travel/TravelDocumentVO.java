package com.yq.travel.entity.vo.travel;

import com.yq.travel.entity.domain.travel.TravelDocumentDO;

import java.time.LocalDateTime;

/** 管理端不下发对象存储键或带签名的下载地址。 */
public record TravelDocumentVO(
        String id, String knowledgeBaseId, String knowledgeBaseName, String cityName,
        String fileName, String fileType, String source, Integer status, Integer indexRevision,
        Integer indexState, Integer progressPercent, String failureReason,
        LocalDateTime createAt, LocalDateTime updateAt) {

    public static TravelDocumentVO from(TravelDocumentDO doc) {
        return new TravelDocumentVO(doc.getId().toString(), doc.getKnowledgeBaseId().toString(),
                doc.getKnowledgeBaseName(), doc.getCityName(), doc.getFileName(), doc.getFileType(), doc.getSource(),
                doc.getStatus(), doc.getIndexRevision(), doc.getIndexState(), doc.getProgressPercent(),
                doc.getFailureReason(), doc.getCreateAt(), doc.getUpdateAt());
    }
}
