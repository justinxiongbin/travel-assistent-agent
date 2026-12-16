package com.yq.travel.entity.dto.visitor;

import lombok.Builder;

@Builder(toBuilder = true)
public record PlanDetails(String destination, Integer travelers, Integer dayCount, Integer budgetAmount,
                          boolean perPersonBudget, String startDate, boolean lateStart, Dining dining) {
    public PlanDetails {
        if (dining == null) dining = new Dining();
    }

    public PlanDetails() {
        this(null, null, null, null, false, null, false, new Dining());
    }
}
