package com.yq.travel.backend.service.travel;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.backend.aspect.BackendLogAspect;
import com.yq.travel.backend.controller.travel.TravelOverviewController;
import com.yq.travel.backend.service.travel.impl.TravelOverviewServiceImpl;
import com.yq.travel.dao.travel.TravelOverviewDAO;
import com.yq.travel.entity.domain.travel.TravelConversationSummaryDO;
import com.yq.travel.entity.domain.travel.TravelTripSummaryDO;
import com.yq.travel.entity.domain.travel.TravelUserSummaryDO;
import com.yq.travel.entity.query.travel.TravelOverviewQuery;
import com.yq.travel.framework.arch.contract.PageResult;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.InputStream;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 用真实映射和独立内存库验证注册账号资料及统计边界，不设消息原文及地点列。 */
class TravelOverviewMapperTest {

    private SqlSession session;

    private TravelOverviewDAO dao;

    private Statement sql;

    private final TravelOverviewQuery query = new TravelOverviewQuery(1, 10, null);

    /**
     * 在独立内存库绑定生产 Mapper，覆盖新账号、旧账号及已删除账号。
     *
     * @throws Exception 映射或内存表初始化失败
     */
    @BeforeEach
    void setUp() throws Exception {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:;MODE=MySQL");
        Configuration config = new Configuration(new Environment("test", new JdbcTransactionFactory(), source));
        config.setMapUnderscoreToCamelCase(true);
        config.getTypeAliasRegistry().registerAlias(TravelUserSummaryDO.class);
        config.getTypeAliasRegistry().registerAlias(TravelConversationSummaryDO.class);
        config.getTypeAliasRegistry().registerAlias(TravelTripSummaryDO.class);
        String path = "mybatis/mapper/travel/travel-overview-mapper.xml";
        try (InputStream stream = Resources.getResourceAsStream(path)) {
            new XMLMapperBuilder(stream, config, path, config.getSqlFragments()).parse();
        }
        session = new SqlSessionFactoryBuilder().build(config).openSession(true);
        dao = session.getMapper(TravelOverviewDAO.class);
        sql = session.getConnection().createStatement();
        sql.execute("""
                CREATE TABLE travel_user(id bigint primary key, username varchar(64), nickname varchar(64),
                    avatar blob, password_hash varchar(255), status int, session_epoch bigint,
                    is_delete int, create_at datetime, update_at datetime, update_actor_type int, update_by bigint)
                """);
        sql.execute("""
                INSERT INTO travel_user(id, username, nickname, avatar, password_hash, status, session_epoch, is_delete)
                VALUES (1, 'travel-user', '江畔旅人', X'FFD8FFD9', 'private-hash', 0, 0, 0),
                       (2, 'older-user', NULL, NULL, 'older-hash', 0, 3, 0),
                       (3, 'deleted-user', NULL, NULL, 'deleted-hash', 0, 1, 1)
                """);
        sql.execute("""
                CREATE TABLE travel_trip(id bigint primary key, user_id bigint, day_count int, traveler_count int,
                    start_date date, end_date date, is_delete int, update_at datetime DEFAULT CURRENT_TIMESTAMP)
                """);
    }

    /**
     * 关闭本次测试的内存库资源。
     *
     * @throws Exception 关闭数据库资源失败
     */
    @AfterEach
    void close() throws Exception {
        if (sql != null) {
            sql.close();
        }
        if (session != null) {
            session.close();
        }
    }

    /**
     * 核对头像通过 JSON 输出为 Base64，旧账号仍可查，密码仅返回布尔状态。
     *
     * @throws Exception 测试数据写入或序列化失败
     */
    @Test
    void listsProfilesWithoutExposingCredentials() throws Exception {
        sql.execute("""
                INSERT INTO travel_user(id, username, password_hash, status, session_epoch, is_delete)
                VALUES (4, 'unset', '', 0, 0, 0)
                """);
        List<TravelUserSummaryDO> rows = dao.listUsers(query);
        assertThat(rows).extracting(TravelUserSummaryDO::getId).containsExactly(4L, 2L, 1L);
        assertThat(rows.get(0).getPasswordSet()).isFalse();
        assertThat(rows.get(1).getPasswordSet()).isTrue();
        assertThat(rows.get(1).getAvatar()).isNull();
        assertThat(rows.get(1).getNickname()).isNull();
        ObjectMapper mapper = new ObjectMapper();
        String body = mapper.writeValueAsString(rows);
        JsonNode profile = mapper.readTree(body).get(2);
        assertThat(profile.path("username").asText()).isEqualTo("travel-user");
        assertThat(profile.path("nickname").asText()).isEqualTo("江畔旅人");
        assertThat(profile.path("avatar").asText()).isEqualTo("/9j/2Q==");
        assertThat(profile.path("passwordSet").isBoolean()).isTrue();
        assertThat(profile.path("passwordSet").asBoolean()).isTrue();
        assertThat(body).doesNotContain("private-hash", "older-hash", "passwordHash", "password_hash", "\"password\"");
        assertThat(rows.get(2).toString()).doesNotContain("travel-user", "江畔旅人", "avatar=", "passwordSet");
    }

