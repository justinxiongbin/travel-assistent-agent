package com.yq.travel.service.visitor;

import com.yq.travel.entity.dto.visitor.*;
import com.yq.travel.framework.exception.VisitorException;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** 一次请求一个编辑器。仅处理认证后加载的记录；提交由工作区服务统一完成。 */
public final class WorkspaceEditor {
    private static final Duration PROPOSAL_TTL = Duration.ofMinutes(30);
    private final Clock clock;
    private final List<Chat> chats;
    private final List<Trip> trips;
    private String currentId;
    private boolean memory;
    private List<String> preferences;

    public WorkspaceEditor(Workspace source) {
        this(source, Clock.systemUTC());
    }

    WorkspaceEditor(Workspace source, Clock clock) {
        this.clock = clock;
        chats = new ArrayList<>(source.chats());
        trips = new ArrayList<>(source.trips());
        currentId = source.currentId();
        memory = source.memoryEnabled();
        preferences = source.preferences();
    }

    public Workspace snapshot() {
        return new Workspace(chats, currentId, trips, memory, preferences);
    }

    public void start(String tripId) {
        expireProposal();
        chats.removeIf(c -> c.turns().isEmpty());
        currentId = null;
        if (tripId != null) {
            requireTrip(tripId);
            use(Chat.builder().tripId(tripId).build());
        }
    }

    public void selectChat(String id) {
        requireChat(id);
        if (!id.equals(currentId)) {
            expireProposal();
            currentId = id;
        }
    }

    public void deleteChat(String id) {
        chats.remove(requireChat(id));
        if (id.equals(currentId)) currentId = null;
    }

    public void append(Turn turn) {
        expireProposal();
        Chat selected = currentId == null ? Chat.builder().build() : requireChat(currentId);
        var turns = new ArrayList<>(selected.turns());
        turns.add(turn);
        Reply reply = turn.reply();
        var next = selected.toBuilder().turns(turns);
        if (reply.card() == Card.PLAN && reply.trip() != null && reply.trip().id().isEmpty()) {
            next.draft(reply.trip()).tripId(null);
        } else if (reply.card() == Card.CHANGE) {
            checkProposal(selected, reply.trip());
            next.proposalExpiresAt(clock.instant().plus(PROPOSAL_TTL).toEpochMilli());
        }
        use(next.build());
        if (memory && reply.remember() != null && !preferences.contains(reply.remember())) {
            var values = new ArrayList<>(preferences);
            values.add(reply.remember());
            setPreferences(values);
        }
    }

    public void setPreferences(List<String> values) {
        if (values == null || values.size() > 500 || values.stream().anyMatch(Objects::isNull)) {
            throw new VisitorException(400, "请检查偏好条数和内容");
        }
        List<String> clean = values.stream().map(String::strip).filter(s -> !s.isEmpty()).distinct().toList();
        if (clean.stream().anyMatch(s -> s.length() > 40 || s.chars().anyMatch(Character::isISOControl))) {
            throw new VisitorException(400, "每条偏好最多 40 字，不能含控制字符");
        }
        preferences = clean;
    }

    public void setMemory(boolean enabled) {
        memory = enabled;
    }

    public void saveDraft(String name, String date, boolean dateProvided) {
        expireProposal();
        Chat chat = requireChat(currentId);
        if (chat.draft() == null) throw new VisitorException(409, "没有可保存的行程草稿");
        String start = dateProvided ? date : chat.draft().startDate();
        Trip saved = chat.draft().toBuilder().id(UUID.randomUUID().toString())
                .name(validName(name)).startDate(validDate(start)).build();
        trips.add(0, saved);
        use(chat.toBuilder().draft(null).tripId(saved.id()).build());
    }

    public void rename(String id, String name) {
        changeTrip(id, old -> old.toBuilder().name(validName(name)).build());
    }

    public void reschedule(String id, String date) {
        changeTrip(id, old -> old.toBuilder().startDate(validDate(date)).build());
    }

    public void updateRoute(String id, String origin, String returnPoint, String stay) {
        changeTrip(id, old -> old.toBuilder().origin(location(origin)).returnPoint(location(returnPoint))
                .stay(old.nights() > 0 ? location(stay) : null).build());
    }

    private void changeTrip(String id, UnaryOperator<Trip> change) {
        Trip old = requireTrip(id);
        Trip next = change.apply(old);
        if (next.equals(old)) return;
        if (currentId != null && id.equals(requireChat(currentId).tripId())) expireProposal();
        trips.set(trips.indexOf(old), next.toBuilder().revision(old.revision() + 1).build());
    }

