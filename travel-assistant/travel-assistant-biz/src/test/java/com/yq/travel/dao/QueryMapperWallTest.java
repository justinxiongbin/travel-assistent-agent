package com.yq.travel.dao;

import com.alibaba.druid.wall.Violation;
import com.alibaba.druid.wall.spi.MySqlWallProvider;
import com.yq.travel.dao.system.DeptDAO;
import com.yq.travel.dao.system.LogDAO;
import com.yq.travel.dao.system.MenuDAO;
import com.yq.travel.dao.system.RoleDAO;
import com.yq.travel.dao.system.RoleMenuDAO;
import com.yq.travel.dao.system.UserDAO;
import com.yq.travel.dao.system.UserRoleDAO;
import com.yq.travel.entity.domain.system.LogDO;
import com.yq.travel.entity.domain.system.RoleMenuDO;
import com.yq.travel.entity.domain.system.UserRoleDO;
import com.yq.travel.entity.query.system.DeptQuery;
import com.yq.travel.entity.query.system.LogQuery;
import com.yq.travel.entity.query.system.RoleQuery;
import com.yq.travel.entity.query.system.UserQuery;
import com.yq.travel.framework.arch.contract.BaseQuery;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class QueryMapperWallTest {

    private static final Set<String> READ_METHODS = Set.of("queryList", "queryCount", "queryForPage");
    private static final Pattern TAUTOLOGY = Pattern.compile("\\b1\\s*=\\s*1\\b");
    private static Configuration configuration;
    private final MySqlWallProvider wall = new MySqlWallProvider();

    @BeforeAll
    static void loadMappers() throws IOException {
        configuration = new Configuration();
        configuration.getTypeAliasRegistry().registerAliases("com.yq.travel.entity.domain");
        configuration.getTypeAliasRegistry().registerAliases("com.yq.travel.entity.query");
        var resources = new PathMatchingResourcePatternResolver()
                .getResources("classpath*:mybatis/mapper/**/*-mapper.xml");
        assertThat(resources).isNotEmpty();
        for (var resource : resources) {
            try (var input = resource.getInputStream()) {
                new XMLMapperBuilder(input, configuration, resource.getURL().toExternalForm(),
                        configuration.getSqlFragments()).parse();
            }
        }
    }

    @Test
    void standardQueriesWithoutOptionalFiltersDoNotUseTautologiesAndPassWall() throws ReflectiveOperationException {
        var failures = new ArrayList<String>();
        int checked = 0;
        for (String id : new TreeSet<>(configuration.getMappedStatementNames())) {
            int separator = id.lastIndexOf('.');
            if (separator < 0 || !READ_METHODS.contains(id.substring(separator + 1))) {
                continue;
            }
            var statement = configuration.getMappedStatement(id);
            var queryType = queryType(statement);
            if (statement.getSqlCommandType() != SqlCommandType.SELECT || queryType == null) {
                continue;
            }
            var query = queryType.getDeclaredConstructor().newInstance();
            query.setCurPage(1);
            query.setPageSize(20);
            if (query instanceof RoleQuery roleQuery) {
                roleQuery.setRoot(true);
            }
            var boundSql = statement.getBoundSql(query);
            var sql = normalize(boundSql);
            var violations = wall.check(boundSql.getSql()).getViolations().stream().map(Violation::getMessage).toList();
            if (TAUTOLOGY.matcher(sql).find() || !violations.isEmpty()) {
                failures.add(id + " -> " + sql + " : " + violations);
            }
            checked++;
        }
        assertThat(checked).isPositive();
        assertThat(failures).as("Mapper SQL with no optional filters").isEmpty();
    }

    @Test
    void softDeleteDateAndRolePredicatesAreRetained() {
        var userQuery = new UserQuery();
        userQuery.setIsDelete(0);
        userQuery.setStartDate(LocalDate.of(2026, 12, 1));
        userQuery.setEndDate(LocalDate.of(2026, 12, 4));
        var userSql = boundQuery(UserDAO.class, userQuery);
        assertThat(normalize(userSql)).contains("WHERE is_delete = ?", "AND create_at >= ?",
                "AND create_at < DATE_ADD(?, INTERVAL 1 DAY)");
        assertThat(userSql.getParameterMappings()).extracting(ParameterMapping::getProperty)
                .containsExactly("isDelete", "startDate", "endDate");
        assertThat(normalize(boundQuery(LogDAO.class, new LogQuery())))
                .contains("WHERE create_at >= CURDATE()", "AND create_at < DATE_ADD(CURDATE(), INTERVAL 1 DAY)");
        assertThat(normalize(boundQuery(RoleDAO.class, new RoleQuery())))
                .contains("WHERE code != 'ROOT'");
    }

    @Test
    void logAndRelationUpdatesDoNotUseNonexistentAuditColumns() {
        var log = new LogDO();
        log.setId(1L);
        log.setContent("记录");
        var roleMenu = new RoleMenuDO();
        roleMenu.setRoleId(2L);
        roleMenu.setMenuId(3L);
        var userRole = new UserRoleDO();
        userRole.setUserId(4L);
        userRole.setRoleId(2L);

        Map.of(LogDAO.class, log, RoleMenuDAO.class, roleMenu, UserRoleDAO.class, userRole)
                .forEach((dao, entity) -> {
                    var sql = configuration.getMappedStatement(dao.getName() + ".updateById")
                            .getBoundSql(entity);
                    assertThat(normalize(sql)).as(dao.getSimpleName()).containsIgnoringCase(" set ")
                            .doesNotContain("create_time", "update_time", "create_at", "update_at");
                    assertThat(wall.check(sql.getSql()).getViolations()).as(dao.getSimpleName()).isEmpty();
                });
    }

    @Test
    void firstOptionalPredicateKeepsItsBoundParameter() {
        var query = new DeptQuery();
        query.setParentId(42L);
        var boundSql = boundQuery(DeptDAO.class, query);

        assertThat(normalize(boundSql)).isEqualTo("select * from sys_dept WHERE parent_id = ?");
        assertThat(boundSql.getParameterMappings()).extracting(ParameterMapping::getProperty).containsExactly("parentId");
    }

    @Test
    void menuDeletionUsesBoundIdsAndNeverDropsTheScopeOnEmptyLists() {
        var subtree = configuration.getMappedStatement(MenuDAO.class.getName() + ".lockSubtreeIds")
                .getBoundSql(Map.of("id", 10L));
        assertThat(normalize(subtree)).contains("where id = ?").endsWith("for update");
        assertThat(wall.check(subtree.getSql()).getViolations()).isEmpty();

        for (var id : List.of(MenuDAO.class.getName() + ".deleteByIds",
                RoleMenuDAO.class.getName() + ".listRoleCodesByMenuIds",
                RoleMenuDAO.class.getName() + ".deleteByMenuIds")) {
            var statement = configuration.getMappedStatement(id);
            var scoped = statement.getBoundSql(Map.of("menuIds", List.of(10L, 11L)));
            assertThat(scoped.getParameterMappings()).hasSize(2);
            assertThat(wall.check(scoped.getSql()).getViolations()).as(id).isEmpty();

            var empty = statement.getBoundSql(Map.of("menuIds", List.of()));
            assertThat(normalize(empty)).contains("in (NULL)");
            assertThat(wall.check(empty.getSql()).getViolations()).as(id + " without IDs").isEmpty();
        }
    }

    private static Class<? extends BaseQuery> queryType(MappedStatement statement) throws ClassNotFoundException {
        var type = statement.getParameterMap().getType();
        if (type != null && BaseQuery.class.isAssignableFrom(type)) {
            return type.asSubclass(BaseQuery.class);
        }
        var id = statement.getId();
        int separator = id.lastIndexOf('.');
        var dao = Class.forName(id.substring(0, separator));
        for (var method : dao.getMethods()) {
            if (method.getName().equals(id.substring(separator + 1)) && method.getParameterCount() == 1
                    && BaseQuery.class.isAssignableFrom(method.getParameterTypes()[0])) {
                return method.getParameterTypes()[0].asSubclass(BaseQuery.class);
            }
        }
        return null;
    }

    private static BoundSql boundQuery(Class<?> dao, BaseQuery query) {
        return configuration.getMappedStatement(dao.getName() + ".queryList").getBoundSql(query);
    }

    private static String normalize(BoundSql boundSql) {
        return boundSql.getSql().replaceAll("\\s+", " ").trim();
    }
}