    /** 通过实际控制器及日志切面验证资料可返回给前端，但日志只保留请求耗时。 */
    @Test
    void keepsRegistrationDetailsOutOfResponseLogs() {
        TravelOverviewService service = new TravelOverviewServiceImpl(dao);
        AspectJProxyFactory factory = new AspectJProxyFactory(new TravelOverviewController(service));
        factory.addAspect(new BackendLogAspect());
        TravelOverviewController controller = factory.getProxy();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/admin/travel-users");
        request.setRemoteAddr("192.0.2.1");
        RequestAttributes previous = RequestContextHolder.getRequestAttributes();
        Logger logger = (Logger) LoggerFactory.getLogger(BackendLogAspect.class);
        ListAppender<ILoggingEvent> output = new ListAppender<>();
        output.start();
        logger.addAppender(output);
        try {
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
            PageResult<TravelUserSummaryDO> page = controller.listUsers(1, 10, 1L, null);
            assertThat(page.getData()).singleElement().satisfies(row -> {
                assertThat(row.getNickname()).isEqualTo("江畔旅人");
                assertThat(row.getAvatar()).isNotEmpty();
            });
            assertThat(output.list).extracting(ILoggingEvent::getFormattedMessage)
                    .anyMatch(line -> line.contains("backend响应耗时"))
                    .allSatisfy(line -> assertThat(line).doesNotContain("江畔旅人", "travel-user\"", "/9j/2Q==",
                            "private-hash", "passwordSet", "avatar"));
        } finally {
            // 日志捕获和 Servlet 上下文都只在本用例内生效。
            logger.detachAppender(output);
            output.stop();
            RequestContextHolder.setRequestAttributes(previous);
        }
    }

    /**
     * 旧匿名标记和保留前缀均不能进入账号列表或通过修改状态恢复访问。
     *
     * @throws Exception 测试数据写入或核对失败
     */
    @Test
    void excludesLegacyAnonymousAccountsWithoutDeletingThem() throws Exception {
        sql.execute("""
                INSERT INTO travel_user(id, username, password_hash, status, session_epoch, is_delete)
                VALUES (4, 'guest_legacy', '!guest', 1, 0, 0),
                       (5, 'GuEsT_prefix', 'legacy-hash', 0, 0, 0),
                       (6, 'legacy-marker', '!guest', 0, 0, 0),
                       (7, 'guestbook', 'valid-hash', 0, 0, 0)
                """);
        assertThat(dao.countUsers(query)).isEqualTo(3);
        assertThat(dao.listUsers(query)).extracting(TravelUserSummaryDO::getId).containsExactly(7L, 2L, 1L);
        assertThat(dao.updateUserStatus(4L, 0, 7L)).isZero();
        assertThat(dao.updateUserStatus(5L, 1, 7L)).isZero();
        assertThat(dao.updateUserStatus(6L, 1, 7L)).isZero();
        try (ResultSet result = sql.executeQuery("SELECT COUNT(*) FROM travel_user WHERE id BETWEEN 4 AND 6")) {
            assertThat(result.next()).isTrue();
            assertThat(result.getInt(1)).isEqualTo(3);
        }
    }

