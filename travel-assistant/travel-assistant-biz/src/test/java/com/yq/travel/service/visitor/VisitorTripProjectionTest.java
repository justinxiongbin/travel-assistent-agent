package com.yq.travel.service.visitor;

import com.yq.travel.entity.domain.visitor.VisitorActivityDO;
import com.yq.travel.entity.domain.visitor.VisitorChargeDO;
import com.yq.travel.entity.dto.visitor.Expense;
import com.yq.travel.entity.dto.visitor.Trip;
import com.yq.travel.entity.dto.visitor.Visit;
import com.yq.travel.framework.exception.VisitorException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;

import static com.yq.travel.service.visitor.VisitorTripProjection.activities;
import static com.yq.travel.service.visitor.VisitorTripProjection.calculateTravelBudget;
import static com.yq.travel.service.visitor.VisitorTripProjection.calculateTravelDays;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VisitorTripProjectionTest {
    private final Trip trip = Trip.builder().destination("洛阳").travelers(3).dayCount(4)
            .startDate("2028-02-28").budgetAmount(900).perPersonBudget(true).build();

    @Test
    void includesBothDatesAndHonorsTheThirtyDayLimit() {
        LocalDate start = trip.start();
        assertThat(calculateTravelDays(start, start)).isOne();
        assertThat(calculateTravelDays(start, trip.end())).isEqualTo(4);
        assertThat(calculateTravelDays(start, start.plusDays(29))).isEqualTo(30);
        assertThatThrownBy(() -> calculateTravelDays(start, start.plusDays(30))).isInstanceOf(VisitorException.class);
        assertThatThrownBy(() -> calculateTravelDays(start, start.minusDays(1))).isInstanceOf(VisitorException.class);
    }

    @Test
    void usesOnlyTheConfirmedPriceFactorsAndDistinguishesFreeFromUnknown() {
        var priced = trip.toBuilder().expenses(List.of(
                new Expense(1, "接站", 25, 1, 1, true),
                new Expense(2, "民宿", 235, 2, 3, true),
                new Expense(3, "用餐", 65, 3, 4, true),
                new Expense(4, "入场券", 0, 3, 1, false),
                new Expense(5, "讲解", null, 1, 1, true))).build();
        var rows = calculateTravelBudget(priced);
        assertThat(rows).extracting(VisitorChargeDO::amount).containsExactly(25, 1410, 780, 0, 0);
        assertThat(rows).extracting(VisitorChargeDO::basis).containsExactly(2, 2, 2, 1, 3);
        assertThat(rows).extracting(VisitorChargeDO::unit).containsExactly(1, 3, 4, 2, null);
        assertThat(rows).extracting(VisitorChargeDO::periods).containsExactly(null, 3, 4, null, null);
        assertThat(rows.get(3).price()).isZero();
        assertThat(rows.get(4).price()).isNull();
        assertThat(priced.pending()).isTrue();
        assertThat(priced.total()).isEqualTo(2215);
        assertThat(priced.remaining()).isEqualTo(485);
        assertThat(priced.perPerson()).isEqualTo(738);
        assertThat(priced.toBuilder().destination("大理").build().total()).isEqualTo(priced.total());
    }

    @Test
    void datesAndSlotsFollowTheSuppliedVisitsIncludingDaysAfterTheThird() {
        var planned = trip.toBuilder().visits(List.of(
                visit(2, "09:30", "10:30"), visit(2, "11:00", "11:20"),
                visit(2, "14:00", "15:00"), visit(4, "19:30", "20:30"))).build();
        var rows = activities(planned);
        assertThat(rows).extracting(VisitorActivityDO::sequence).containsExactly(1, 2, 1, 1);
        assertThat(rows).extracting(VisitorActivityDO::slot).containsExactly(1, 1, 2, 3);
        assertThat(rows.get(0).startTime()).isEqualTo(LocalTime.of(9, 30));
        assertThat(rows.get(0).date()).isEqualTo(LocalDate.of(2028, 2, 29));
        assertThat(rows.get(3).date()).isEqualTo(trip.end());
        assertThat(rows.get(3).name()).isEqualTo("游览第4天");
        assertThat(activities(planned.toBuilder().startDate(null).build())).extracting(VisitorActivityDO::date)
                .containsOnlyNulls();
    }

    @Test
    void noDetailsMeansNoInventedActivitiesOrPrices() {
        assertThat(activities(trip)).isEmpty();
        assertThat(calculateTravelBudget(trip)).isEmpty();
        assertThat(trip.pending()).isTrue();
        assertThat(trip.hasPrice()).isFalse();
        assertThat(trip.remaining()).isNull();
    }

    @Test
    void rejectsInvalidCostsAndOverflow() {
        assertThatThrownBy(() -> new Expense(3, "午餐", -1, 1, 1, true)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Expense(2, "住宿", 50, 0, 1, false)).isInstanceOf(IllegalArgumentException.class);
        Expense high = new Expense(2, "住宿", 999999, 30, 29, false);
        assertThatThrownBy(() -> trip.toBuilder().expenses(Collections.nCopies(3, high)).build())
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInvalidCoordinatesOverlappingVisitsAndImpossibleDates() {
        assertThatThrownBy(() -> visit(1, "13:00", "12:00")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> visit(1, "12:00", "24:00")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> trip.toBuilder().visits(List.of(visit(5, "10:00", "11:00"))).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> trip.toBuilder().visits(List.of(
                visit(1, "08:00", "10:00"), visit(1, "09:00", "11:00"))).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Visit(1, "08:00", "10:00", "故居", null,
                Double.NaN, 37.0, null, null, null, null, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Visit(1, "08:00", "10:00", "故居", null,
                115.7, 37.0, null, null, 30, 15, List.of("181.1,38.0"), "步行"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Visit visit(int day, String start, String end) {
        return new Visit(day, start, end, "游览第" + day + "天", null,
                null, null, "预约时间见票面", null, null, null, null, null);
    }
}
