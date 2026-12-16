package com.yq.travel.entity.dto.visitor;

import lombok.Builder;

@Builder(toBuilder = true)
public record Dining(boolean mild, String firstDinner) {
    public Dining() { this(false, null); }
}
