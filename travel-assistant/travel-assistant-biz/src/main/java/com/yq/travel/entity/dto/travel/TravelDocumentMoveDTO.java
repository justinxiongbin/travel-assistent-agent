package com.yq.travel.entity.dto.travel;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** 原知识库用于拒绝旧页面上的重复提交，不接受客户端指定批次或操作人。 */
public record TravelDocumentMoveDTO(
        @NotNull @Positive Long knowledgeBaseId,
        @NotNull @Positive Long originalKnowledgeBaseId) {
}
