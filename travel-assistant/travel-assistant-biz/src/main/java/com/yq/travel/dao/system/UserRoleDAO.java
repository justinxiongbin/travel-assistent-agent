package com.yq.travel.dao.system;

import java.util.List;

import com.yq.travel.entity.domain.system.UserRoleDO;
import com.yq.travel.entity.query.system.UserRoleQuery;

public interface UserRoleDAO {

    List<UserRoleDO> queryList(UserRoleQuery userRoleQuery);

    int queryCount(UserRoleQuery userRoleQuery);

    List<UserRoleDO> queryForPage(UserRoleQuery userRoleQuery);
    
    int insert(UserRoleDO userRoleDO);

    /**
     * 批量插入用户角色关联
     *
     * @param list 用户角色关联列表
     * @return 插入条数
     */
    int insertBatch(List<UserRoleDO> list);

    int updateById(UserRoleDO userRoleDO);
    
    int deleteById(Long userId);

    int deleteByCondition(UserRoleQuery userRoleQuery);

    /**
     * 获取角色绑定的用户数
     *
     * @param roleId 角色ID
     */
    int countUsersByRoleId(Long roleId);
}
