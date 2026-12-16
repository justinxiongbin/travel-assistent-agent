package com.yq.travel.service.visitor;

import com.yq.travel.entity.domain.visitor.VisitorActivityDO;
import com.yq.travel.entity.domain.visitor.VisitorChargeDO;
import com.yq.travel.entity.dto.visitor.Expense;
import com.yq.travel.entity.dto.visitor.Trip;
import com.yq.travel.entity.dto.visitor.Visit;
import com.yq.travel.framework.exception.VisitorException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** 只投影已确认快照。地点、路段和价格均不再依赖城市或模型生成的合计。 */
public final class VisitorTripProjection {
    private VisitorTripProjection() {}

    public static int calculateTravelDays(LocalDate start, LocalDate end) {
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days < 1 || days > 30) throw new VisitorException(400, "行程应为 1–30 天");
        return (int) days;
    }

    public static List<VisitorChargeDO> calculateTravelBudget(Trip trip) {
        return trip.expenses().stream().map(VisitorTripProjection::charge).toList();
    }

    private static VisitorChargeDO charge(Expense row) {
        if (row.unitPrice() == null) {
            return new VisitorChargeDO(row.category(), row.name(), 3, null, null, null, null);
        }
        // 计价单位：1 团、2 人、3 间夜、4 人天；一次性项目不存期数。
        int unit = switch (row.category()) {
            case 2 -> 3;
            case 3 -> 4;
            default -> row.periods() > 1 ? 4 : row.quantity() == 1 ? 1 : 2;
        };
        return new VisitorChargeDO(row.category(), row.name(), row.estimated() ? 2 : 1, row.unitPrice(),
                unit, row.quantity(), unit >= 3 ? row.periods() : null);
    }

    public static List<VisitorActivityDO> activities(Trip trip) {
        LocalDate start = trip.start();
        List<VisitorActivityDO> rows = new ArrayList<>(trip.visits().size());
        int day = 0;
        int slot = 0;
        int sequence = 0;
        for (Visit visit : trip.visits()) {
            LocalTime from = LocalTime.parse(visit.start());
            int timeSlot = from.getHour() < 12 ? 1 : from.getHour() < 18 ? 2 : 3;
            if (day != visit.day() || slot != timeSlot) sequence = 0;
            day = visit.day();
            slot = timeSlot;
            LocalDate date = start == null ? null : start.plusDays(day - 1L);
            rows.add(new VisitorActivityDO(day, date, slot, ++sequence, from, LocalTime.parse(visit.end()),
                    visit.name(), visit.reason(), visit.address()));
        }
        return List.copyOf(rows);
    }
}
