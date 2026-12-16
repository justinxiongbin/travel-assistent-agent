package com.yq.travel.service.visitor;

import com.yq.travel.entity.dto.visitor.*;
import com.yq.travel.framework.exception.VisitorException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkspaceEditorTest {
    private static final Clock NOW = Clock.fixed(Instant.parse("2028-01-01T10:00:00Z"), ZoneOffset.UTC);
    private final Visit first = stop(1, "古城");
    private final Visit third = stop(3, "码头");
    private final Trip saved = Trip.builder().id("my-trip").revision(3).destination("大理").name("洱海之行")
            .travelers(2).dayCount(3).visits(List.of(first, stop(2, "长廊"), third))
            .expenses(List.of(new Expense(1, "交通", 40, 2, 3, true))).build();
    private final Trip changed = saved.toBuilder().visits(List.of(first, stop(2, "博物馆"), third))
            .expenses(List.of(new Expense(1, "交通", 30, 2, 3, true))).build();

    private static Visit stop(int day, String name) {
        return new Visit(day, "15:00", "16:00", name, null, null, null, null, null, null, null, null, null);
    }

    private WorkspaceEditor editor() {
        var state = new Workspace(List.of(), null, List.of(saved), false, List.of());
        var editor = new WorkspaceEditor(state, NOW);
        editor.start(saved.id());
        return editor;
    }

    private static Turn change(Trip proposal) {
        return new Turn("第二天下雨，改去博物馆", Reply.builder().text("建议改为参观展馆")
                .card(Card.CHANGE).trip(proposal).build());
    }

    @Test
    void applyingOnlyTheApprovedSnapshotRetainsOtherDaysAndRejectsReplay() {
        WorkspaceEditor editor = editor();
        editor.append(change(changed));
        assertThat(editor.snapshot().trip()).isEqualTo(saved);
        editor.decide(true);
        Trip result = editor.snapshot().trip();
        assertThat(result).isEqualTo(changed.toBuilder().revision(4).build());
        assertThat(result.total()).isEqualTo(180);
        assertThat(result.visits()).containsExactly(first, changed.visits().get(1), third);
        assertThat(editor.snapshot().chat().last().card()).isEqualTo(Card.BILL);
        assertThat(editor.snapshot().chat().proposalExpiresAt()).isNull();
        assertThatThrownBy(() -> editor.decide(true)).isInstanceOf(VisitorException.class);
    }

    @Test
    void changesInPartyOrBudgetOnUncommittedDraftNeverCreateASavedTrip() {
        var editor = new WorkspaceEditor(new Workspace(), NOW);
        Trip draft = saved.toBuilder().id("").revision(0).build();
        editor.append(new Turn("规划一趟旅行", Reply.builder().card(Card.PLAN).trip(draft).build()));
        var updated = draft.toBuilder().travelers(3).budgetAmount(3000)
                .expenses(List.of(new Expense(1, "交通", 40, 3, 3, true))).build();
        editor.append(change(updated));
        editor.decide(true);
        assertThat(editor.snapshot().trips()).isEmpty();
        assertThat(editor.snapshot().trip().total()).isEqualTo(360);
        assertThat(editor.snapshot().trip().remaining()).isEqualTo(2640);
        assertThat(editor.snapshot().trip().id()).isEmpty();
    }

    @Test
    void rejectCrossTripStaleUnchangedOrMismatchedOffers() {
        WorkspaceEditor editor = editor();
        for (Trip invalid : List.of(changed.toBuilder().id("other").build(),
                changed.toBuilder().revision(2).build(), saved, changed.toBuilder().visits(List.of()).build(),
                changed.toBuilder().destination("昆明").build())) {
            assertThatThrownBy(() -> editor.append(change(invalid))).isInstanceOf(VisitorException.class);
        }
        assertThat(editor.snapshot().trip()).isEqualTo(saved);
        assertThat(editor.snapshot().chat().last()).isNull();
    }

    @Test
    void pendingOfferExpiresOnNewQuestionSwitchOrTripEdit() {
        WorkspaceEditor editor = editor();
        editor.append(change(changed));
        editor.append(new Turn("再算一下多少钱", new Reply("原行程预计240元")));
        assertThatThrownBy(() -> editor.decide(true)).isInstanceOf(VisitorException.class);
        editor.append(change(changed));
        String chatId = editor.snapshot().currentId();
        editor.start(null);
        editor.selectChat(chatId);
        assertThatThrownBy(() -> editor.decide(true)).isInstanceOf(VisitorException.class);
        editor.append(change(changed));
        editor.rename(saved.id(), "新名称");
        assertThatThrownBy(() -> editor.decide(true)).isInstanceOf(VisitorException.class);
        assertThat(editor.snapshot().trip().total()).isEqualTo(240);
    }

    @Test
    void expiredAndCancelledProposalsAreNeverApplied() {
        WorkspaceEditor editor = editor();
        editor.append(change(changed));
        var late = new WorkspaceEditor(editor.snapshot(), Clock.offset(NOW, Duration.ofMinutes(30)));
        assertThatThrownBy(() -> late.decide(true)).isInstanceOf(VisitorException.class).hasMessageContaining("过期");
        assertThat(late.snapshot().trip()).isEqualTo(saved);
        editor.decide(false);
        assertThat(editor.snapshot().trip()).isEqualTo(saved);
        assertThatThrownBy(() -> editor.decide(true)).isInstanceOf(VisitorException.class);
    }
}
