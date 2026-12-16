package com.yq.travel.dao.system;

import java.util.List;
import java.util.Set;

import com.yq.travel.entity.domain.system.RoleMenuDO;
import com.yq.travel.entity.domain.system.RolePermsDO;
import com.yq.travel.entity.query.system.RoleMenuQuery;
import org.apache.ibatis.annotations.Param;

public interface RoleMenuDAO {

    List<RoleMenuDO> queryList(RoleMenuQuery roleMenuQuery);

    int queryCount(RoleMenuQuery roleMenuQuery);

    List<RoleMenuDO> queryForPage(RoleMenuQuery roleMenuQuery);

    int insert(RoleMenuDO roleMenuDO);

    /**
     * 批量插入角色菜单关联
     *
     * @param list 角色菜单关联列表
     * @return 插入行数
     */
    int batchInsert(@Param("list") List<RoleMenuDO> list);

    int updateById(RoleMenuDO roleMenuDO);

    int deleteByRoleId(Long roleId);

    List<String> listRoleCodesByMenuIds(@Param("menuIds") List<Long> menuIds);

    int deleteByMenuIds(@Param("menuIds") List<Long> menuIds);

    /**
     * 获取权限和拥有权限的角色列表
     */
    List<RolePermsDO> getRolePermsList(@Param("roleCode") String roleCode);


    /**
     * 获取角色权限集合
     *
     * @param roles
     * @return
     */
    Set<String> listRolePerms(@Param("roles") Set<String> roles);


    /**
     * 获取角色拥有的菜单ID集合
     *
     * @param roleId 角色ID
     * @return 菜单ID集合
     */
    List<Long> listMenuIdsByRoleId(@Param("roleId") Long roleId);
}