    public void deleteTrip(String id) {
        trips.remove(requireTrip(id));
        if (currentId != null && id.equals(requireChat(currentId).tripId())) expireProposal();
        chats.replaceAll(c -> id.equals(c.tripId()) ? c.toBuilder().tripId(null).build() : c);
    }

    /** 客户端只能同意或取消；变更内容始终取自已提交的服务端提案快照。 */
    public void decide(boolean accept) {
        if (currentId == null) throw new VisitorException(409, "请重新提出改程请求");
        Chat chat = requireChat(currentId);
        Reply last = chat.last();
        if (last == null || last.card() != Card.CHANGE || last.trip() == null) {
            throw new VisitorException(409, "请重新提出改程请求");
        }
        if (!accept) {
            replaceLast(chat, new Reply("已取消改程，行程和费用保持不变。"));
            return;
        }
        if (chat.proposalExpiresAt() == null || clock.millis() >= chat.proposalExpiresAt()) {
            throw new VisitorException(409, "改程建议已过期，请重新提出请求");
        }
        Trip old = checkProposal(chat, last.trip());
        Trip updated = last.trip().toBuilder().revision(old.revision() + 1).build();
        if (chat.draft() == null) trips.set(trips.indexOf(old), updated);
        else chat = chat.toBuilder().draft(updated).build();
        String summary = !updated.hasPrice()
                ? "费用待核实。"
                : "目前合计 " + updated.total() + " 元" + (updated.pending() ? "，未含待核价项目。" : "。");
        replaceLast(chat, Reply.builder().card(Card.BILL).trip(updated)
                .text((chat.draft() == null ? "已更新行程。" : "已更新草稿。") + summary).build());
    }

    /** 发布和执行各校验一次：不能跨会话写入、挪用旧版本或替换成另一趟旅行。 */
    private Trip checkProposal(Chat chat, Trip proposal) {
        Trip current = chat.draft() != null ? chat.draft() : requireTrip(chat.tripId());
        if (proposal == null || proposal.visits().isEmpty()
                || !current.id().equals(proposal.id()) || current.revision() != proposal.revision()
                || !Objects.equals(current.name(), proposal.name()) || !current.destination().equals(proposal.destination())
                || proposal.equals(current)) {
            throw new VisitorException(409, "行程已变动，请重新提出改程请求");
        }
        if (!Objects.equals(current.startDate(), proposal.startDate())) validDate(proposal.startDate());
        return current;
    }

    private void expireProposal() {
        if (currentId == null) return;
        Chat chat = requireChat(currentId);
        if (chat.last() != null && chat.last().card() == Card.CHANGE) {
            replaceLast(chat, new Reply("该改程建议已失效。需要调整时，请重新提出请求。"));
        }
    }

    private void replaceLast(Chat chat, Reply reply) {
        var turns = new ArrayList<>(chat.turns());
        int last = turns.size() - 1;
        turns.set(last, turns.get(last).toBuilder().reply(reply).build());
        use(chat.toBuilder().turns(turns).proposalExpiresAt(null).build());
    }

    private void use(Chat chat) {
        currentId = chat.id();
        chats.removeIf(c -> currentId.equals(c.id()));
        chats.add(0, chat);
    }

    private Chat requireChat(String id) {
        return chats.stream().filter(c -> c.id().equals(id)).findFirst()
                .orElseThrow(() -> new VisitorException(400, "会话不存在"));
    }

    private Trip requireTrip(String id) {
        return trips.stream().filter(t -> t.id().equals(id)).findFirst()
                .orElseThrow(() -> new VisitorException(400, "行程不存在"));
    }

    private static String validDate(String date) {
        if (date == null) return null;
        LocalDate departure = LocalDate.parse(date);
        if (departure.isBefore(LocalDate.now(ZoneId.of("Asia/Shanghai"))) || departure.getYear() > 9998) {
            throw new VisitorException(400, "请选择今天或之后的日期");
        }
        return departure.toString();
    }

    private static String location(String value) {
        if (value == null) return null;
        String text = value.strip();
        if (text.isEmpty() || text.length() > 80 || text.chars().anyMatch(Character::isISOControl)) {
            throw new VisitorException(400, "请检查地点名称");
        }
        return text;
    }

    private static String validName(String value) {
        String text = value == null ? "" : value.strip();
        if (text.isEmpty() || text.length() > 40 || text.chars().anyMatch(Character::isISOControl)) {
            throw new VisitorException(400, "行程名请填写 1–40 个字");
        }
        return text;
    }
}
