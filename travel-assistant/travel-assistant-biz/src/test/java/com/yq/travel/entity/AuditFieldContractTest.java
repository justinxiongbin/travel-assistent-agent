package com.yq.travel.entity;

import com.yq.travel.entity.domain.system.DeptDO;
import com.yq.travel.entity.domain.system.DictDO;
import com.yq.travel.entity.domain.system.DictItemDO;
import com.yq.travel.entity.domain.system.LogDO;
import com.yq.travel.entity.domain.system.RoleDO;
import com.yq.travel.entity.domain.system.UserDO;
import com.yq.travel.entity.domain.system.UserNoticeDO;
import com.yq.travel.entity.dto.system.RoleDTO;
import com.yq.travel.entity.dto.system.UserDTO;
import com.yq.travel.entity.query.system.DeptQuery;
import com.yq.travel.entity.query.system.DictQuery;
import com.yq.travel.entity.query.system.LogQuery;
import com.yq.travel.entity.query.system.RoleQuery;
import com.yq.travel.entity.query.system.UserQuery;
import com.yq.travel.entity.vo.system.LogVO;
import com.yq.travel.framework.arch.contract.BaseDO;
import com.yq.travel.framework.arch.contract.BaseDTO;
import com.yq.travel.framework.arch.contract.BaseQuery;
import com.yq.travel.framework.arch.contract.BaseVO;
import org.junit.jupiter.api.Test;

import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.lang.reflect.Field;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AuditFieldContractTest {
    @Test
    void auditPropertiesHaveOneNameInEveryBaseContract() throws Exception {
        for (Class<?> base : List.of(BaseDO.class, BaseDTO.class, BaseVO.class, BaseQuery.class)) {
            assertThat(Introspector.getBeanInfo(base).getPropertyDescriptors())
                    .as(base.getSimpleName()).extracting(PropertyDescriptor::getName)
                    .contains("createBy", "createAt", "updateBy", "updateAt")
                    .doesNotContain("createTime", "updateTime");
        }
    }

    @Test
    void businessClassesInheritAuditPropertiesWithoutShadowingThem() {
        for (Class<?> entity : List.of(DeptDO.class, DictDO.class, DictItemDO.class, LogDO.class, RoleDO.class,
                UserDO.class, UserNoticeDO.class, RoleDTO.class, UserDTO.class, DeptQuery.class,
                DictQuery.class, LogQuery.class, RoleQuery.class, UserQuery.class, LogVO.class)) {
            assertThat(entity.getDeclaredFields())
                    .as(entity.getSimpleName()).extracting(Field::getName)
                    .doesNotContain("createBy", "createAt", "createTime", "updateBy", "updateAt", "updateTime");
        }
    }
}
