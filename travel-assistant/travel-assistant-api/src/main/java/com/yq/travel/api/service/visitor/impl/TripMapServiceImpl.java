package com.yq.travel.api.service.visitor.impl;

import com.yq.travel.agent.amap.AmapMcpClient;
import com.yq.travel.api.model.TripMapLink;
import com.yq.travel.api.model.TripMapRequest;
import com.yq.travel.api.model.WorkspaceContext;
import com.yq.travel.api.security.SignInLimiter;
import com.yq.travel.api.service.visitor.TripMapService;
import com.yq.travel.entity.dto.visitor.Principal;
import com.yq.travel.entity.dto.visitor.Trip;
import com.yq.travel.entity.dto.visitor.Visit;
import com.yq.travel.framework.exception.VisitorException;
import com.yq.travel.service.visitor.VisitorAccountService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 从登录账号的已保存行程中投影必要地点数据，不接收模型或客户端拼装的地图指令。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TripMapServiceImpl implements TripMapService {

    private static final String PERSONAL_TOOL = "maps_schema_personal_map";

    private static final String NAVIGATION_TOOL = "maps_schema_navi";

    private static final Pattern POI_ID = Pattern.compile("[A-Za-z0-9_-]{1,128}");

    private static final Pattern PERSONAL_LINK = Pattern.compile(
            "amapuri://workInAmap/createWithToken\\?polymericId=mcp_[0-9a-f]{32}&from=MCP");

    private static final String DECIMAL = "(-?(?:0|[1-9][0-9]{0,2})(?:\\.[0-9]{1,18})?)";

    private static final Pattern NAVIGATION_LINK = Pattern.compile(
            "amapuri://navi\\?sourceApplication=amap_mcp&lon=" + DECIMAL + "&lat=" + DECIMAL + "&dev=1&style=2");

    private final WorkspaceReader workspaceReader;

    private final VisitorAccountService visitorAccountService;

    private final SignInLimiter signInLimiter;

    private final AmapMcpClient amapMcpClient;

    /**
     * 逐站校验本人已保存行程，按原顺序组织高德个人地图的分天线路。
     *
     * @param authorization 登录凭据
     * @param remoteAddress 请求来源地址
     * @param request 行程引用和本次授权
     * @return 经白名单核验的个人地图链接
     * @throws VisitorException 权限、版本、地点或上游响应无效时抛出
     */
    @Override
    public TripMapLink personal(String authorization, String remoteAddress, TripMapRequest request) {
        WorkspaceContext context = authorize(authorization, remoteAddress, request);
        if (request.visitIndex() != null) {
            throw new VisitorException(400, "导入整趟行程时无需指定单个站点");
        }
        Trip trip = savedTrip(context, request);
        if (trip.visits().isEmpty()) {
            throw new VisitorException(422, "行程尚无可导入的地点，请先完善行程");
        }

        // 只发送真实地点、坐标和高德编号，不上传行程标题、账号、地址或用户备注。
        Map<Integer, List<Map<String, Object>>> days = new LinkedHashMap<>();
        for (Visit visit : trip.visits()) {
            validatePoint(visit);
            days.computeIfAbsent(visit.day(), day -> new ArrayList<>()).add(Map.of(
                    "name", visit.name(), "lon", visit.longitude(), "lat", visit.latitude(), "poiId", visit.poiId()));
        }
        List<Map<String, Object>> lines = new ArrayList<>(days.size());
        days.forEach((day, points) -> lines.add(Map.of("title", "第" + day + "天", "pointInfoList", points)));
        return generate(authorization, context.principal(), Map.of("orgName", "旅游智能助手", "lineList", lines), null);
    }

    /**
     * 以整趟行程的零基索引选取单个地点，不使用当天局部序号。
     *
     * @param authorization 登录凭据
     * @param remoteAddress 请求来源地址
     * @param request 行程引用、本次授权和目标站点索引
     * @return 与目标坐标一致的导航链接
     * @throws VisitorException 权限、版本、索引、地点或上游响应无效时抛出
     */
    @Override
    public TripMapLink navigation(String authorization, String remoteAddress, TripMapRequest request) {
        WorkspaceContext context = authorize(authorization, remoteAddress, request);
        Trip trip = savedTrip(context, request);
        Integer index = request.visitIndex();
        if (index == null || index < 0 || index >= trip.visits().size()) {
            throw new VisitorException(400, "请选择行程中有效的导航站点");
        }
        Visit visit = trip.visits().get(index);
        validatePoint(visit);
        // 官方导航工具接收十进制字符串，不带地名、地址或行程其他站点。
        Map<String, Object> arguments = Map.of(
                "lon", BigDecimal.valueOf(visit.longitude()).toPlainString(),
                "lat", BigDecimal.valueOf(visit.latitude()).toPlainString());
        return generate(authorization, context.principal(), arguments, visit);
    }

    /**
     * 共用两个入口的来源和账号限额，读取鉴权快照后核对本次授权。
     *
     * @param authorization 登录凭据
     * @param remoteAddress 请求来源地址
     * @param request 本次地图请求
     * @return 在同一只读事务中加载的账号和工作区
     * @throws VisitorException 未登录、未授权或请求过于频繁时抛出
     */
    private WorkspaceContext authorize(String authorization, String remoteAddress, TripMapRequest request) {
        signInLimiter.check("trip-maps:" + remoteAddress);
        WorkspaceContext context = workspaceReader.read(authorization);
        signInLimiter.check("trip-map:" + context.principal().id());
        if (!request.aiConsent()) {
            throw new VisitorException(403, "请先确认将本次行程地点发送给高德地图");
        }
        return context;
    }

    /**
     * 严格匹配本人已保存行程的标识和修订号，不读取当前会话的草稿或未确认建议。
     *
     * @param context 登录账号工作区
     * @param request 客户端提交的行程引用
     * @return 与客户端展示内容对应的已保存行程
     * @throws VisitorException 行程不属于当前用户、不存在或版本已变更时抛出
     */
    private Trip savedTrip(WorkspaceContext context, TripMapRequest request) {
        Trip trip = context.workspace().trips().stream()
                .filter(item -> !item.id().isBlank() && item.id().equals(request.tripId()))
                .findFirst()
                .orElseThrow(() -> new VisitorException(400, "请选择本人已保存的行程"));
        if (trip.revision() != request.revision()) {
            throw new VisitorException(409, "行程已更新，请刷新后重试");
        }
        return trip;
    }

    /**
     * 对旧快照中的坐标缺失、零点占位和异常 POI 编号拒绝外发，不能忽略坏点后仅导入部分行程。
     *
     * @param visit 需要对外发送的已保存地点
     * @throws VisitorException 地点不具备可靠的高德标识或坐标时抛出
     */
    private void validatePoint(Visit visit) {
        Double lon = visit.longitude();
        Double lat = visit.latitude();
        if (visit.poiId() == null || !POI_ID.matcher(visit.poiId()).matches()
                || visit.name().chars().anyMatch(Character::isISOControl)
                || lon == null || lat == null || !Double.isFinite(lon) || !Double.isFinite(lat)
                || Math.abs(lon) > 180 || Math.abs(lat) > 90 || lon == 0 && lat == 0) {
            throw new VisitorException(422, "站点缺少有效的高德地点信息，请重新规划并保存行程");
        }
    }

    /**
     * 在工作区读取事务结束后调用指定的官方工具，校验响应并在交付前复核会话。
     *
     * @param authorization 本次请求的登录凭据
     * @param principal 调用前的账号快照
     * @param arguments 由服务端组装的最小化工具参数
     * @param destination 导航目标，导入个人地图时为 null
     * @return 仅含通过校验的高德链接
     * @throws VisitorException 请求超时、上游异常、链接无效或等待期间会话发生变化时抛出
     */
    private TripMapLink generate(
            String authorization,
            Principal principal,
            Map<String, Object> arguments,
            Visit destination) {
        String tool = destination == null ? PERSONAL_TOOL : NAVIGATION_TOOL;
        String operation = destination == null ? "导入个人地图" : "获取单站导航";
        long started = System.nanoTime();
        log.info("开始调用高德地图服务，操作={}，工具={}", operation, tool);
        String url;
        try {
            url = amapMcpClient.call(tool, arguments);
        } catch (RuntimeException ex) {
            String reason = ex instanceof VisitorException failure && failure.status() == 504
                    ? "高德服务响应超时" : "高德服务未能返回可用结果";
            log.warn("高德地图调用失败，阶段={}，工具={}，原因={}，错误类型={}，耗时{}ms",
                    operation, tool, reason, ex.getClass().getSimpleName(),
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            throw ex;
        }
        // 个人地图链接带有一次性凭据，导航链接含坐标，失败时也只能输出固定原因。
        if (!validLink(url, destination)) {
            String reason = destination == null ? "个人地图链接格式无效" : "导航链接格式无效或目标坐标不符";
            log.warn("拒绝无效的高德应用链接，阶段=链接校验，工具={}，原因={}，错误类型=上游响应无效，耗时{}ms",
                    tool, reason, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            throw new VisitorException(502, "高德地图返回的链接无效，请稍后重试");
        }
        // 等待期间可能退出登录、删除或改动行程，不能把旧快照生成的链接交给已失效的会话。
        Principal current = visitorAccountService.identity(authorization, false);
        if (current.id() != principal.id()) {
            throw new VisitorException(401, "登录已失效，请重新登录");
        }
        if (current.version() != principal.version()) {
            throw new VisitorException(409, "记录已更新，请刷新后再试");
        }
        log.info("高德应用链接校验通过，操作={}，工具={}，耗时{}ms",
                operation, tool, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        return new TripMapLink(url);
    }

    /**
     * 匹配完整 URI 白名单，拒绝额外参数、片段、重定向及与导航目标不一致的坐标。
     *
     * @param url 高德返回的原始文本
     * @param destination 导航目标，导入个人地图时为 null
     * @return 是否属于本次请求允许的高德链接
     */
    private boolean validLink(String url, Visit destination) {
        if (url == null || url.length() > 256) {
            return false;
        }
        if (destination == null) {
            return PERSONAL_LINK.matcher(url).matches();
        }
        Matcher link = NAVIGATION_LINK.matcher(url);
        // 比较十进制数值，允许上游省略末尾零，但不能接受坐标偏移。
        return link.matches()
                && new BigDecimal(link.group(1)).compareTo(BigDecimal.valueOf(destination.longitude())) == 0
                && new BigDecimal(link.group(2)).compareTo(BigDecimal.valueOf(destination.latitude())) == 0;
    }

}
