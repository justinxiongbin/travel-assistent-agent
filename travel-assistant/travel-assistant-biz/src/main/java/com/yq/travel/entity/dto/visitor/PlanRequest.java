package com.yq.travel.entity.dto.visitor;

import lombok.Builder;

@Builder(toBuilder = true)
public record PlanRequest(String destination, int travelers, int dayCount, Integer budgetAmount,
                          boolean perPersonBudget, String startDate) {}
