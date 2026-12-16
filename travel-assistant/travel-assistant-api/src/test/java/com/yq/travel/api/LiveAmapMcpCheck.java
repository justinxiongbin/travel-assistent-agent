package com.yq.travel.api;

import com.yq.travel.agent.amap.AmapMcpPlaces;
import com.yq.travel.agent.amap.AmapMcpPlaces.Detail;
import com.yq.travel.agent.amap.AmapMcpPlaces.Spot;
import com.yq.travel.api.model.TripMapRequest;
import com.yq.travel.api.service.visitor.TripMapService;
import com.yq.travel.entity.dto.visitor.Principal;
import com.yq.travel.entity.dto.visitor.Trip;
import com.yq.travel.entity.dto.visitor.Visit;
import com.yq.travel.entity.dto.visitor.Workspace;
import com.yq.travel.service.visitor.VisitorAccountService;
import com.yq.travel.service.visitor.VisitorWorkspaceService;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** 仅显式运行的官方高德 MCP 联调入口。只查询固定公共地点，不调用模型或自建天气服务。 */
public final class LiveAmapMcpCheck {

    private static final String DATABASE = "jdbc:h2:mem:amap_mcp_check";

    private static final String CITY = "长沙市";

    /** 工具类不允许实例化。 */
    private LiveAmapMcpCheck() {
    }

