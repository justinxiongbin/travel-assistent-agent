package com.yq.travel.agent.planning;

import com.yq.travel.agent.weather.ForecastWindow;
import com.yq.travel.agent.weather.WeatherTools.Report;
import com.yq.travel.entity.dto.visitor.Card;
import com.yq.travel.entity.dto.visitor.PlanDetails;
import com.yq.travel.entity.dto.visitor.Reply;
import com.yq.travel.entity.dto.visitor.Trip;
import com.yq.travel.entity.dto.visitor.Visit;
import com.yq.travel.entity.dto.visitor.Workspace;
import com.yq.travel.framework.exception.VisitorException;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 只生成待用户确认的预览，不写数据库、不执行命令，也不访问用户指定的网址。 */
@Slf4j
@RequiredArgsConstructor
public final class TravelPreviewTools {

    private final Workspace workspace;

    private final PlanDetails conditions;

    private final String question;

    private final Map<String, Object> context;

    private final LocalDate today;

    private final boolean regenerate;

    private final ItineraryPlanner planner;

    private final TravelLookupTools lookup;

    private final TravelEvents events;

    private final TravelTurn turn;

    /**
     * 接收模型从用户问题中提取的行程要求，检查参数后调用 plan。缺少目的地、人数或天数就先追问。
     *
     * @param change 是否修改已有行程
     * @param city 目的地城市
     * @param travelers 同行人数
     * @param days 行程总天数
     * @param budget 预算金额，0 表示取消预算
     * @param perPerson 是否按人均计算预算
     * @param date 行程首日
     * @param day 局部修改的天次，从 1 开始
     * @param period 局部修改的时段
     * @param onlyIfRain 是否仅在降雨时改程
     * @param keepVisits 是否保留所有地点
     * @param keywords 用于高德查询的短地名或地点类别
     * @return 直接返回给用户的文字；完整回复留在本轮的 TravelTurn 中，供 TravelAgent 取用
     */
    @Tool(name = "planTrip", description = "规划、补充条件、重新规划或修改行程。条件不足也要调用，由工具追问。"
            + "自动查询天气、地点和路线，规划时直接调用本工具，不要先逐个查询。未明确的条件省略，不能猜测。",
            readOnly = true, concurrencySafe = false, returnDirect = true)
    public String planTrip(
            @ToolParam(name = "change", description = "修改当前行程时为 true", required = false) Boolean change,
            @ToolParam(name = "city", description = "目的地，非出发地", required = false) String city,
            @ToolParam(name = "travelers", description = "人数 1 至 30", required = false) Integer travelers,
            @ToolParam(name = "days", description = "总天数 1 至 30，不是第几天", required = false) Integer days,
            @ToolParam(name = "budget", description = "人民币整数元，取消预算为 0", required = false) Integer budget,
            @ToolParam(name = "perPerson", description = "人均预算时为 true", required = false) Boolean perPerson,
            @ToolParam(name = "date", description = "行程第一天 yyyy-MM-dd，未定省略", required = false) String date,
            @ToolParam(name = "day", description = "仅改第几天，从 1 起", required = false) Integer day,
            @ToolParam(name = "period", description = "DAY、MORNING、AFTERNOON 或 EVENING", required = false) String period,
            @ToolParam(name = "onlyIfRain", description = "仅当目标天下雨才改程，必须给 day", required = false)
            Boolean onlyIfRain,
            @ToolParam(name = "keepVisits", description = "仅改变人数、日期或预算，保留全部地点", required = false)
            Boolean keepVisits,
            @ToolParam(name = "keywords", description = "1 至 8 个高德搜索词，优先用户点名地点，不含隐私", required = false)
            List<String> keywords) {
        return turn.preview("planTrip", () -> plan(new TravelIntent(Boolean.TRUE.equals(change), city, travelers, days,
                budget, perPerson, date, day, period, Boolean.TRUE.equals(onlyIfRain),
                Boolean.TRUE.equals(keepVisits), keywords).checked()));
    }

