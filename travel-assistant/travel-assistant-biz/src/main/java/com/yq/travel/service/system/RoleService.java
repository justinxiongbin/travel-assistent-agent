package com.yq.travel.service.system;

import java.util.List;
import java.util.Set;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.entity.query.system.RoleQuery;
import com.yq.travel.entity.domain.system.RoleDO;
import com.yq.travel.entity.dto.system.RoleDTO;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.transaction.annotation.Transactional;

public interface RoleService {

	RoleDO queryById(Long id);

	List<RoleDO> queryList(RoleQuery roleQuery);

	PagedResponse<RoleDO> queryForPage(RoleQuery roleQuery);

	Response<?> insert(RoleDTO roleDTO);

	Response<?> updateById(RoleDTO roleDTO);

	Response<?> deleteById(Long id);

    Integer getMaximumDataScope(Set<String> roles);

	boolean saveRole(RoleDTO roleDTO);

	void deleteRoles(String ids);

	boolean updateRoleStatus(Long roleId, Integer status);

	@Transactional
	@CacheEvict(cacheNames = "menu", key = "'routes'")
	void assignMenusToRole(Long roleId, List<Long> menuIds);
}
