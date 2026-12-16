package com.yq.travel.entity.dto.visitor;

import lombok.Builder;

@Builder(toBuilder = true)
public record Reply(String text, Card card, Trip trip, String source, boolean awaitingDetails, String remember,
                    boolean earlyFirstDay, Forecast weather, String weatherDay, PlanDetails planDetails) {
    public Reply {
        if (card == null) card = Card.NONE;
    }

    public Reply(String text) {
        this(text, Card.NONE, null, null, false, null, false, null, null, null);
    }
}
