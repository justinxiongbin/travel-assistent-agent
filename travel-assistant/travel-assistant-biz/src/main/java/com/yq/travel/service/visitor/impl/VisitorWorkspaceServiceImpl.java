package com.yq.travel.service.visitor.impl;

import com.yq.travel.dao.visitor.VisitorWorkspaceDAO;
import com.yq.travel.entity.domain.visitor.VisitorQuestionDO;
import com.yq.travel.entity.domain.visitor.VisitorTripDO;
import com.yq.travel.entity.domain.visitor.VisitorTurnDO;
import com.yq.travel.entity.dto.visitor.Card;
import com.yq.travel.entity.dto.visitor.Chat;
import com.yq.travel.entity.dto.visitor.Principal;
import com.yq.travel.entity.dto.visitor.Trip;
import com.yq.travel.entity.dto.visitor.Turn;
import com.yq.travel.entity.dto.visitor.Workspace;
import com.yq.travel.framework.exception.VisitorException;
import com.yq.travel.service.visitor.VisitorTripProjection;
import com.yq.travel.service.visitor.VisitorWorkspaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.yq.travel.service.visitor.impl.VisitorSnapshotCodec.decode;
import static com.yq.travel.service.visitor.impl.VisitorSnapshotCodec.encode;

/**
 * 工作区按游客读写。
 * 事务从上层认证和读取开始；工作区版本、行程版本、消息、活动、费用必须一起提交。
 */
@Service
@RequiredArgsConstructor
public class VisitorWorkspaceServiceImpl implements VisitorWorkspaceService {
    private final VisitorWorkspaceDAO workspace;

