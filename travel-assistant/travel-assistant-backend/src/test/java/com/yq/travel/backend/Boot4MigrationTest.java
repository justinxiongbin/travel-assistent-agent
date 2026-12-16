package com.yq.travel.backend;

import com.yq.travel.backend.common.runner.RolePermsCacheRunner;
import com.yq.travel.dao.system.DistrictDAO;
import com.yq.travel.entity.vo.system.DistrictVO;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.BeanWrapperImpl;
import com.yq.travel.service.system.MenuService;
import com.yq.travel.service.system.RoleMenuService;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.redisson.spring.data.connection.RedissonConnectionFactory;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.http.MockHttpOutputMessage;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.ClassUtils;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:backend;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.data.redis.host=127.0.0.1",
        "spring.data.redis.port=1",
        "spring.data.redis.database=0",
        "spring.data.redis.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.initialSize=1",
        "spring.datasource.minIdle=1",
        "spring.datasource.filters=stat",
        "spring.sql.init.mode=never",
        "TRAVEL_ASSISTANT_MINIO_ENDPOINT=http://127.0.0.1:19000",
        "TRAVEL_ASSISTANT_MINIO_ACCESS_KEY=local-test",
        "TRAVEL_ASSISTANT_MINIO_SECRET_KEY=local-test-only",
        "TRAVEL_ASSISTANT_WX_MINIAPP_APP_ID=test-app",
        "TRAVEL_ASSISTANT_AI_MODEL=openai",
        "TRAVEL_ASSISTANT_AI_API_KEY=offline-test-key",
        "TRAVEL_ASSISTANT_AI_BASE_URL=http://127.0.0.1:1/v1"
})
class Boot4MigrationTest {
    private static final Pattern RETIRED_TYPE = Pattern.compile(
            "\\.(?:dao|controller)\\.(?:(?:customer|goods|order|finance|supplier)\\.|operation\\.Banner)");

    // 仅隔离 Redis 和启动预热；实际 MVC、MyBatis 和数据源照常装配。
    @MockitoBean RedissonConnectionFactory redisConnectionFactory;
    @MockitoBean RedissonClient redisson;
    @MockitoBean RolePermsCacheRunner permissionWarmup;
    @MockitoBean RoleMenuService roleMenuService;
    @Autowired ChatClient chatClient;
    @Autowired DistrictDAO districts;
    @Autowired JdbcTemplate jdbc;
    @Autowired RequestMappingHandlerAdapter mvc;
    @Autowired RequestMappingHandlerMapping requestMappingHandlerMapping;
    @Autowired SqlSessionFactory sqlSessionFactory;
    @Autowired ApplicationContext context;
    @Autowired MenuService menus;
    @Autowired TransactionTemplate transactions;

    @Test
    void onlyRetainedBusinessFeaturesAreRegistered() {
        var mappers = sqlSessionFactory.getConfiguration().getMapperRegistry().getMappers().stream()
                .map(Class::getName).toList();
        var controllers = requestMappingHandlerMapping.getHandlerMethods().values().stream()
                .map(handler -> ClassUtils.getUserClass(handler.getBeanType()).getName()).distinct().toList();

        assertSoftly(softly -> {
            softly.assertThat(mappers).as("退役业务 Mapper").filteredOn(type -> RETIRED_TYPE.matcher(type).find()).isEmpty();
            softly.assertThat(controllers).as("退役业务接口").filteredOn(type -> RETIRED_TYPE.matcher(type).find()).isEmpty();
            softly.assertThat(context.containsBean("orderPaymentSyncJob")).as("订单支付同步任务").isFalse();
            softly.assertThat(context.containsBean("orderAutoCompleteJob")).as("订单自动完成任务").isFalse();
            softly.assertThat(context.containsBean("wxPayService")).as("微信支付配置").isFalse();
            softly.assertThat(context.containsBean("wxMaService")).as("微信小程序通用服务").isTrue();
            softly.assertThat(mappers).contains(DistrictDAO.class.getName());
            softly.assertThat(controllers).contains(
                    "com.yq.travel.backend.controller.auth.AuthController",
                    "com.yq.travel.backend.controller.operation.AboutInfoController",
                    "com.yq.travel.backend.controller.operation.HealthTipController",
                    "com.yq.travel.backend.controller.operation.MomentController");
        });
    }

