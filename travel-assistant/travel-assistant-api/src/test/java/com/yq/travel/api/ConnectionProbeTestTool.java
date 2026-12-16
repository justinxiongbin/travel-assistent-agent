package com.yq.travel.api;

import com.alibaba.druid.pool.DruidDataSource;
import com.yq.travel.agent.knowledge.KnowledgeService;
import com.yq.travel.agent.weather.WeatherTools;
import com.yq.travel.api.model.PreviewRequest;
import com.yq.travel.api.model.PreviewResult;
import com.yq.travel.api.model.WorkspaceCommand;
import com.yq.travel.api.service.visitor.VisitorApplicationService;
import com.yq.travel.entity.dto.visitor.AuthSession;
import com.yq.travel.entity.dto.visitor.Evidence;
import com.yq.travel.entity.dto.visitor.Trip;
import com.yq.travel.service.visitor.VisitorAccountService;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSessionFactory;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.util.List;
import java.util.function.Consumer;

/**
 * 仅供显式执行的开发库联调工具，不是 JUnit 测试。公开旅游资料只读；
 * 用户业务表必须在同一连接中全部由临时表遮蔽，任一检查失败都不进入业务写入。
 */
public final class ConnectionProbeTestTool {

    private static final List<String> TABLES = List.of(
            "travel_user", "travel_user_session", "travel_trip", "travel_trip_cost",
            "travel_trip_activity", "travel_message", "travel_conversation", "travel_preference");

    private final VisitorApplicationService visitorApplicationService;

    private final String authorization;

    /**
     * 创建仅操作本次临时会话的联调工具。
     *
     * @param visitorApplicationService 游客业务服务
     * @param authorization 临时会话的认证头，不写日志
     */
    private ConnectionProbeTestTool(
            VisitorApplicationService visitorApplicationService,
            String authorization) {
        this.visitorApplicationService = visitorApplicationService;
        this.authorization = authorization;
    }

    /**
     * 检查天气 MCP 及开发库连接，运行后回滚测试事务，通过控制台报告结果。
     *
     * @param args 仅接受 --temporary-tables，拒绝未经确认的调用
     */
    public static void main(String[] args) {
        check(args.length == 1 && "--temporary-tables".equals(args[0]), "Expected --temporary-tables");
        StandardEnvironment env = new StandardEnvironment();
        String base = env.getRequiredProperty("TRAVEL_ASSISTANT_DB_URL").split("\\?", 2)[0];
        check(base.matches("jdbc:mysql://([a-zA-Z0-9.-]+|\\[[a-fA-F0-9:]+])(:[0-9]{1,5})?/travel_assistant"),
                "Expected a single MySQL host and the travel_assistant development schema");
        String url = base
                + "?serverTimezone=Asia/Shanghai&autoReconnect=false&allowMultiQueries=false&characterEncoding=UTF-8";
        String user = env.getRequiredProperty("TRAVEL_ASSISTANT_DB_USERNAME");
        env.getRequiredProperty("TRAVEL_ASSISTANT_DB_PASSWORD");

        // 不继承线上连接串的额外参数。不能从外部向 Spring 透传命令行参数。
        SpringApplicationBuilder builder = new SpringApplicationBuilder(ApiApplication.class)
                .web(WebApplicationType.NONE);
        try (ConfigurableApplicationContext context = builder.run(
                "--spring.profiles.active=probe",
                "--spring.main.web-application-type=none",
                "--spring.sql.init.mode=never",
                "--spring.datasource.url=" + url,
                "--spring.datasource.initialSize=0",
                "--spring.datasource.minIdle=0",
                "--spring.datasource.maxActive=1",
                "--spring.datasource.maxWait=3000",
                "--spring.datasource.filters=",
                "--spring.datasource.connectionProperties=")) {
            DataSource source = context.getBean(DataSource.class);
            check(source instanceof DruidDataSource pool
                    && pool.getMaxActive() == 1
                    && url.equals(pool.getUrl())
                    && user.equals(pool.getUsername())
                    && pool.getConnectProperties().isEmpty(),
                    "Expected the dedicated single-connection development pool");
            TransactionTemplate transactions = context.getBean(TransactionTemplate.class);
            Environment mybatis = context.getBean(SqlSessionFactory.class).getConfiguration().getEnvironment();
            check(transactions.getTransactionManager() instanceof DataSourceTransactionManager manager
                    && manager.getDataSource() == source && mybatis.getDataSource() == source,
                    "MyBatis and transaction manager must share the probe data source");
            // 在开启事务之前验证天气实况，避免占用开发库事务等待外部服务。
            check(context.getBean(WeatherTools.class).forecast("长沙", null).getIsSuccess(), "MCP weather check failed");
            System.out.println("天气 MCP 初始化、工具列表和实时天气检查通过");

            transactions.executeWithoutResult(status -> {
                try {
                    check(status.isNewTransaction(), "Expected a new outer transaction");
                    probe(context, new JdbcTemplate(source));
                } finally {
                    status.setRollbackOnly();
                }
            });
        }
        System.out.println("MySQL 临时账号、工作区、问答、日期、行程及费用检查通过，测试事务已回滚");
    }

