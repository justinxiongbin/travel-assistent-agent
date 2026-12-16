package com.yq.travel.service.system.impl;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import cn.hutool.core.collection.CollectionUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.assembler.dovsdto.system.UserRoleDTODOConverterAssembler;
import com.yq.travel.dao.system.UserRoleDAO;
import com.yq.travel.entity.dto.system.UserRoleDTO;
import com.yq.travel.entity.domain.system.UserRoleDO;
import com.yq.travel.entity.query.system.UserRoleQuery;
import org.apache.commons.collections4.CollectionUtils;

import com.yq.travel.service.system.UserRoleService;

@Service
@RequiredArgsConstructor
public class UserRoleServiceImpl implements UserRoleService {

    private final UserRoleDAO userRoleDAO;

    private final UserRoleDTODOConverterAssembler userRoleDTODOConverterAssembler;


    /**
     * 保存用户角色
     *
     * @param userId  用户ID
     * @param roleIds 选择的角色ID集合
     * @return
     */
    @Override
    public boolean saveUserRoles(Long userId, List<Long> roleIds) {
        if (userId == null || CollectionUtil.isEmpty(roleIds)) {
            return false;
        }

        // 获取现有角色
        UserRoleQuery userRoleQuery = new UserRoleQuery();
        userRoleQuery.setUserId(userId);
        List<UserRoleDO> userRoleDOS = userRoleDAO.queryList(userRoleQuery);
        List<Long> userRoleIds = userRoleDOS.parallelStream().map(UserRoleDO::getRoleId).toList();

        // 使用Set提升对比效率
        Set<Long> oldRoles = new HashSet<>(userRoleIds);
        Set<Long> newRoles = new HashSet<>(roleIds);

        // 计算变更集
        Set<Long> addedRoles = new HashSet<>(newRoles);
        addedRoles.removeAll(oldRoles);

        Set<Long> removedRoles = new HashSet<>(oldRoles);
        removedRoles.removeAll(newRoles);

        boolean rolesChanged = !addedRoles.isEmpty() || !removedRoles.isEmpty();

        // 批量保存新增角色
        if (!addedRoles.isEmpty()) {
           List<UserRoleDO> addList = new ArrayList<>();
            for (Long roleId : addedRoles) {
                UserRoleDO userRoleDO = new UserRoleDO();
                userRoleDO.setUserId(userId);
                userRoleDO.setRoleId(roleId);
                addList.add(userRoleDO);
            }
            userRoleDAO.insertBatch(addList);
        }

        // 删除废弃角色
        if (!removedRoles.isEmpty()) {
            UserRoleQuery removeQuery  = new UserRoleQuery();
            removeQuery.setUserId(userId);
            removeQuery.setRoleIdList(removedRoles);
            userRoleDAO.deleteByCondition(removeQuery);
        }

        return  rolesChanged;
    }

    @Override
    public UserRoleDO queryById(Long id) {
        UserRoleQuery userRoleQuery = new UserRoleQuery();
        userRoleQuery.setId(id);
        List<UserRoleDO> userRoleDOS = queryList(userRoleQuery);
        if (CollectionUtils.isNotEmpty(userRoleDOS)) {
            return userRoleDOS.get(0);
        }
        return null;
    }

    @Override
    public List<UserRoleDO> queryList(UserRoleQuery userRoleQuery) {
        return userRoleDAO.queryList(userRoleQuery);
    }

    @Override
    public PagedResponse<UserRoleDO> queryForPage(UserRoleQuery userRoleQuery) {
        int total = userRoleDAO.queryCount(userRoleQuery);
        List<UserRoleDO> doList = userRoleDAO.queryForPage(userRoleQuery);
        return PagedResponse.writeSuccess(doList, new Pagination(total, userRoleQuery));
    }

    @Override
    public Response<?> insert(UserRoleDTO userRoleDTO) {
        UserRoleDO userRoleDO = userRoleDTODOConverterAssembler.dtoToDO(userRoleDTO);
        if (userRoleDAO.insert(userRoleDO) > 0) {
            return Response.writeSuccess("新增成功");
        }
        return Response.writeError("新增失败");
    }

    @Override
    public Response<?> updateById(UserRoleDTO userRoleDTO) {
        UserRoleDO userRoleDO = userRoleDTODOConverterAssembler.dtoToDO(userRoleDTO);
        if (userRoleDAO.updateById(userRoleDO) > 0) {
            return Response.writeSuccess("修改成功");
        }
        return Response.writeError("修改失败");
    }

    @Override
    public Response<?> deleteById(Long userId) {
        if (userRoleDAO.deleteById(userId) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }

    /**
     * 判断角色是否存在绑定的用户
     *
     * @param roleId 角色ID
     * @return true：已分配 false：未分配
     */
    @Override
    public boolean hasAssignedUsers(Long roleId) {
        int count = userRoleDAO.countUsersByRoleId(roleId);
        return count > 0;
    }

}