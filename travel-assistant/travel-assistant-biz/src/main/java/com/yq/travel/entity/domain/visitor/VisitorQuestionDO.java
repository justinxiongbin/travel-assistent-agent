package com.yq.travel.entity.domain.visitor;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

/** 由数据库回填问题主键，助手回复直接关联这个主键。 */
@Getter
@RequiredArgsConstructor
public class VisitorQuestionDO {
    @Setter
    private Long id;
    private final long userId;
    private final long conversationId;
    private final Long tripId;
    private final String question;
    private final Boolean faqHit;
}