    @Override
    public Workspace read(Principal principal) {
        long uid = principal.id();
        List<Trip> trips = workspace.listTrips(uid).stream().map(s -> decode(s, Trip.class)).toList();
        Map<String, List<Turn>> turns = new HashMap<>();
        for (VisitorTurnDO row : workspace.listTurns(uid)) {
            turns.computeIfAbsent(row.publicId(), ignored -> new ArrayList<>()).add(decode(row.resultJson(), Turn.class));
        }
        List<Chat> chats = workspace.listConversations(uid).stream().map(snapshot -> {
            Chat chat = decode(snapshot, Chat.class);
            return chat.toBuilder().turns(turns.getOrDefault(chat.id(), List.of())).build();
        }).toList();
        return new Workspace(chats, principal.current(), trips, principal.memory(), workspace.listPreferences(uid));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void persist(Principal principal, Workspace old, Workspace next, Boolean faq, String action) {
        long uid = principal.id();
        checkSingle(workspace.advanceVersion(uid, principal.version(), next.currentId(), next.memoryEnabled()));
        if (!old.preferences().equals(next.preferences())) {
            workspace.retirePreferences(uid);
            if (!next.preferences().isEmpty()) workspace.addPreferences(uid, next.preferences());
        }

        Map<String, Trip> originals = old.trips().stream().collect(Collectors.toMap(Trip::id, Function.identity()));
        for (Trip trip : next.trips()) {
            Trip previous = originals.remove(trip.id());
            if (!trip.equals(previous)) saveTrip(uid, previous, trip);
        }
        originals.keySet().forEach(id -> checkSingle(workspace.deleteTrip(uid, id)));

        Map<String, Chat> chats = old.chats().stream().collect(Collectors.toMap(Chat::id, Function.identity()));
        for (Chat chat : next.chats()) {
            Chat previous = chats.remove(chat.id());
            if (!chat.equals(previous)) saveChat(uid, previous, chat, next.trip(), faq, action);
        }
        for (String id : chats.keySet()) {
            long conversationId = requireId(workspace.findConversation(uid, id));
            workspace.expireProposals(conversationId);
            checkSingle(workspace.deleteConversation(uid, conversationId));
        }
    }

    private void saveTrip(long uid, Trip old, Trip trip) {
        if (trip.dayCount() < 1 || trip.dayCount() > 30 || trip.travelers() < 1 || trip.travelers() > 30
                || (trip.start() != null
                && VisitorTripProjection.calculateTravelDays(trip.start(), trip.end()) != trip.dayCount())) {
            throw new VisitorException(400, "请核对出行人数、日期和天数");
        }

        Integer basis = trip.budgetAmount() == null ? null : (trip.perPersonBudget() ? 2 : 1);
        VisitorTripDO row = new VisitorTripDO(trip.id(), trip.name(), trip.destination(), trip.start(),
                trip.end(), trip.travelers(), trip.dayCount(), trip.budgetAmount(), basis, encode(trip), trip.revision() + 1);
        if (old == null) {
            checkSingle(workspace.insertTrip(uid, row));
        } else {
            checkSingle(workspace.updateTrip(uid, row, old.revision() + 1));
        }
        // 按快照差异刷新，避免改名、修改备注时重建明细或删除旧版行程的历史明细。
        boolean chargesChanged = old == null || !old.expenses().equals(trip.expenses());
        boolean activitiesChanged = old == null || !old.visits().equals(trip.visits())
                || (!trip.visits().isEmpty() && !Objects.equals(old.startDate(), trip.startDate()));
        if (!chargesChanged && !activitiesChanged) return;
        long id = requireId(workspace.findTrip(uid, trip.id()));
        if (chargesChanged) {
            if (old != null) workspace.removeCharges(id);
            var rows = VisitorTripProjection.calculateTravelBudget(trip);
            if (!rows.isEmpty() && workspace.addCharges(uid, id, rows) != rows.size()) {
                throw new IllegalStateException("Incomplete trip costs");
            }
        }
        if (activitiesChanged) {
            if (old != null) workspace.removeActivities(id);
            var rows = VisitorTripProjection.activities(trip);
            if (!rows.isEmpty() && workspace.addActivities(uid, id, rows) != rows.size()) {
                throw new IllegalStateException("Incomplete trip activities");
            }
        }
    }

    private void saveChat(long uid, Chat old, Chat chat, Trip current, Boolean faq, String action) {
        Long tripId = chat.tripId() == null ? null : requireId(workspace.findTrip(uid, chat.tripId()));
        String context = encode(chat.toBuilder().turns(List.of()).build());
        String title = chat.title();
        if (title.length() > 120) title = title.substring(0, Character.isHighSurrogate(title.charAt(119)) ? 119 : 120);
        if (old == null) {
            workspace.insertConversation(uid, chat.id(), title, tripId, context);
        } else {
            workspace.updateConversation(uid, chat.id(), title, tripId, context);
        }
        if (chat.turns().isEmpty() || (old != null && old.turns().equals(chat.turns()))) return;
        long cid = requireId(workspace.findConversation(uid, chat.id()));
        Turn turn = chat.turns().get(chat.turns().size() - 1);
        int previousSize = old == null ? 0 : old.turns().size();
        if (old != null && old.last() != null && old.last().card() == Card.CHANGE) {
            boolean replace = previousSize == chat.turns().size();
            Integer state = 3; // 新问答、切换会话、调整行程使待确认提案失效。
            if (replace && "decide".equals(action)) {
                if (turn.reply().card() != Card.BILL) state = 2;
                else state = tripId == null ? null : 1; // 草稿改动不能算作正式保存。
            }
            Turn resolved = chat.turns().get(previousSize - 1);
            checkSingle(workspace.resolveProposal(cid, state, encode(resolved), resolved.reply().text()));
        }
        if (chat.turns().size() <= previousSize) return;
        VisitorQuestionDO parent = new VisitorQuestionDO(uid, cid, tripId, turn.question(), faq);
        workspace.insertQuestion(parent);
        boolean offer = turn.reply().card() == Card.CHANGE;
        Integer revision = offer && tripId != null ? current.revision() + 1 : null;
        workspace.insertReply(parent, turn.reply().text(), encode(turn), revision, offer ? encode(turn.reply()) : null);
    }

    private static void checkSingle(int updated) {
        if (updated != 1) throw new VisitorException(409, "记录已更新，请刷新后再试");
    }

    private static long requireId(Long id) {
        if (id == null) throw new VisitorException(409, "记录已更新，请刷新后再试");
        return id;
    }
}
