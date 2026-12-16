package com.yq.travel.entity.dto.visitor;

import lombok.Builder;

@Builder(toBuilder = true)
public record Turn(String question, Reply reply, PlanRequest plan) {
    public Turn(String question, Reply reply) { this(question, reply, null); }
}
