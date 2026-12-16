package com.yq.travel.api;

import com.yq.travel.agent.weather.WeatherTools;
import com.yq.travel.api.controller.visitor.MapController;
import com.yq.travel.api.model.PreviewRequest;
import com.yq.travel.api.model.PreviewResult;
import com.yq.travel.api.service.visitor.VisitorApplicationService;
import com.yq.travel.entity.dto.visitor.AuthSession;
import com.yq.travel.entity.dto.visitor.Trip;
import com.yq.travel.entity.dto.visitor.Visit;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.exception.VisitorException;
import com.yq.travel.service.visitor.VisitorAccountService;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.ZoneId;

/** 通过 run-dev.ps1 -CheckLive 显式运行；仅使用公开地名，禁止连接业务库。 */
public final class LiveTravelCheck {

    /** 只允许通过显式命令启动联调，不创建工具实例。 */
    private LiveTravelCheck() {
    }

    /**
     * 在 H2 内存库中核验远程天气、模型、地点和路段。逐项输出结果，失败时以非零状态退出。
     *
     * @param args 仅接受 --public-places，表示允许使用公共地点执行实网联调
     */
    public static void main(String[] args) {
        if (args.length != 1 || !"--public-places".equals(args[0])) {
            throw new IllegalArgumentException();
        }
        SpringApplication app = new SpringApplication(ApiApplication.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        String phase = "启动";
        try (ConfigurableApplicationContext context = app.run(
                "--spring.profiles.active=test",
                "--logging.level.root=ERROR",
                "--logging.level.com.yq.travel.agent.amap=WARN",
                "--spring.datasource.url=jdbc:h2:mem:livecheck;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "--spring.datasource.username=sa",
                "--spring.datasource.password=",
                "--spring.datasource.driver-class-name=org.h2.Driver",
                "--spring.sql.init.mode=always",
                "--spring.sql.init.schema-locations=classpath:api-h2.sql",
                "--TRAVEL_ASSISTANT_QDRANT_ENABLED=false",
                "--TRAVEL_ASSISTANT_AI_EMBEDDING_PROVIDER=none",
                "--TRAVEL_ASSISTANT_MCP_URL=" + System.getenv().getOrDefault(
                        "TRAVEL_ASSISTANT_MCP_URL", "http://127.0.0.1:8002/mcp"))) {
            try (Connection connection = context.getBean(DataSource.class).getConnection()) {
                if (!connection.getMetaData().getURL().startsWith("jdbc:h2:mem:livecheck")) {
                    throw new IllegalStateException();
                }
            }

            // 选取原有四日窗口之外的日期，防止旧版本在调用天气 MCP 前就拒绝请求。
            phase = "和风天气十日预报";
            LocalDate target = LocalDate.now(ZoneId.of("Asia/Shanghai")).plusDays(5);
            Response<WeatherTools.Report> weather = context.getBean(WeatherTools.class).forecast("大理市", target);
            if (!weather.getIsSuccess()) {
                phase += "（" + weather.getMessage() + "请检查天气 MCP 日志）";
                throw new IllegalStateException();
            }
            WeatherTools.Report report = weather.getData();
            if (!target.toString().equals(report.date()) || !report.isForecast()) {
                throw new IllegalStateException();
            }
            System.out.println("和风天气预报检查通过，目标日期=" + target + "，获取时间=" + report.reportedAt());

            // 仅在已确认的 H2 内存库中注册一次性测试账号，不使用真实用户或输出凭据。
            phase = "内存库账号注册";
            AuthSession session = RegistrationFixtures.register(context.getBean(VisitorAccountService.class));
            String authorization = "Bearer " + session.token();

            phase = "模型与高德地点";
            PreviewResult previewResult = context.getBean(VisitorApplicationService.class).preview(authorization,
                    new PreviewRequest(0L, "两个人在泉州市一日游，只安排开元寺和西街两站，请直接规划。", false, true));
            Trip trip = previewResult.reply().trip();
            if (trip == null || !trip.destination().contains("泉州") || trip.visits().size() != 2) {
                throw new IllegalStateException();
            }
            System.out.println("模型与地点检查通过，站点数=" + trip.visits().size());

            phase = "高德路径规划";
            Visit leg = trip.visits().get(1);
            if (leg.meters() == null || leg.seconds() == null || leg.polyline().isEmpty()) {
                throw new IllegalStateException();
            }
            System.out.println("高德路径检查通过，已取得距离、时长和路线");

            phase = "高德静态地图";
            ResponseEntity<byte[]> map = context.getBean(MapController.class).map(
                    authorization, leg.longitude(), leg.latitude(), 14, 400, 300, new MockHttpServletRequest());
            if (map.getBody() == null) {
                throw new IllegalStateException();
            }
            System.out.println("高德静态地图检查通过，图片字节数=" + map.getBody().length);
        } catch (Exception ex) {
            // 异常原文可能包含业务数据和服务地址，只展示固定原因及安全诊断字段。
            String reason = ex instanceof VisitorException failure
                    ? "服务未能完成请求，业务状态=" + failure.status() : "调用或结果校验未通过";
            System.err.println("旅行服务联调失败，阶段=" + phase + "，原因=" + reason
                    + "，错误类型=" + ex.getClass().getSimpleName());
            System.exit(1);
        }
    }

}
