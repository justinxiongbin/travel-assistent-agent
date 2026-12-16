package com.yq.travel.entity.domain.visitor;

/** 完整问答快照，按会话公开 ID 聚合。 */
public record VisitorTurnDO(String publicId, String resultJson) {
}