    /**
     * 校验临时表确实遮蔽业务表后执行游客流程；检查失败时抛出异常并由调用方回滚。
     *
     * @param context 处于联调环境的 Spring 上下文
     * @param db 与当前事务使用相同连接的 JDBC 模板
     */
    private static void probe(
            ConfigurableApplicationContext context,
            JdbcTemplate db) {
        Long connection = db.queryForObject("SELECT CONNECTION_ID() WHERE DATABASE() = 'travel_assistant'", Long.class);
        check(connection != null, "Unexpected development schema");
        KnowledgeService knowledgeService = context.getBean(KnowledgeService.class);
        Evidence answer = knowledgeService.exact("湖南博物院的基本陈列和临时展览都免费吗？");
        check(answer != null && answer.faq(), "MySQL FAQ check failed");
        Evidence topic = knowledgeService.retrieve("湖南美术馆摄影拍照可以使用闪光灯和自拍杆吗？", "长沙");
        System.out.println("MySQL 常见问题检查通过，主题检索命中=" + (topic == null ? "否" : "是"));

        for (String table : TABLES) {
            String ddl = definition(db, table);
            check(ddl.startsWith("CREATE TABLE `" + table + "`") && ddl.contains("ENGINE=InnoDB"),
                    "Unexpected source table: " + table);
            db.execute(ddl.replaceFirst("CREATE TABLE", "CREATE TEMPORARY TABLE"));
        }
        for (String table : TABLES) {
            check(definition(db, table).startsWith("CREATE TEMPORARY TABLE `" + table + "`")
                    && Integer.valueOf(0).equals(db.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class)),
                    "Missing or non-empty temporary table: " + table);
        }
        check(connection.equals(db.queryForObject("SELECT CONNECTION_ID()", Long.class)), "Connection changed");

        VisitorAccountService visitorAccountService = context.getBean(VisitorAccountService.class);
        AuthSession auth = RegistrationFixtures.register(visitorAccountService);
        ConnectionProbeTestTool session = new ConnectionProbeTestTool(
                context.getBean(VisitorApplicationService.class), "Bearer " + auth.token());
        session.ask("长沙玩三天，怎么安排行程？");
        session.ask("两个人，总预算 2000 元。");
        session.command("saveDraft", cmd -> {
            cmd.setName("长沙三日游");
            cmd.setStartDate(null);
        });
        session.ask("第二天下午换成室内活动");
        session.command("decide", cmd -> cmd.setAccept(true));
        Trip trip = session.visitorApplicationService.load(session.authorization).workspace().trip();
        check(trip != null && !trip.visits().isEmpty(), "No verified itinerary");
        Integer total = db.queryForObject("SELECT SUM(unit_price * quantity * COALESCE(period_count, 1)) "
                + "FROM travel_trip_cost WHERE cost_basis IN (1, 2)", Integer.class);
        check((total == null ? 0 : total) == trip.total(), "Unexpected persisted bill");
        session.command("reschedule", cmd -> {
            cmd.setId(trip.id());
            cmd.setStartDate("2099-12-31");
        });
        session.command("preferences", cmd -> cmd.setPreferences(List.of("清淡")));
        visitorAccountService.logout(session.authorization);
        check(connection.equals(db.queryForObject("SELECT CONNECTION_ID()", Long.class)), "Connection changed");
    }

    /**
     * 读取当前连接可见的表定义。
     *
     * @param db 联调库访问模板
     * @param table 来自内部白名单的表名
     * @return 数据库返回的建表语句
     */
    private static String definition(JdbcTemplate db, String table) {
        return db.queryForObject("SHOW CREATE TABLE " + table, (rs, row) -> rs.getString(2));
    }

    /**
     * 检查前置条件，不满足时立即停止后续操作。
     *
     * @param success 当前检查是否通过
     * @param message 可安全展示的失败原因
     * @throws IllegalStateException 前置条件未满足
     */
    private static void check(boolean success, String message) {
        if (!success) {
            throw new IllegalStateException(message);
        }
    }

    /**
     * 按当前工作区版本生成预览并提交该轮结果。
     *
     * @param question 联调用的公开旅游问题
     */
    private void ask(String question) {
        PreviewRequest previewRequest = new PreviewRequest(
                visitorApplicationService.load(authorization).version(), question, false, true);
        PreviewResult previewResult = visitorApplicationService.preview(authorization, previewRequest);
        command("commit", cmd -> cmd.setPreviewId(previewResult.previewId()));
    }

    /**
     * 使用最新工作区版本执行一次游客操作，结果仅作用于临时工作区。
     *
     * @param action 工作区动作
     * @param configure 补充本次动作所需的参数
     */
    private void command(
            String action,
            Consumer<WorkspaceCommand> configure) {
        WorkspaceCommand workspaceCommand = new WorkspaceCommand();
        workspaceCommand.setAction(action);
        workspaceCommand.setVersion(visitorApplicationService.load(authorization).version());
        configure.accept(workspaceCommand);
        visitorApplicationService.command(authorization, workspaceCommand);
    }

}