    /**
     * 仅接受公开地点确认开关，不接收外部地址、地点、凭据或额外 Spring 参数。
     *
     * @param args 唯一允许的参数为 --public-places
     */
    public static void main(String[] args) {
        if (args.length != 1 || !"--public-places".equals(args[0])) {
            System.exit(2);
        }
        SpringApplication app = new SpringApplication(ApiApplication.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        try (ConfigurableApplicationContext context = app.run(
                "--spring.profiles.active=test",
                "--spring.main.banner-mode=off",
                "--logging.level.root=OFF",
                "--spring.datasource.url=" + DATABASE + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "--spring.datasource.driver-class-name=org.h2.Driver",
                "--spring.datasource.username=sa",
                "--spring.datasource.password=",
                "--spring.sql.init.mode=always",
                "--spring.sql.init.schema-locations=classpath:api-h2.sql",
                "--TRAVEL_ASSISTANT_AI_MODEL=none",
                "--TRAVEL_ASSISTANT_AI_EMBEDDING_PROVIDER=none",
                "--TRAVEL_ASSISTANT_QDRANT_ENABLED=false",
                "--TRAVEL_ASSISTANT_MCP_URL=http://127.0.0.1:1/mcp")) {
            // 任何联调调用和账号写入前，先验证实际连接是指定 H2 内存库。
            try (Connection connection = context.getBean(DataSource.class).getConnection()) {
                String database = connection.getMetaData().getURL().split(";", 2)[0];
                if (!DATABASE.equals(database) || context.getEnvironment().matchesProfiles("fixture")) {
                    throw new IllegalStateException();
                }
            }
            check(context);
        } catch (Exception ex) {
            // 异常链可能包含传输地址和凭据，只输出异常类型及固定工具名，不打印具体响应和堆栈。
            System.err.println("高德 MCP 联调失败，阶段=运行联调，原因=测试环境或业务检查未通过，错误类型="
                    + ex.getClass().getSimpleName());
            System.exit(1);
        }
    }

    /**
     * 从官方搜索和详情中取得两站的真实标识与坐标，再走实际行程导入和导航业务。
     *
     * @param context 仅绑定内存库及生产高德客户端的测试上下文
     */
    private static void check(ConfigurableApplicationContext context) {
        AmapMcpPlaces places = context.getBean(AmapMcpPlaces.class);
        List<Spot> spots = verify("maps_text_search", () -> List.of(
                find(places, "湖南省博物馆", "湖南博物院"), find(places, "五一广场", "长沙五一广场")));
        List<Detail> details = verify("maps_search_detail", () -> List.of(
                places.detail(spots.get(0).id()), places.detail(spots.get(1).id())));
        Detail from = details.get(0);
        Detail to = details.get(1);
        verify("maps_around_search", () -> places.around(from.longitude(), from.latitude(), "美食", 1500));
        verify("maps_direction_transit_integrated", () -> places.transit(CITY,
                from.longitude(), from.latitude(), to.longitude(), to.latitude()));

        // 链接生成不使用模拟返回，实际执行账号、版本、POI 及完整高德 URI 白名单校验。
        Trip trip = Trip.builder().id(UUID.randomUUID().toString()).name("公开地点联调").destination(CITY)
                .dayCount(1).travelers(1).visits(List.of(
                        visit(from, "09:00", "11:00"), visit(to, "13:00", "15:00"))).build();
        String authorization = save(context, trip);
        TripMapService maps = context.getBean(TripMapService.class);
        verify("maps_schema_personal_map", () -> maps.personal(authorization, "127.0.0.1",
                new TripMapRequest(trip.id(), trip.revision(), true, null)));
        verify("maps_schema_navi", () -> maps.navigation(authorization, "127.0.0.1",
                new TripMapRequest(trip.id(), trip.revision(), true, 1)));
    }

    /**
     * 只采纳指定公共地点或其更名后的候选，不用首条无关结果兜底。
     *
     * @param places 正式高德搜索服务
     * @param keyword 固定搜索词
     * @param alias 允许的公开别名
     * @return 对应的高德候选
     */
    private static Spot find(AmapMcpPlaces places, String keyword, String alias) {
        return places.search(CITY, keyword).stream()
                .filter(spot -> spot.name().equals(keyword) || spot.name().equals(alias))
                .findFirst()
                .orElseThrow();
    }

    /**
     * 仅使用已核验的公共地点构造行程站点。
     *
     * @param detail 官方地点详情
     * @param start 活动开始时间
     * @param end 活动结束时间
     * @return 供测试工作区保存的站点
     */
    private static Visit visit(Detail detail, String start, String end) {
        return new Visit(1, start, end, detail.name(), null, detail.longitude(), detail.latitude(),
                null, detail.id(), null, null, List.of(), null);
    }

    /**
     * 在独立 H2 账号下保存行程，提交后再执行外部调用。
     *
     * @param context 已验证的内存库上下文
     * @param trip 两个公开地点组成的行程
     * @return 仅本次进程使用的登录请求头
     */
    private static String save(ConfigurableApplicationContext context, Trip trip) {
        VisitorAccountService accounts = context.getBean(VisitorAccountService.class);
        VisitorWorkspaceService workspaces = context.getBean(VisitorWorkspaceService.class);
        String authorization = "Bearer " + RegistrationFixtures.register(accounts).token();
        context.getBean(TransactionTemplate.class).executeWithoutResult(status -> {
            Principal principal = accounts.identity(authorization, true);
            Workspace next = Workspace.builder().trips(List.of(trip)).build();
            workspaces.persist(principal, workspaces.read(principal), next, null, "saveDraft");
        });
        return authorization;
    }

    /**
     * 验证非空业务结果，仅输出通过的固定工具名和耗时。
     *
     * @param tool 固定工具名
     * @param action 生产业务调用
     * @param <T> 业务结果类型
     * @return 经业务层校验的结果
     */
    private static <T> T verify(String tool, Supplier<T> action) {
        long started = System.nanoTime();
        System.out.println("开始检查高德 MCP 工具，工具=" + tool);
        T result;
        try {
            result = action.get();
        } catch (RuntimeException ex) {
            System.err.printf("高德 MCP 工具检查失败，阶段=调用工具，工具=%s，原因=调用未完成，错误类型=%s，耗时%dms%n",
                    tool, ex.getClass().getSimpleName(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            throw ex;
        }
        long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        if (result == null || result instanceof List<?> rows && rows.isEmpty()
                || result instanceof String text && text.isBlank()) {
            System.err.printf("高德 MCP 工具检查失败，阶段=校验结果，工具=%s，原因=结果为空，错误类型=无效响应，耗时%dms%n",
                    tool, elapsed);
            throw new IllegalStateException();
        }
        System.out.printf("高德 MCP 工具检查通过，工具=%s，耗时%dms%n", tool, elapsed);
        return result;
    }

}
