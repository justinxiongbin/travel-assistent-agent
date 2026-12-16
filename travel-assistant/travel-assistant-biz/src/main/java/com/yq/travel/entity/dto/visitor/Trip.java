package com.yq.travel.entity.dto.visitor;

import lombok.Builder;

import java.time.LocalDate;
import java.util.List;

@Builder(toBuilder = true)
public record Trip(String id, String name, boolean indoor, int revision, boolean lateStart,
                   boolean earlyFirstDay, Route route, String startDate, String destination, int travelers,
                   int dayCount, Integer budgetAmount, boolean perPersonBudget, Dining dining,
                   String origin, String returnPoint, String stay,
                   List<Visit> visits, List<Expense> expenses) {
    public Trip {
        id = id == null ? "" : id;
        dining = dining == null ? new Dining() : dining;
        route = route == null ? Route.WEEKEND : route;
        if (destination == null || destination.isBlank() || destination.length() > 20 ||
                revision < 0 || revision >= Integer.MAX_VALUE - 1 ||
                travelers < 1 || travelers > 30 || dayCount < 1 || dayCount > 30 ||
                (budgetAmount != null && (budgetAmount < 1 || budgetAmount > 999999))) {
            throw new IllegalArgumentException("请核对行程条件");
        }
        if (startDate != null) {
            int year = LocalDate.parse(startDate).getYear();
            if (year < 1000 || year > 9998) throw new IllegalArgumentException("出发日期超出范围");
        }
        // 旧快照只保留原有信息，不用新规则替用户重建行程或倒推价格。
        visits = visits == null ? List.of() : List.copyOf(visits);
        expenses = expenses == null ? List.of() : List.copyOf(expenses);
        if (visits.size() > 240 || expenses.size() > 240
                || expenses.stream().mapToLong(Expense::amount).sum() > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("行程明细或总金额超出范围");
        }
        Visit previous = null;
        for (Visit item : visits) {
            if (item.day() > dayCount || previous != null && (item.day() < previous.day()
                    || item.day() == previous.day() && item.start().compareTo(previous.end()) < 0)) {
                throw new IllegalArgumentException("请核对活动天次和时间顺序");
            }
            previous = item;
        }
    }

    public LocalDate start() { return startDate == null ? null : LocalDate.parse(startDate); }
    public LocalDate end() { return start() == null ? null : start().plusDays(nights()); }
    public int nights() { return dayCount - 1; }
    public int lodging() { return subtotal(2); }
    public int subtotal(int category) {
        return expenses.stream().filter(row -> row.category() == category).mapToInt(Expense::amount).sum();
    }
    public boolean pending() {
        return expenses.isEmpty() || expenses.stream().anyMatch(row -> row.unitPrice() == null);
    }
    public boolean hasPrice() { return expenses.stream().anyMatch(row -> row.unitPrice() != null); }
    public int total() { return expenses.stream().mapToInt(Expense::amount).sum(); }
    public int perPerson() { return (int) Math.round((double) total() / travelers); }
    public Integer budget() { return budgetAmount == null ? null : budgetAmount * (perPersonBudget ? travelers : 1); }
    public Integer remaining() { return budget() == null || !hasPrice() ? null : budget() - total(); }
}
