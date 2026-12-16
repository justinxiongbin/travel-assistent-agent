package com.yq.travel.entity.dto.visitor;

import lombok.Builder;

@Builder(toBuilder = true)
public record Evidence(String text, String source, boolean faq) {}
