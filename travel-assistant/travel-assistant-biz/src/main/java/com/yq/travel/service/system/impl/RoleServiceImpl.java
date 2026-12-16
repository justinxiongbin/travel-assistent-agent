package com.yq.travel.service.system.impl;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.yq.travel.entity.dto.system.RoleMenuDTO;
import com.yq.travel.framework.exception.BusinessException;
import com.yq.travel.service.system.RoleMenuService;
import com.yq.travel.service.system.UserRoleService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.assembler.dovsdto.system.RoleDTODOConverterAssembler;
import com.yq.travel.dao.system.RoleDAO;
import com.yq.travel.entity.dto.system.RoleDTO;
import com.yq.travel.entity.domain.system.RoleDO;
import com.yq.travel.entity.query.system.RoleQuery;
import com.yq.travel.service.system.RoleService;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {

    private final RoleDAO roleDAO;

    private final RoleDTODOConverterAssembler roleDTODOConverterAssembler;

    private final RoleMenuService roleMenuService;

    private final UserRoleService userRoleService;

    @Override
    public boolean saveRole(RoleDTO roleDTO) {
        Long roleId = roleDTO.getId();

        // 编辑角色时，判断角色是否存在
        RoleDO oldRole = null;
        if (roleId != null) {
            RoleQuery roleQuery = new RoleQuery();
            roleQuery.setId(roleId);
            List<RoleDO> roleDOS = queryList(roleQuery);
            Assert.isTrue(CollectionUtils.isNotEmpty(roleDOS), "角色不存在");
        }

        String roleCode = roleDTO.getCode();
        RoleQuery roleQuery = new RoleQuery();
        if (roleId != null) {
            roleQuery.setNeId(roleId);
        }
        List<RoleDO> otherRoleDOS = queryList(roleQuery);

        boolean duplicate = otherRoleDOS.stream().anyMatch(r ->
                StrUtil.equals(r.getCode(), roleDTO.getCode()) || StrUtil.equals(r.getName(), roleDTO.getName()));
        Assert.isTrue(!duplicate, "角色名称或角色编码已存在，请修改后重试！");

        boolean result;
        if (roleId != null) {
            result = updateById(roleDTO).getIsSuccess();
        } else {
            result = insert(roleDTO).getIsSuccess();
        }
        if (result) {
            // 判断角色编码或状态是否修改，修改了则刷新权限缓存
            if (oldRole != null
                    && (
                    !StrUtil.equals(oldRole.getCode(), roleCode) ||
                            !ObjectUtil.equals(oldRole.getStatus(), roleDTO.getStatus()))) {
                roleMenuService.refreshRolePermsCache(oldRole.getCode(), roleCode);
            }
        }
        return result;
    }


    /**
     * 批量删除角色
     *
     * @param ids 角色ID，多个使用英文逗号(,)分割
     */
    @Override
    public void deleteRoles(String ids) {
        Assert.isTrue(StrUtil.isNotBlank(ids), "删除的角色ID不能为空");
        List<Long> roleIds = Arrays.stream(ids.split(","))
                .map(Long::parseLong)
                .toList();

        for (Long roleId : roleIds) {
            RoleQuery roleQuery = new RoleQuery();
            roleQuery.setId(roleId);
            List<RoleDO> roleDOS = queryList(roleQuery);
            Assert.isTrue(CollectionUtils.isNotEmpty(roleDOS), "角色不存在");

            RoleDO role = roleDOS.get(0);
            // 判断角色是否被用户关联
            boolean isRoleAssigned = userRoleService.hasAssignedUsers(roleId);
            Assert.isTrue(!isRoleAssigned, "角色【{}】已分配用户，请先解除关联后删除", role.getName());

            boolean deleteResult = deleteById(roleId).getIsSuccess();
            if (deleteResult) {
                // 删除成功，刷新权限缓存
                roleMenuService.refreshRolePermsCache(role.getCode());
            }
        }
    }

    @Override
    public boolean updateRoleStatus(Long roleId, Integer status) {
        RoleQuery roleQuery = new RoleQuery();
        roleQuery.setId(roleId);
        List<RoleDO> roleDOS = queryList(roleQuery);
        if (CollectionUtils.isEmpty(roleDOS)) {
            throw new BusinessException("角色不存在");
        }

        RoleDTO roleDTO = new RoleDTO();
        roleDTO.setId(roleId);
        roleDTO.setStatus(status);
        boolean result = updateById(roleDTO).getIsSuccess();
        if (result) {
            // 刷新角色的权限缓存
            roleMenuService.refreshRolePermsCache(roleDOS.get(0).getCode());
        }
        return result;
    }


    /**
     * 修改角色的资源权限
     *
     * @param roleId  角色ID
     * @param menuIds 菜单ID集合
     */
    @Transactional
    @CacheEvict(cacheNames = "menu", key = "'routes'")
    @Override
    public void assignMenusToRole(Long roleId, List<Long> menuIds) {
        RoleQuery roleQuery = new RoleQuery();
        roleQuery.setId(roleId);
        List<RoleDO> roleDOS = queryList(roleQuery);
        if (CollectionUtils.isEmpty(roleDOS)) {
            throw new RuntimeException("角色不存在");
        }
        RoleDO role = roleDOS.get(0);
        // 删除角色菜单
        roleMenuService.deleteByRoleId(roleId);
        // 新增角色菜单
        if (CollectionUtil.isNotEmpty(menuIds)) {
            List<RoleMenuDTO> roleMenus = menuIds
                    .stream()
                    .map(menuId -> new RoleMenuDTO(roleId, menuId))
                    .toList();

            roleMenuService.batchInsert(roleMenus);
        }

        // 刷新角色的权限缓存getMaximumDataScope
        roleMenuService.refreshRolePermsCache(role.getCode());
    }


    @Override
    public RoleDO queryById(Long id) {
        RoleQuery roleQuery = new RoleQuery();
        roleQuery.setId(id);
        List<RoleDO> roleDOS = queryList(roleQuery);
        if (CollectionUtils.isNotEmpty(roleDOS)) {
            return roleDOS.get(0);
        }
        return null;
    }

    @Override
    public List<RoleDO> queryList(RoleQuery roleQuery) {
        return roleDAO.queryList(roleQuery);
    }

    @Override
    public PagedResponse<RoleDO> queryForPage(RoleQuery roleQuery) {
        int total = roleDAO.queryCount(roleQuery);
        List<RoleDO> doList = roleDAO.queryForPage(roleQuery);
        return PagedResponse.writeSuccess(doList, new Pagination(total, roleQuery));
    }

    @Override
    public Response<?> insert(RoleDTO roleDTO) {
        RoleDO roleDO = roleDTODOConverterAssembler.dtoToDO(roleDTO);
        if (roleDAO.insert(roleDO) > 0) {
            return Response.writeSuccess("新增成功");
        }
        return Response.writeError("新增失败");
    }

    @Override
    public Response<?> updateById(RoleDTO roleDTO) {
        RoleDO roleDO = roleDTODOConverterAssembler.dtoToDO(roleDTO);
        if (roleDAO.updateById(roleDO) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Override
    public Response<?> deleteById(Long id) {
        if (roleDAO.deleteById(id) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }

    /**
     * 获取最大范围的数据权限
     *
     * @param roles 角色编码集合
     * @return {@link Integer} – 数据权限范围
     */
    @Override
    public Integer getMaximumDataScope(Set<String> roles) {
        Integer dataScope = roleDAO.getMaximumDataScope(roles);
        return dataScope;
    }

}