package com.yq.travel.service.visitor.impl;

import com.yq.travel.entity.dto.visitor.Chat;
import com.yq.travel.entity.dto.visitor.Expense;
import com.yq.travel.entity.dto.visitor.Route;
import com.yq.travel.entity.dto.visitor.Trip;
import com.yq.travel.entity.dto.visitor.Turn;
import com.yq.travel.entity.dto.visitor.Visit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.yq.travel.service.visitor.impl.VisitorSnapshotCodec.decode;
import static com.yq.travel.service.visitor.impl.VisitorSnapshotCodec.encode;
import static org.assertj.core.api.Assertions.assertThat;

class VisitorSnapshotCodecTest {
    @Test
    void readsPreviousApiTripAndNestedDraftsWithoutLeakingComputedFields() {
        String snapshot = """
                {"id":"t1","name":"三日游","indoor":false,"revision":2,"lateStart":false,"earlyFirstDay":false,
                 "route":"WEEKEND","startDate":null,"destination":"长沙","travelers":2,"dayCount":3,
                 "budgetAmount":2000,"perPersonBudget":false,"dining":{"mild":true,"firstDinner":null},
                 "origin":null,"returnPoint":null,"stay":null,"oldMetadata":1}
                """;
        Trip trip = decode(snapshot, Trip.class);
        assertThat(trip.destination()).isEqualTo("长沙");
        assertThat(trip.travelers()).isEqualTo(2);
        assertThat(trip.dayCount()).isEqualTo(3);
        assertThat(trip.budget()).isEqualTo(2000);
        assertThat(trip.dining().mild()).isTrue();
        assertThat(trip.route()).isEqualTo(Route.WEEKEND);
        assertThat(trip.visits()).isEmpty();
        assertThat(trip.expenses()).isEmpty();
        Chat chat = decode("{\"id\":\"c1\",\"draft\":" + snapshot + "}", Chat.class);
        assertThat(chat.draft()).isEqualTo(trip);
        assertThat(encode(chat)).doesNotContain("changsha", "oldMetadata");
        assertThat(decode(encode(chat), Chat.class)).isEqualTo(chat);
    }

    @Test
    void roundTripsDynamicDetailsAndExpiryWithoutRecomputingTheRoute() {
        var trip = Trip.builder().destination("桂林").travelers(1).dayCount(1)
                .visits(List.of(new Visit(1, "09:00", "10:00", "码头", "河畔", 110.1, 25.1,
                        "沿河走", "one", null, null, null, null),
                        new Visit(1, "10:30", "11:30", "公园", "桥头", 110.11, 25.11, "漫步",
                                "two", 1550, 1200, List.of("110.1,25.1", "110.11,25.11"), "步行")))
                .expenses(List.of(new Expense(4, "门票", null, 1, 1, true))).build();
        Chat pending = Chat.builder().draft(trip).proposalExpiresAt(1_900_000_000_000L).build();
        assertThat(decode(encode(pending), Chat.class)).isEqualTo(pending);
        assertThat(encode(pending)).doesNotContain("\"total\"", "\"remaining\"");
    }

    @Test
    void explicitUnlimitedBudgetAndIncompleteDetailsAreNotDefaulted() {
        Turn turn = decode("""
                {"question":"去杭州","plan":{"destination":"杭州","budgetAmount":null,"travelers":2,"dayCount":3},
                 "reply":{"text":"请核对行程","card":"PLAN","planDetails":{"destination":"杭州"},
                          "trip":{"id":"","name":"杭州游","destination":"杭州","travelers":2,"dayCount":3,"budgetAmount":null}}}
                """, Turn.class);
        assertThat(turn.plan().travelers()).isEqualTo(2);
        assertThat(turn.plan().budgetAmount()).isNull();
        assertThat(turn.reply().trip().budget()).isNull();
        assertThat(turn.reply().planDetails().travelers()).isNull();
        assertThat(turn.reply().planDetails().dayCount()).isNull();
        assertThat(decode(encode(turn), Turn.class)).isEqualTo(turn);
    }
}
