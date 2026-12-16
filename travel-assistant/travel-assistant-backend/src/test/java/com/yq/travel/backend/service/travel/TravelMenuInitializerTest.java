package com.yq.travel.backend.service.travel;

import com.yq.travel.assembler.dovsdto.system.MenuDTODOConverterAssembler;
import com.yq.travel.assembler.dovsvo.system.MenuVODOConverterAssembler;
import com.yq.travel.backend.controller.travel.TravelMenuController;
import com.yq.travel.backend.security.model.SysUserDetails;
import com.yq.travel.backend.security.service.PermissionService;
import com.yq.travel.dao.system.MenuDAO;
import com.yq.travel.dao.system.RoleMenuDAO;
import com.yq.travel.dao.travel.TravelMenuGuardDAO;
import com.yq.travel.entity.domain.system.MenuDO;
import com.yq.travel.entity.domain.system.RoleMenuDO;
import com.yq.travel.entity.domain.system.RolePermsDO;
import com.yq.travel.entity.query.system.MenuQuery;
import com.yq.travel.entity.query.system.RoleMenuQuery;
import com.yq.travel.framework.exception.BusinessException;
import com.yq.travel.service.system.RoleMenuService;
import com.yq.travel.service.system.impl.MenuServiceImpl;
import org.apache.ibatis.session.Configuration;
import org.h2.api.Trigger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 只装配内存库、真实菜单 Mapper、菜单服务和初始化事务，不启动应用或连接缓存。 */
class TravelMenuInitializerTest {
    private final SingleConnectionDataSource dataSource =
            new SingleConnectionDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL", true);
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);
    private TravelMenuController controller;
    private final PermissionService permissions = mock(PermissionService.class);
    private final RoleMenuService cache = mock(RoleMenuService.class);
    private MenuDAO menuDAO;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.execute("""
                CREATE TABLE sys_menu (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY, parent_id BIGINT NOT NULL, tree_path VARCHAR(255),
                    name VARCHAR(64) NOT NULL, type CHAR(1) NOT NULL, route_name VARCHAR(255),
                    route_path VARCHAR(128), component VARCHAR(128), perm VARCHAR(128),
                    always_show TINYINT, keep_alive TINYINT, visible TINYINT, sort INT,
                    icon VARCHAR(64), redirect VARCHAR(128), create_at DATETIME, update_at DATETIME,
                    params VARCHAR(255), scope TINYINT NOT NULL DEFAULT 2
                )
                """);
        jdbc.execute("""
                INSERT INTO sys_menu (id, parent_id, tree_path, name, type, route_path, component)
                VALUES (1, 0, '0', '原目录', 'C', '/system', 'Layout')
                """);
        jdbc.execute("ALTER TABLE sys_menu ALTER COLUMN id RESTART WITH 100");
        jdbc.execute("CREATE TABLE sys_role_menu (role_id BIGINT, menu_id BIGINT, PRIMARY KEY (role_id, menu_id))");
        jdbc.update("INSERT INTO sys_role_menu VALUES (7, 1)");
        jdbc.execute("CREATE TABLE sys_role (id BIGINT PRIMARY KEY, code VARCHAR(50))");
        jdbc.update("INSERT INTO sys_role VALUES (8, 'KB'), (9, 'DOC'), (10, 'BOTH')");

        var configuration = new Configuration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.getTypeAliasRegistry().registerAlias(MenuDO.class);
        configuration.getTypeAliasRegistry().registerAlias(MenuQuery.class);
        configuration.getTypeAliasRegistry().registerAlias(RoleMenuDO.class);
        configuration.getTypeAliasRegistry().registerAlias(RoleMenuQuery.class);
        configuration.getTypeAliasRegistry().registerAlias(RolePermsDO.class);
        configuration.addMapper(TravelMenuGuardDAO.class);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setConfiguration(configuration);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/system/menu-mapper.xml"),
                new ClassPathResource("mybatis/mapper/system/role-menu-mapper.xml"));
        var session = new SqlSessionTemplate(factory.getObject());
        menuDAO = session.getMapper(MenuDAO.class);
        // saveMenu 的异步缓存回调只会调用这个无副作用的 mock。
        var roleMenuDAO = session.getMapper(RoleMenuDAO.class);
        var menus = new MenuServiceImpl(menuDAO, roleMenuDAO, cache,
                new MenuDTODOConverterAssembler(), new MenuVODOConverterAssembler());

        // 读取被测方法自己的 @Transactional，不给测试方法包事务，否则无法验证整批回滚。
        var tx = new TransactionInterceptor();
        tx.setTransactionManager(new DataSourceTransactionManager(dataSource));
        tx.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        tx.afterPropertiesSet();
        var proxy = new ProxyFactory(new TravelMenuInitializer(menus, session.getMapper(TravelMenuGuardDAO.class),
                menuDAO, roleMenuDAO));
        proxy.addAdvice(tx);
        controller = new TravelMenuController((TravelMenuInitializer) proxy.getProxy(), permissions);

        var admin = new SysUserDetails();
        admin.setUserId(17L);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(admin, null, List.of()));
    }

    @AfterEach
    void close() {
        SecurityContextHolder.clearContext();
        dataSource.destroy();
    }

    /** 在执行层禁止写入，回滚或先删后补也不能掩盖对历史角色关系的修改。 */
    public static class RejectRoleWrite implements Trigger {
        @Override
        public void fire(Connection connection, Object[] oldRow, Object[] newRow) throws SQLException {
            throw new SQLException("sys_role_menu must stay read-only");
        }
    }

    private void protectRoleLinks() {
        jdbc.execute("CREATE TRIGGER reject_role_write BEFORE INSERT, UPDATE, DELETE ON sys_role_menu CALL \""
                + RejectRoleWrite.class.getName() + "\"");
    }

    private List<Map<String, Object>> menuSnapshot() {
        return jdbc.queryForList("SELECT * FROM sys_menu ORDER BY id");
    }

    private int initialize() {
        return controller.initialize().getData();
    }

    @Test
    void createsCompleteTreeOnceAndLeavesExistingRoleLinksUntouched() {
        protectRoleLinks();
        assertThat(initialize()).isEqualTo(35);
        var first = menuSnapshot();
        assertThat(first).hasSize(36);
        assertThat(initialize()).isZero();
        assertThat(menuSnapshot()).isEqualTo(first);
        assertThat(jdbc.queryForList("SELECT menu_id FROM sys_role_menu", Long.class)).containsExactly(1L);

        var rows = menuDAO.queryList(new MenuQuery());
        var root = rows.stream().filter(row -> "/travel".equals(row.getRoutePath())).findFirst().orElseThrow();
        assertThat(root.getType()).isEqualTo("C");
        assertThat(root.getParentId()).isZero();
        assertThat(root.getName()).isEqualTo("旅游管理");
        assertThat(root.getTreePath()).isEqualTo("0");
        assertThat(root.getComponent()).isEqualTo("Layout");
        assertThat(root.getVisible()).isZero();
        assertThat(root.getKeepAlive()).isZero();

        var permissions = Map.of(
                "faq", "list create update status delete reindex",
                "knowledge-base", "list create update status delete",
                "user", "list status", "conversation", "list", "trip", "list",
                "sensitive-word", "list create update status delete", "search-test", "list initialize");
        var pages = rows.stream().filter(row -> "M".equals(row.getType()))
                .sorted(Comparator.comparing(MenuDO::getSort)).toList();
        assertThat(pages).extracting(MenuDO::getRoutePath).containsExactlyInAnyOrderElementsOf(permissions.keySet());
        assertThat(pages).hasSize(7).extracting(MenuDO::getRouteName).containsExactly(
                "TravelFaq", "TravelKnowledgeBase", "TravelUser",
                "TravelConversation", "TravelTrip", "TravelSensitiveWord", "TravelSearchTest");
        var sensitiveWord = pages.stream().filter(row -> "sensitive-word".equals(row.getRoutePath())).findFirst().orElseThrow();
        assertThat(sensitiveWord.getRouteName()).isEqualTo("TravelSensitiveWord");
        assertThat(sensitiveWord.getName()).isEqualTo("敏感词管理");
        assertThat(sensitiveWord.getIcon()).isEqualTo("el-icon-Filter");
        assertThat(sensitiveWord.getSort()).isEqualTo(6);
        var buttons = rows.stream().filter(row -> "B".equals(row.getType())).toList();
        assertThat(buttons).hasSize(27);
        assertThat(buttons).extracting(MenuDO::getKeepAlive).containsOnly(0);
        for (MenuDO page : pages) {
            String path = page.getRoutePath();
            assertThat(page.getParentId()).isEqualTo(root.getId());
            assertThat(page.getTreePath()).isEqualTo("0," + root.getId());
            assertThat(page.getComponent()).isEqualTo("travel/" + path + "/index");
            assertThat(page.getVisible()).isZero();
            assertThat(page.getKeepAlive()).isEqualTo(1);
            var actions = buttons.stream().filter(row -> page.getId().equals(row.getParentId())).toList();
            var expected = new ArrayList<>(Arrays.stream(permissions.get(path).split(" "))
                    .map(a -> "travel:" + path + ":" + a).toList());
            if (path.equals("knowledge-base")) {
                expected.addAll(List.of("travel:document:list", "travel:document:create", "travel:document:status",
                        "travel:document:delete", "travel:document:reindex"));
                assertThat(actions).extracting(MenuDO::getName).doesNotHaveDuplicates()
                        .contains("查看文档", "上传文档", "启用/停用文档", "删除文档", "重建文档索引");
            }
            assertThat(actions).extracting(MenuDO::getPerm).containsExactlyInAnyOrderElementsOf(expected);
            assertThat(actions).allSatisfy(button ->
                    assertThat(button.getTreePath()).isEqualTo(page.getTreePath() + "," + page.getId()));
        }
    }

    @Test
    void addsOnlySearchPageAndTwoButtonsToExistingTree() {
        // 用内存库还原缺少检索测试页面的 32 个旅游节点，保留管理员调整过的可见性、缓存和授权。
        assertThat(initialize()).isEqualTo(35);
        assertThat(jdbc.update("""
                DELETE FROM sys_menu WHERE route_name = 'TravelSearchTest' OR perm LIKE 'travel:search-test:%'
                """)).isEqualTo(3);
        jdbc.update("UPDATE sys_menu SET visible = 1, keep_alive = 0 WHERE route_name = 'TravelTrip'");
        assertThat(jdbc.update("""
                INSERT INTO sys_role_menu (role_id, menu_id)
                SELECT 9, id FROM sys_menu
                WHERE route_path = '/travel' OR route_name = 'TravelTrip' OR perm = 'travel:trip:list'
                """)).isEqualTo(3);
        protectRoleLinks();
        var before = menuSnapshot();
        assertThat(before).hasSize(33);
        String roles = "SELECT role_id, menu_id FROM sys_role_menu ORDER BY role_id, menu_id";
        var grants = jdbc.queryForList(roles);

        assertThat(initialize()).isEqualTo(3);
        var upgraded = menuSnapshot();
        assertThat(upgraded).hasSize(36).containsAll(before);
        assertThat(jdbc.queryForList("""
                SELECT b.perm FROM sys_menu b JOIN sys_menu p ON p.id = b.parent_id
                WHERE p.route_name = 'TravelSearchTest' AND p.type = 'M' AND b.type = 'B' ORDER BY b.sort
                """, String.class)).containsExactly("travel:search-test:list", "travel:search-test:initialize");
        assertThat(initialize()).isZero();
        assertThat(menuSnapshot()).isEqualTo(upgraded);
        assertThat(jdbc.queryForList(roles)).isEqualTo(grants);
    }

    @Test
    void latePermissionCollisionRollsBackAllCreatedMenus() {
        jdbc.update("""
                INSERT INTO sys_menu (id, parent_id, tree_path, name, type, perm)
                VALUES (2, 1, '0,1', '原按钮', 'B', 'travel:sensitive-word:delete')
                """);
        protectRoleLinks();
        var before = menuSnapshot();
        assertThatThrownBy(this::initialize).isInstanceOf(BusinessException.class).hasMessageContaining("冲突");
        assertThat(menuSnapshot()).isEqualTo(before);
    }

    private void legacyPages() {
        assertThat(initialize()).isEqualTo(35);
        jdbc.update("""
                INSERT INTO sys_menu (id, parent_id, tree_path, name, type, route_name, route_path, component)
                SELECT 500, parent_id, tree_path, '攻略文档', 'M', 'TravelDocument', 'document', 'travel/document/index'
                FROM sys_menu WHERE route_name = 'TravelKnowledgeBase'
                """);
        assertThat(jdbc.update("""
                UPDATE sys_menu SET parent_id = 500, tree_path = '0,100,500', sort = sort - 5,
                    name = CASE perm
                        WHEN 'travel:document:list' THEN '查看'
                        WHEN 'travel:document:create' THEN '上传'
                        WHEN 'travel:document:status' THEN '启用/停用'
                        WHEN 'travel:document:delete' THEN '删除'
                        ELSE '重建索引' END
                WHERE perm LIKE 'travel:document:%'
                """)).isEqualTo(5);
        jdbc.update("""
                INSERT INTO sys_role_menu SELECT 8, id FROM sys_menu
                WHERE route_name = 'TravelKnowledgeBase' OR perm = 'travel:knowledge-base:list'
                """);
        jdbc.update("""
                INSERT INTO sys_role_menu SELECT 9, id FROM sys_menu
                WHERE route_name = 'TravelDocument' OR perm = 'travel:document:list'
                """);
        jdbc.update("""
                INSERT INTO sys_role_menu SELECT 10, id FROM sys_menu
                WHERE route_name IN ('TravelDocument', 'TravelKnowledgeBase') OR perm LIKE 'travel:document:%'
                """);
        when(permissions.hasPerm("sys:menu:update")).thenReturn(true);
        when(permissions.hasPerm("sys:menu:delete")).thenReturn(true);
        when(permissions.hasPerm("sys:role:assign")).thenReturn(true);
    }

    @Test
    void mergesOnlyPageGrantsAndPreservesButtonIdsAndPermissions() {
        legacyPages();
        String buttons = """
                SELECT m.id, m.perm, r.role_id FROM sys_menu m LEFT JOIN sys_role_menu r ON r.menu_id = m.id
                WHERE m.type = 'B' ORDER BY m.id, r.role_id
                """;
        var before = jdbc.queryForList(buttons);
        assertThat(initialize()).isZero();
        assertThat(jdbc.queryForList(buttons)).isEqualTo(before);
        assertThat(jdbc.queryForList("SELECT id FROM sys_menu WHERE id = 500 OR parent_id = 500")).isEmpty();
        assertThat(jdbc.queryForList("SELECT role_id FROM sys_role_menu WHERE menu_id = 500")).isEmpty();
        assertThat(jdbc.queryForList("""
                SELECT r.role_id FROM sys_role_menu r JOIN sys_menu m ON m.id = r.menu_id
                WHERE m.route_name = 'TravelKnowledgeBase' ORDER BY r.role_id
                """, Long.class)).containsExactly(8L, 9L, 10L);
        assertThat(jdbc.queryForList("""
                SELECT b.name FROM sys_menu b JOIN sys_menu p ON b.parent_id = p.id
                WHERE p.route_name = 'TravelKnowledgeBase' AND b.perm LIKE 'travel:document:%'
                  AND b.tree_path = CONCAT(p.tree_path, ',', p.id) ORDER BY b.sort
                """, String.class)).containsExactly("查看文档", "上传文档", "启用/停用文档", "删除文档", "重建文档索引");
        verify(cache).refreshRolePermsCache("DOC");
        verify(cache).refreshRolePermsCache("BOTH");
        var after = menuSnapshot();
        protectRoleLinks();
        assertThat(initialize()).isZero();
        assertThat(menuSnapshot()).isEqualTo(after);
    }

    @Test
    void createPermissionAloneCannotModifyMenusOrMoveRoleLinks() {
        legacyPages();
        protectRoleLinks();
        var before = menuSnapshot();
        for (String perm : List.of("sys:menu:update", "sys:menu:delete", "sys:role:assign")) {
            when(permissions.hasPerm(perm)).thenReturn(false);
            assertThatThrownBy(this::initialize).isInstanceOf(BusinessException.class).hasMessageContaining("角色授权");
            assertThat(menuSnapshot()).isEqualTo(before);
            when(permissions.hasPerm(perm)).thenReturn(true);
        }
    }

    @Test
    void rejectsCustomChildrenAndStaleSubtreePathsRatherThanCascading() {
        legacyPages();
        protectRoleLinks();
        jdbc.update("""
                INSERT INTO sys_menu (id, parent_id, tree_path, name, type, perm)
                VALUES (501, 500, '0,100,500', '额外操作', 'B', 'custom:button')
                """);
        var before = menuSnapshot();
        assertThatThrownBy(this::initialize).isInstanceOf(BusinessException.class).hasMessageContaining("自定义子项");
        assertThat(menuSnapshot()).isEqualTo(before);
        jdbc.update("UPDATE sys_menu SET parent_id = 1 WHERE id = 501");
        var stale = menuSnapshot();
        assertThatThrownBy(this::initialize).isInstanceOf(BusinessException.class).hasMessageContaining("路径冲突");
        assertThat(menuSnapshot()).isEqualTo(stale);
    }

    @Test
    void lateConflictRollsBackBothPageMoveAndRoleLinks() {
        legacyPages();
        jdbc.update("UPDATE sys_menu SET component = 'custom/page' WHERE route_name = 'TravelTrip'");
        String grants = "SELECT * FROM sys_role_menu ORDER BY role_id, menu_id";
        var before = menuSnapshot();
        var roles = jdbc.queryForList(grants);
        assertThatThrownBy(this::initialize).isInstanceOf(BusinessException.class).hasMessageContaining("冲突");
        assertThat(menuSnapshot()).isEqualTo(before);
        assertThat(jdbc.queryForList(grants)).isEqualTo(roles);
    }

    @Test
    void orphanedGrantCannotBeReactivatedByANewButton() {
        // 根目录 100、常见问答 101、查看 102、新增 103。旧关联恰好指向将要分配的按钮。
        jdbc.update("INSERT INTO sys_role_menu VALUES (9, 103)");
        protectRoleLinks();
        var before = menuSnapshot();
        assertThatThrownBy(this::initialize).isInstanceOf(BusinessException.class).hasMessageContaining("历史角色授权");
        assertThat(menuSnapshot()).isEqualTo(before);
        assertThat(jdbc.queryForList("SELECT menu_id FROM sys_role_menu ORDER BY menu_id", Long.class))
                .containsExactly(1L, 103L);
    }
}