    /**
     * 校验用户授权、原始话语和偏好，不直接写入记忆。
     *
     * @param preference 明确要求保存的一条旅行偏好
     * @return 记忆预览或需要用户补充的提示
     */
    @Tool(name = "rememberPreference", description = "仅在用户明确要求长期记住一条旅行偏好时生成预览，"
            + "不得保存个人身份、地址、联系方式或敏感信息。",
            readOnly = true, concurrencySafe = false, returnDirect = true)
    public String rememberPreference(
            @ToolParam(name = "preference", description = "不超过 40 字的一条旅行偏好") String preference) {
        return turn.preview("rememberPreference", () -> {
            if (!workspace.memoryEnabled()) {
                return new Reply("如需长期记住偏好，请先在「我的」开启个性化记忆。");
            }
            // 用户授权看原问题，不能仅凭模型传入的偏好判断。
            if (!question.matches("(?s).*(记住|记下|记得|以后都|偏好里|帮我记录).*")
                    || question.contains("别记") || question.contains("不要记")
                    || preference == null || preference.isBlank() || preference.length() > 40
                    || preference.chars().anyMatch(Character::isISOControl) || preference.matches(".*[0-9]{7,}.*")) {
                return new Reply("请明确说出要我记住的一条旅行偏好，或在「我的」里编辑。");
            }
            return Reply.builder()
                    .text("本次偏好：" + preference + "。提交后可在「我的」里修改。")
                    .remember(preference)
                    .build();
        });
    }

    /**
     * 依据当前行程明细试算费用，不修改已保存预算。
     *
     * @param budget 本次比较的预算上限；省略时使用当前行程预算
     * @param perPerson 是否按人均预算折算总额
     * @return 服务端核算的费用说明或缺少行程的提示
     */
    @Tool(name = "quoteBudget", description = "核算当前行程总费用、人均费用和预算差额，不修改行程。",
            readOnly = true, concurrencySafe = false, returnDirect = true)
    public String quoteBudget(
            @ToolParam(name = "budget", description = "试算预算，整数元", required = false) Integer budget,
            @ToolParam(name = "perPerson", description = "是否人均预算", required = false) Boolean perPerson) {
        return turn.preview("quoteBudget", () -> {
            Trip trip = workspace.trip();
            if (trip == null) {
                return new Reply("还没有可核算的行程，先告诉我目的地、人数和天数吧。");
            }
            Integer limit = trip.budget();
            if (budget != null && budget > 0 && budget <= 999999) {
                limit = budget * (Boolean.TRUE.equals(perPerson) ? trip.travelers() : 1);
            }
            return Reply.builder().card(Card.BILL).trip(trip).text(price(trip, limit)).build();
        });
    }

