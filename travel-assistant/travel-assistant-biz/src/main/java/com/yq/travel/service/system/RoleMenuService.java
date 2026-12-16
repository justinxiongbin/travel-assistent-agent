package com.yq.travel.service.system;

import java.util.List;
import java.util.Set;

import com.yq.travel.entity.domain.system.RolePermsDO;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.entity.query.system.RoleMenuQuery;
import com.yq.travel.entity.domain.system.RoleMenuDO;
import com.yq.travel.entity.dto.system.RoleMenuDTO;

public interface RoleMenuService {

	RoleMenuDO queryById(Long id);

	List<RoleMenuDO> queryList(RoleMenuQuery roleMenuQuery);

	PagedResponse<RoleMenuDO> queryForPage(RoleMenuQuery roleMenuQuery);

	Response<?> insert(RoleMenuDTO roleMenuDTO);

	/**
	 * 批量插入角色菜单关联
	 *
	 * @param list 角色菜单关联 DTO 列表
	 * @return 操作结果
	 */
	Response<?> batchInsert(List<RoleMenuDTO> list);

	Response<?> updateById(RoleMenuDTO roleMenuDTO);

	Response<?> deleteByRoleId(Long roleId);

    List<RolePermsDO> getRolePermsList(String roleCode);

	Set<String> listRolePerms(Set<String> roles);

	/**
	 * 获取角色拥有的菜单ID集合
	 *
	 * @param roleId 角色ID
	 * @return 菜单ID集合
	 */
	List<Long> listMenuIdsByRoleId(Long roleId);

	void initRolePermsCache();

	void refreshRolePermsCache();

	void refreshRolePermsCache(String roleCode);

	void refreshRolePermsCache(String oldRoleCode, String newRoleCode);

	Set<String> getRolePermsByRoleCodes(Set<String> roles);
}
