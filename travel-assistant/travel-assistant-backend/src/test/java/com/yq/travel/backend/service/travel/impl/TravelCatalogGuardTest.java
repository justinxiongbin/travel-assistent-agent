package com.yq.travel.backend.service.travel.impl;

import com.yq.travel.backend.service.travel.TravelDemandType;
import com.yq.travel.entity.domain.travel.TravelKnowledgeBaseDO;
import com.yq.travel.framework.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.*;

class TravelCatalogGuardTest {
    private final JdbcTemplate db = new JdbcTemplate(new DriverManagerDataSource(
            "jdbc:h2:mem:catalogGuard;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
    private final TravelCatalogGuard guard = new TravelCatalogGuard(db);

    @BeforeEach
    void setup() {
        db.execute("drop all objects");
        db.execute("create table sys_district(id bigint primary key, parent_id bigint, level int)");
        db.execute("insert into sys_district values(430000,0,1),(430100,430000,2),(430200,430000,2)");
        db.execute("create table travel_knowledge_base(id bigint primary key, district_id bigint, name varchar(120), status int, is_delete int)");
        db.execute("insert into travel_knowledge_base values(1,430100,'景点攻略',1,0),(2,430100,'住宿攻略',0,1)");
        db.execute("create table travel_document(id bigint primary key, knowledge_base_id bigint, is_delete int)");
    }

    @Test
    void onlySixTypesAndOnePerCityIncludingDisabled() {
        assertThat(TravelDemandType.NAMES).containsExactly("景点攻略","美食攻略","住宿攻略","交通攻略","行程攻略","出行注意事项");
        TravelDemandType.NAMES.forEach(name -> guard.library(null, base(430200L, name)));
        assertThatThrownBy(() -> guard.library(null, base(430100L, "长沙美食")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("需求类型");
        assertThatThrownBy(() -> guard.library(null, base(430100L, "景点攻略")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("已建");
        guard.library(null, base(430100L, "住宿攻略"));
    }

    @Test
    void onlyEmptyLibraryCanChangeCityOrTypeEvenOnPartialUpdates() {
        db.execute("insert into travel_document values(1,1,0)");
        guard.library(1L, base(430100L, "景点攻略"));
        assertThatThrownBy(() -> guard.library(1L, base(null, "交通攻略")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("归属");
        assertThatThrownBy(() -> guard.library(1L, base(430200L, null)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("归属");
        db.execute("update travel_document set is_delete=1");
        guard.library(1L, base(430200L, "美食攻略"));
    }

    private TravelKnowledgeBaseDO base(Long city, String name) {
        var base = new TravelKnowledgeBaseDO();
        base.setDistrictId(city);
        base.setName(name);
        return base;
    }
}