    /**
     * 新建行程或调整原行程：先补齐条件、查天气，再调用 planner.build 安排地点和费用，最后返回预览。
     *
     * @param intent 经过输入校验的行程参数
     * @return 行程预览、追问或保留原行程的原因
     */
    private Reply plan(TravelIntent intent) {
        Trip current = workspace.trip();
        boolean change = intent.change() || current != null && !current.id().isEmpty();
        if (change && current == null) {
            return new Reply("先打开需要修改的行程，再告诉我想调整哪里。");
        }
        if (change && intent.city() != null && !normalized(intent.city()).equals(normalized(current.destination()))) {
            return new Reply("切换目的地请点右上角的加号另开一趟旅行，原行程会保留。");
        }

        // 优先用本次提出的要求，没提到的沿用已确认的条件。改程时保留原目的地，不读取其他未确认的预览。
        String city = change ? current.destination() : first(intent.city(), conditions.destination());
        Integer people = first(intent.travelers(), conditions.travelers());
        Integer days = first(intent.days(), conditions.dayCount());
        Integer budget = first(intent.budget(), conditions.budgetAmount());
        if (budget != null && budget == 0) {
            budget = null;
        }
        String start = first(intent.date(), conditions.startDate());
        boolean perPerson = intent.budget() == null ? conditions.perPersonBudget()
                : Boolean.TRUE.equals(intent.perPerson());
        if (people != null && (people < 1 || people > 30)) {
            return new Reply("这次有几个人同行？目前能安排 1 到 30 人。");
        }
        if (days != null && (days < 1 || days > 30)) {
            return new Reply("想玩几天？目前一次可以安排 1 到 30 天。");
        }
        if (budget != null && (budget < 1 || budget > 999999)) {
            return new Reply("预算请填 1 到 999999 元，或告诉我不限预算。");
        }
        if (start != null && date(start).isBefore(today) && (!change || !Objects.equals(start, current.startDate()))) {
            return new Reply("出发日期已经过去了，想改到哪一天出发？");
        }
        PlanDetails details = new PlanDetails(city, people, days, budget, perPerson, start, false, null);
        List<String> missing = new ArrayList<>();
        if (city == null) {
            missing.add("想去哪里");
        }
        if (people == null) {
            missing.add("几个人同行");
        }
        if (days == null) {
            missing.add("玩几天");
        }
        if (!missing.isEmpty()) {
            log.info("行程条件不足，需追问：{}，暂不查询天气与地点", String.join("、", missing));
            return Reply.builder().awaitingDetails(true).planDetails(details)
                    .text(String.join("，", missing) + "？").build();
        }
        if (intent.day() != null && (intent.day() < 1 || intent.day() > days)) {
            return new Reply("这个日期不在行程里，请核对要调整的是第几天。");
        }
        if (intent.onlyIfRain() && (!change || start == null || intent.day() == null)) {
            return new Reply("请先确定出发日期和要调整的那一天，才能按预报决定是否改程。");
        }

        // 查询出游日期的预报。用户要求“下雨才改”时，只有预报确认目的地当天有雨才调整行程。
        List<Report> reports = reports(details, change ? intent.day() : null);
        if (intent.onlyIfRain()) {
            if (reports.isEmpty()) {
                LocalDate target = date(start).plusDays(intent.day() - 1L);
                ForecastWindow window = new ForecastWindow(today);
                if (!window.covers(target)) {
                    return new Reply(window.explain(details.destination(), target) + "原行程不变。");
                }
                return new Reply("查不到出行日的天气预报，暂不改动原行程。");
            }
            if (!reports.get(0).rainy()) {
                return TravelLookupTools.weatherReply(reports.get(0), "预报未提示降雨，原行程不变。");
            }
        }
        if (change && current.visits().isEmpty() && (intent.day() != null || intent.keepVisits())) {
            return new Reply("原行程没有可核对的地点明细。请先重新规划整趟行程。");
        }
        if (regenerate && current != null) {
            context.put("avoidRepeating", current.visits().stream().map(Visit::name).toList());
        }
        Trip trip = planner.build(details, intent, change ? current : null, context, reports, events, turn);
        if (trip.equals(current)) {
            return new Reply("这次安排没有变化，原行程保持不变。");
        }
        return summarize(trip, change ? current : null, reports);
    }

    /**
     * 按出发日期和天数查目的地预报。没定出发日期就跳过，只改某一天就只查当天。
     *
     * @param details 本次行程条件
     * @param day 局部调整的天次；整趟行程传 null
     * @return 按行程顺序排列的有效预报
     */
    private List<Report> reports(PlanDetails details, Integer day) {
        if (details.startDate() == null) {
            log.info("行程出发日期待定，跳过远程天气 MCP 查询，继续规划");
            return List.of();
        }
        events.status("正在核对出游日期和当地预报");
        LocalDate start = date(details.startDate());
        LocalDate first = day == null ? start : start.plusDays(day - 1L);
        LocalDate last = day == null ? start.plusDays(details.dayCount() - 1L) : first;
        ForecastWindow window = new ForecastWindow(today);
        // 从行程日期里选出目前能查到预报的那几天，一次查询整段日期，不逐天调用天气 MCP。
        LocalDate from = first.isBefore(today) ? today : first;
        LocalDate to = last.isAfter(window.lastDay()) ? window.lastDay() : last;
        if (from.isAfter(to)) {
            log.info("行程日期{}至{}超出预报范围（北京时间{}至{}），未调用远程天气 MCP",
                    first, last, today, window.lastDay());
            return List.of();
        }
        return lookup.forecasts(details.destination(), from, (int) ChronoUnit.DAYS.between(from, to) + 1);
    }

