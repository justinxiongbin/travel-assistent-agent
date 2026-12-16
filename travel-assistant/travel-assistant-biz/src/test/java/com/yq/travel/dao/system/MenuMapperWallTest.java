package com.yq.travel.dao.system;

import com.alibaba.druid.wall.Violation;
import com.alibaba.druid.wall.spi.MySqlWallProvider;
import com.yq.travel.entity.domain.system.MenuDO;
import com.yq.travel.entity.query.system.MenuQuery;
import com.yq.travel.framework.arch.contract.BaseQuery.OrderType;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;

class MenuMapperWallTest {

    private static final String MAPPER = "mybatis/mapper/system/menu-mapper.xml";
    private static Configuration configuration;
    private final MySqlWallProvider wall = new MySqlWallProvider();

    @BeforeAll
    static void loadMapper() throws IOException {
        configuration = new Configuration();
        configuration.getTypeAliasRegistry().registerAlias(MenuQuery.class);
        configuration.getTypeAliasRegistry().registerAlias(MenuDO.class);
        try (InputStream input = Resources.getResourceAsStream(MAPPER)) {
            new XMLMapperBuilder(input, configuration, MAPPER, configuration.getSqlFragments()).parse();
        }
    }

    @Test
    void unfilteredListPassesWallAndKeepsSortOrder() {
        assertSql("queryList", sortedQuery(), "select * from sys_menu order by sort asc");
    }

    @Test
    void filteredListKeepsBoundPredicates() {
        MenuQuery query = sortedQuery();
        query.setParentId(42L);
        query.setType("M");

        assertSql("queryList", query, "select * from sys_menu WHERE parent_id = ? and type = ? order by sort asc",
                "parentId", "type");
    }

    @Test
    void unfilteredCountPassesWall() {
        assertSql("queryCount", new MenuQuery(), "select count(*) from sys_menu");
    }

    @Test
    void unfilteredPagePassesWallAndKeepsPagination() {
        MenuQuery query = sortedQuery();
        query.setCurPage(1);
        query.setPageSize(20);

        assertSql("queryForPage", query, "select * from sys_menu order by sort asc limit ?, ?", "startRow", "pageSize");
    }

    private static MenuQuery sortedQuery() {
        MenuQuery query = new MenuQuery();
        query.orderBy("sort", OrderType.Asc);
        return query;
    }

    private void assertSql(String statement, MenuQuery query, String expectedSql, String... parameterNames) {
        var boundSql = configuration.getMappedStatement(MenuDAO.class.getName() + "." + statement).getBoundSql(query);
        var sql = boundSql.getSql().replaceAll("\\s+", " ").trim();

        assertThat(wall.check(sql).getViolations()).as("Druid Wall SQL: %s", sql)
                .extracting(Violation::getMessage).isEmpty();
        assertThat(sql).isEqualTo(expectedSql);
        assertThat(boundSql.getParameterMappings()).extracting(ParameterMapping::getProperty)
                .containsExactly(parameterNames);
    }
}
