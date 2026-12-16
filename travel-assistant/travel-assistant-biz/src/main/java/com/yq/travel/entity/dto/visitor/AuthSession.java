package com.yq.travel.entity.dto.visitor;

import lombok.Builder;

@Builder(toBuilder = true)
public record AuthSession(String token, UserProfile user) {
    @Override
    public String toString() { return "AuthSession[redacted]"; }
}