    @Test
    void optInAiClientIsConstructedWithoutContactingAProvider() {
        assertThat(chatClient).isNotNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void mapperAndMvcUseInheritedAuditProperties() throws Exception {
        var created = LocalDateTime.of(2026, 1, 2, 3, 4, 5);
        var updated = created.plusDays(1);
        jdbc.execute("create table sys_district(id bigint primary key, name varchar(64), create_at datetime, update_at datetime)");
        jdbc.update("insert into sys_district values (?, ?, ?, ?)", 7L, "示例区", created, updated);
        var district = districts.queryById(7L);
        assertThat(district.getName()).isEqualTo("示例区");
        var mapped = new BeanWrapperImpl(district);
        assertThat(mapped.isReadableProperty("createAt")).isTrue();
        assertThat(mapped.getPropertyValue("createAt")).isEqualTo(created);
        assertThat(mapped.getPropertyValue("updateAt")).isEqualTo(updated);

        var vo = new DistrictVO();
        BeanUtils.copyProperties(district, vo);
        var converter = (HttpMessageConverter<Object>) mvc.getMessageConverters().stream()
                .filter(c -> c.canWrite(vo.getClass(), MediaType.APPLICATION_JSON))
                .findFirst().orElseThrow();
        var output = new MockHttpOutputMessage();
        converter.write(vo, MediaType.APPLICATION_JSON, output);
        assertThat(output.getBodyAsString())
                .contains("\"createAt\":\"2026-01-02 03:04:05\"", "\"updateAt\":\"2026-01-03 03:04:05\"")
                .doesNotContain("\"createTime\"", "\"updateTime\"");
    }

    @Test
    @SuppressWarnings("unchecked")
    void firstMvcJsonConverterKeepsLongIdsAndDateFormat() throws Exception {
        var body = Map.of("id", 9007199254740993L, "at", LocalDateTime.of(2026, 1, 2, 3, 4, 5));
        var converter = (HttpMessageConverter<Object>) mvc.getMessageConverters().stream()
                .filter(c -> c.canWrite(body.getClass(), MediaType.APPLICATION_JSON))
                .findFirst().orElseThrow();
        var output = new MockHttpOutputMessage();
        converter.write(body, MediaType.APPLICATION_JSON, output);
        assertThat(output.getBodyAsString()).contains("\"id\":\"9007199254740993\"", "\"at\":\"2026-01-02 03:04:05\"");
    }

    @Nested
    class MenuDeletion {
        @BeforeEach
        void createMenuFixture() {
            jdbc.execute("create table sys_menu(id bigint primary key, tree_path varchar(128))");
            jdbc.execute("create table sys_role(id bigint primary key, code varchar(32) not null)");
            jdbc.execute("create table sys_role_menu(role_id bigint not null, menu_id bigint not null)");
            jdbc.execute("create unique index uk_roleid_menuid on sys_role_menu(role_id, menu_id)");
            jdbc.update("insert into sys_menu values (10,'0'), (11,'0,10'), (12,'0,10,11'), (110,'0'), (111,'0,110')");
            jdbc.update("insert into sys_role values (1,'MENU_ADMIN'), (2,'MENU_EDITOR'), (3,'OTHER')");
            jdbc.update("insert into sys_role_menu values (1,10), (1,11), (1,110), (2,12), (3,111)");
        }

        @AfterEach
        void dropMenuFixture() {
            jdbc.execute("drop table if exists menu_delete_guard");
            jdbc.execute("drop table if exists sys_role_menu");
            jdbc.execute("drop table if exists sys_role");
            jdbc.execute("drop table if exists sys_menu");
        }

        @Test
        void deletesSubtreeGrantsAndRefreshesOnlyAffectedRolesAfterCommit() {
            transactions.executeWithoutResult(status -> {
                assertThat(menus.deleteById(10L).getIsSuccess()).isTrue();
                assertThat(jdbc.queryForList("select id from sys_menu", Long.class))
                        .containsExactlyInAnyOrder(110L, 111L);
                assertThat(grants()).containsExactlyInAnyOrder("1:110", "3:111");
                verifyNoInteractions(roleMenuService);
            });

            verify(roleMenuService).refreshRolePermsCache("MENU_ADMIN");
            verify(roleMenuService).refreshRolePermsCache("MENU_EDITOR");
            verifyNoMoreInteractions(roleMenuService);
        }

        @Test
        void rollsBackGrantsAndDoesNotRefreshRolesWhenMenuDeleteFails() {
            jdbc.execute("create table menu_delete_guard(menu_id bigint not null references sys_menu(id))");
            jdbc.update("insert into menu_delete_guard values (12)");

            assertThatThrownBy(() -> menus.deleteById(10L)).isInstanceOf(DataIntegrityViolationException.class);
            assertThat(jdbc.queryForList("select id from sys_menu", Long.class))
                    .containsExactlyInAnyOrder(10L, 11L, 12L, 110L, 111L);
            assertThat(grants()).containsExactlyInAnyOrder("1:10", "1:11", "1:110", "2:12", "3:111");
            verifyNoInteractions(roleMenuService);
        }

        @Test
        void missingMenuDoesNotDeleteGrantsEvenWhenOldTreePathsStillMatch() {
            jdbc.update("insert into sys_menu values (998,'0,999')");
            jdbc.update("insert into sys_role_menu values (3,998), (3,999)");

            assertThat(menus.deleteById(999L).getIsSuccess()).isFalse();
            assertThat(menus.deleteById(0L).getIsSuccess()).isFalse();
            assertThat(jdbc.queryForList("select id from sys_menu", Long.class))
                    .containsExactlyInAnyOrder(10L, 11L, 12L, 110L, 111L, 998L);
            assertThat(grants()).containsExactlyInAnyOrder("1:10", "1:11", "1:110", "2:12", "3:111", "3:998", "3:999");
            verifyNoInteractions(roleMenuService);
        }

        private List<String> grants() {
            return jdbc.query("select role_id, menu_id from sys_role_menu",
                    (rs, row) -> rs.getLong("role_id") + ":" + rs.getLong("menu_id"));
        }
    }
}