    /**
     * 把行程、费用和天气来源放进预览卡片。改程时，如果新旧行程都有预估总价，再显示差额。
     *
     * @param trip 建议行程
     * @param current 修改前的行程，新规划为 null
     * @param reports 可用于本次建议的预报
     * @return 带费用和来源的行程卡片
     */
    private Reply summarize(Trip trip, Trip current, List<Report> reports) {
        String summary = trip.destination() + "，" + trip.travelers() + "人，" + trip.dayCount() + "天，"
                + (trip.startDate() == null ? "日期待定" : trip.startDate() + "出发") + "。";
        if (current != null) {
            int diff = trip.total() - current.total();
            String comparison = !trip.hasPrice() || !current.hasPrice() ? "暂不能比较费用。"
                    : diff == 0 ? "已估项目金额不变。" : "已估项目" + (diff > 0 ? "增加" : "减少") + Math.abs(diff) + "元。";
            summary = "调整建议：" + summary + comparison + "确认后才会更新。";
        }
        String stops = trip.visits().stream()
                .filter(visit -> current == null || !current.visits().contains(visit))
                .limit(4)
                .map(ItineraryPlanner::brief)
                .collect(Collectors.joining("；"));
        String text = summary + (stops.isEmpty() ? "" : "\n" + stops) + "\n" + price(trip, trip.budget());
        String reference = "地点与可用路段：高德地图。费用是规划估算，不是实时售价。";
        if (!reports.isEmpty()) {
            // 逐日列出天气，同一条预报来源只在卡片末尾显示一次。
            Stream<String> days = reports.stream().map(TravelLookupTools::reportSource);
            Stream<String> attributions = reports.stream().flatMap(Report::attributions).distinct();
            reference += "\n" + Stream.concat(days, attributions).collect(Collectors.joining("\n"));
        } else if (trip.startDate() != null) {
            reference += "\n未取得出游日预报，未按天气调整。";
        }
        return Reply.builder()
                .card(current == null ? Card.PLAN : Card.CHANGE)
                .trip(trip)
                .text(text)
                .source(reference)
                .build();
    }

    /**
     * 用已估算的费用算总价和人均价，有预算时再算剩余或超支金额。待核价项目不计入总价。
     *
     * @param trip 待核算的行程
     * @param limit 总预算上限，未设置时为 null
     * @return 预算对比文字
     */
    private String price(Trip trip, Integer limit) {
        if (!trip.hasPrice()) {
            return "费用还需要核实，暂时无法合计。";
        }
        int total = trip.total();
        String diff = limit == null ? "" : total > limit ? "已超出预算" + (total - limit) + "元。"
                : "按已估项目，预算剩余" + (limit - total) + "元。";
        return "预估合计" + total + "元，人均约" + trip.perPerson() + "元。" + diff
                + (trip.pending() ? "待核价项目未计入。" : "") + "不含往返大交通。";
    }

    /**
     * 校验模型给出的首日是否可用于推算行程日期。
     *
     * @param value ISO 日期字符串
     * @return 有效日期
     */
    private LocalDate date(String value) {
        try {
            LocalDate result = LocalDate.parse(value);
            if (result.getYear() > 9998) {
                throw new DateTimeException("invalid year");
            }
            return result;
        } catch (DateTimeException ex) {
            throw new VisitorException(422, "请核对出行日期。");
        }
    }

    /**
     * 统一城市简称与带“市”后缀的行政区名称。
     *
     * @param city 原始城市名
     * @return 用于判断是否跨城的名称
     */
    private String normalized(String city) {
        return city.strip().replaceFirst("市$", "");
    }

    /**
     * 合并本次明确给出的条件和已经确认的条件。
     *
     * @param item 新值
     * @param fallback 已确认的原值
     * @param <T> 条件类型
     * @return 新值为空则沿用原值
     */
    private <T> T first(T item, T fallback) {
        return item == null ? fallback : item;
    }

}
