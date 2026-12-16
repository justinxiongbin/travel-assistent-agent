package com.yq.travel.service.system;

import java.util.List;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.entity.query.system.UserRoleQuery;
import com.yq.travel.entity.domain.system.UserRoleDO;
import com.yq.travel.entity.dto.system.UserRoleDTO;

public interface UserRoleService {

	UserRoleDO queryById(Long id);

	List<UserRoleDO> queryList(UserRoleQuery userRoleQuery);

	PagedResponse<UserRoleDO> queryForPage(UserRoleQuery userRoleQuery);

	Response<?> insert(UserRoleDTO userRoleDTO);

	Response<?> updateById(UserRoleDTO userRoleDTO);

	Response<?> deleteById(Long userId);
	/**
	 * 保存用户角色
	 *
	 * @param userId
	 * @param roleIds
	 * @return
	 */
	boolean saveUserRoles(Long userId, List<Long> roleIds);
	/**
	 * 判断角色是否存在绑定的用户
	 *
	 * @param roleId 角色ID
	 * @return true：已分配 false：未分配
	 */
    boolean hasAssignedUsers(Long roleId);

}
