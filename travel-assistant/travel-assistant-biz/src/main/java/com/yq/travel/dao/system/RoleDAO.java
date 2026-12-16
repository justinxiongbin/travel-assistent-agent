package com.yq.travel.dao.system;

import java.util.List;
import java.util.Set;

import org.apache.ibatis.annotations.Param;

import com.yq.travel.entity.domain.system.RoleDO;
import com.yq.travel.entity.query.system.RoleQuery;

public interface RoleDAO {

    List<RoleDO> queryList(RoleQuery roleQuery);

    int queryCount(RoleQuery roleQuery);

    List<RoleDO> queryForPage(RoleQuery roleQuery);
    
    int insert(RoleDO roleDO);

    int updateById(RoleDO roleDO);
    
    int deleteById(Long id);

    /**
     * 获取最大范围的数据权限
     *
     * @param roles 角色编码集合
     * @return {@link Integer} – 数据权限范围
     */
    Integer getMaximumDataScope(@Param("roles") Set<String> roles);
}
