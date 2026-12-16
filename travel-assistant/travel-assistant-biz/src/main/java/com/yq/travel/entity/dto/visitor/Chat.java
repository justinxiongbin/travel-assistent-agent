package com.yq.travel.entity.dto.visitor;

import lombok.Builder;

import java.util.List;
import java.util.UUID;

@Builder(toBuilder = true)
public record Chat(String id, List<Turn> turns, String tripId, Trip draft, Long proposalExpiresAt) {
    public Chat(String id, List<Turn> turns, String tripId, Trip draft) {
        this(id, turns, tripId, draft, null);
    }

    public Chat {
        id = id == null ? UUID.randomUUID().toString() : id;
        turns = turns == null ? List.of() : List.copyOf(turns);
    }

    public Reply last() {
        return turns.isEmpty() ? null : turns.get(turns.size() - 1).reply();
    }

    public String title() {
        return turns.isEmpty() ? "继续安排旅行" : turns.get(0).question();
    }
}