    @Test
    void disablingUserRevokesSessionsAndEnablingDoesNotRestoreThem() throws Exception {
        assertThat(dao.countUsers(query)).isEqualTo(2);
        assertThat(dao.updateUserStatus(2L, 1, 7L)).isEqualTo(1);
        query.setStatus(1);
        assertThat(dao.countUsers(query)).isOne();
        assertThat(dao.listUsers(query)).singleElement().satisfies(row -> assertThat(row.getId()).isEqualTo(2L));
        assertThat(dao.updateUserStatus(2L, 1, 8L)).isZero();
        assertThat(dao.updateUserStatus(3L, 1, 7L)).isZero();
        assertThat(dao.updateUserStatus(2L, 0, 7L)).isEqualTo(1);
        try (ResultSet rs = sql.executeQuery(
                "SELECT session_epoch,update_actor_type,update_by FROM travel_user WHERE id=2")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getLong("session_epoch")).isEqualTo(4);
            assertThat(rs.getInt("update_actor_type")).isEqualTo(2);
            assertThat(rs.getLong("update_by")).isEqualTo(7);
        }
    }

    @Test
    void countsSeparateActivityAndCostRowsAndRespectsUndatedSchedules() throws Exception {
        sql.execute("CREATE TABLE travel_trip_activity(trip_id bigint)");
        sql.execute("INSERT INTO travel_trip_activity VALUES (10),(10),(10)");
        sql.execute("""
                CREATE TABLE travel_trip_cost(trip_id bigint, cost_basis int, unit_price decimal(12,2),
                    quantity int, period_count int)
                """);
        sql.execute("""
                INSERT INTO travel_trip_cost VALUES
                    (10,1,60,2,NULL),(10,1,40,2,NULL),(10,2,300,1,2),(10,2,100,2,3),
                    (10,3,NULL,NULL,NULL),(10,4,NULL,NULL,NULL),(11,1,0,1,NULL),(12,3,NULL,NULL,NULL)
                """);
        sql.execute("""
                INSERT INTO travel_trip(id,user_id,day_count,traveler_count,start_date,end_date,is_delete) VALUES
                    (10,1,3,2,NULL,NULL,0),
                    (11,1,NULL,1,'2025-12-31','2026-01-02',0),
                    (12,2,3,2,'2099-01-01','2099-01-03',0),
                    (13,2,1,1,'%1$s','%1$s',0),
                    (14,3,2,1,NULL,NULL,0),
                    (15,1,1,1,NULL,NULL,1)
                """.formatted(query.getToday()));
        assertThat(dao.countTrips(query)).isEqualTo(4);
        query.setTripStatus("UNDATED");
        query.setPendingOnly(true);
        assertThat(dao.countTrips(query)).isEqualTo(1);
        TravelTripSummaryDO trip = dao.listTrips(query).get(0);
        assertThat(trip.getTripStatus()).isEqualTo("UNDATED");
        assertThat(trip.getDayCount()).isEqualTo(3);
        assertThat(trip.getTravelerCount()).isEqualTo(2);
        assertThat(trip.getActivityCount()).isEqualTo(3);
        assertThat(trip.getTotalEstimate()).isEqualByComparingTo("1400.00");
        assertThat(trip.getKnownCount()).isEqualTo(2);
        assertThat(trip.getEstimatedCount()).isEqualTo(2);
        assertThat(trip.getPendingCount()).isEqualTo(1);
        assertThat(trip.getExcludedCount()).isEqualTo(1);
        query.setTripStatus("UPCOMING");
        assertThat(dao.listTrips(query)).singleElement().satisfies(row -> assertThat(row.getTotalEstimate()).isNull());
        query.setTripStatus("ACTIVE");
        assertThat(dao.countTrips(query)).isZero();
        query.setPendingOnly(false);
        assertThat(dao.listTrips(query)).singleElement().satisfies(row -> assertThat(row.getId()).isEqualTo(13L));
        query.setTripStatus("FINISHED");
        assertThat(dao.listTrips(query)).singleElement().satisfies(row -> {
            assertThat(row.getDayCount()).isEqualTo(3);
            assertThat(row.getTotalEstimate()).isZero();
        });
    }

    @Test
    void failureAndFaqFiltersAreIndependentAndForeignTripsAreNeverLinked() throws Exception {
        sql.execute("INSERT INTO travel_trip(id,user_id,is_delete) VALUES (10,1,0)");
        sql.execute("""
                CREATE TABLE travel_conversation(id bigint, user_id bigint, current_trip_id bigint,
                    is_delete int, update_at datetime DEFAULT CURRENT_TIMESTAMP)
                """);
        sql.execute("""
                INSERT INTO travel_conversation(id,user_id,current_trip_id,is_delete)
                    VALUES (1,1,10,0),(2,2,10,0),(3,3,10,0),(4,1,10,1)
                """);
        sql.execute("CREATE TABLE travel_message(conversation_id bigint, speaker int, message_state int, faq_result int)");
        sql.execute("""
                INSERT INTO travel_message VALUES
                    (1,1,1,1),(1,2,1,NULL),(1,1,1,0),(1,2,3,NULL),(1,1,1,NULL),(1,2,2,NULL),
                    (2,1,1,NULL),(2,2,3,NULL)
                """);
        query.setFailureOnly(true);
        assertThat(dao.countConversations(query)).isEqualTo(2);
        assertThat(dao.listConversations(query)).filteredOn(row -> row.getId() == 2L)
                .singleElement().satisfies(row -> assertThat(row.getHasTrip()).isFalse());
        query.setFaqMissOnly(true);
        assertThat(dao.countConversations(query)).isEqualTo(1);
        assertThat(dao.listConversations(query)).singleElement().satisfies(row -> {
            assertThat(row.getHasTrip()).isTrue();
            assertThat(row.getQuestionCount()).isEqualTo(3);
            assertThat(row.getReplyCount()).isEqualTo(3);
            assertThat(row.getStoppedCount()).isOne();
            assertThat(row.getFailureCount()).isOne();
            assertThat(row.getFaqHitCount()).isOne();
            assertThat(row.getFaqMissCount()).isOne();
        });
    }

}
