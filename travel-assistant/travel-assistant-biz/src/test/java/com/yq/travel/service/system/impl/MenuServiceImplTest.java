package com.yq.travel.service.system.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.BooleanNode;
import com.yq.travel.dao.system.MenuDAO;
import com.yq.travel.entity.domain.system.MenuDO;
import com.yq.travel.entity.query.system.MenuQuery;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MenuServiceImplTest {
    @ParameterizedTest
    @CsvSource({
            "M, notice,             , true",
            "M, faq,               1, true",
            "M, trip,              0, false",
            "C, /travel,           1, false",
            "M, https://example.org, 1, false"
    })
    void routesExposeCacheSettingOnlyForInternalPages(String type, String path, Integer keepAlive, boolean expected) {
        var menu = new MenuDO();
        menu.setId(1L);
        menu.setParentId(0L);
        menu.setType(type);
        menu.setRoutePath(path);
        menu.setKeepAlive(keepAlive);
        var dao = mock(MenuDAO.class);
        when(dao.queryList(any(MenuQuery.class))).thenReturn(List.of(menu));
        var service = new MenuServiceImpl(dao, null, null, null, null);

        var route = service.listCurrentUserRoutes(Set.of("ROOT"), true).get(0);
        // 前端将旧接口缺省值视为开启；显式关闭时响应中必须存在布尔值 false。
        var json = new ObjectMapper().valueToTree(route);
        assertThat(json.at("/meta/keepAlive")).isEqualTo(BooleanNode.valueOf(expected));
    }
}
