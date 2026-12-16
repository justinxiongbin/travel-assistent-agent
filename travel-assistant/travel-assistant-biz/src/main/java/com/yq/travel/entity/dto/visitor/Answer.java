package com.yq.travel.entity.dto.visitor;

/** 本轮预览及 FAQ 命中标记；未执行 FAQ 检索时标记为 null。 */
public record Answer(Turn turn, Boolean faqHit) {

}
