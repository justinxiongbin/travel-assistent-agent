package com.yq.travel.entity.dto.visitor;

import lombok.Builder;

import java.util.List;

@Builder(toBuilder = true)
public record Workspace(List<Chat> chats, String currentId, List<Trip> trips,
                        boolean memoryEnabled, List<String> preferences) {
    public Workspace {
        chats = chats == null ? List.of() : List.copyOf(chats);
        trips = trips == null ? List.of() : List.copyOf(trips);
        preferences = preferences == null ? List.of() : List.copyOf(preferences);
    }

    public Workspace() {
        this(List.of(), null, List.of(), false, List.of());
    }

    public Chat chat() {
        return currentId == null ? null : chats.stream().filter(c -> currentId.equals(c.id())).findFirst().orElse(null);
    }

    public Trip trip() {
        Chat selected = chat();
        if (selected == null) return null;
        if (selected.draft() != null) return selected.draft();
        return trips.stream().filter(t -> t.id().equals(selected.tripId())).findFirst().orElse(null);
    }
}
