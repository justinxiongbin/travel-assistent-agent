package com.yq.travel.service.system.impl;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import cn.hutool.core.lang.Assert;
import com.yq.travel.entity.domain.system.UserAuthInfoDO;
import com.yq.travel.service.system.UserRoleService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.assembler.dovsdto.system.UserDTODOConverterAssembler;
import com.yq.travel.dao.system.UserDAO;
import com.yq.travel.entity.dto.system.UserDTO;
import com.yq.travel.entity.domain.system.UserDO;
import com.yq.travel.entity.query.system.UserQuery;
import com.yq.travel.service.system.DeptService;
import com.yq.travel.service.system.UserService;
import org.springframework.transaction.annotation.Transactional;


@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserDAO userDAO;

    private final UserRoleService userRoleService;

    private final UserDTODOConverterAssembler userDTODOConverterAssembler;

    private final DeptService deptService;

    @Override
    public UserDO queryById(Long id) {
        UserQuery userQuery = new UserQuery();
        userQuery.setId(id);
        List<UserDO> userDOS = queryList(userQuery);
        if (CollectionUtils.isNotEmpty(userDOS)) {
            return userDOS.get(0);
        }
        return null;
    }

    @Override
    public List<UserDO> queryList(UserQuery userQuery) {
        return userDAO.queryList(userQuery);
    }

    @Override
    public PagedResponse<UserDO> queryForPage(UserQuery userQuery) {
        int total = userDAO.queryCount(userQuery);
        List<UserDO> doList = userDAO.queryForPage(userQuery);
        return PagedResponse.writeSuccess(doList, new Pagination(total, userQuery));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Response<Boolean> insert(UserDTO userDTO) {
        UserQuery userQuery = new UserQuery();
        userQuery.setUsername(userDTO.getUsername());
        List<UserDO> userDOS = queryList(userQuery);
        Assert.isTrue(CollectionUtils.isEmpty(userDOS), "用户名已存在");
        UserDO userDO = userDTODOConverterAssembler.dtoToDO(userDTO);
        if (userDAO.insert(userDO) > 0) {
            // 保存用户角色（insert 后 userDO.id 才有值）
            userDTO.setId(userDO.getId());
            boolean rolesChanged = userRoleService.saveUserRoles(userDO.getId(), userDTO.getRoleIds());
            return Response.writeSuccess("新增成功", rolesChanged);
        }
        return Response.writeError("新增失败");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Response<Boolean> updateById(UserDTO userDTO) {
        UserQuery userQuery = new UserQuery();
        userQuery.setId(userDTO.getId());
        List<UserDO> userDOS = queryList(userQuery);
        if (CollectionUtils.isEmpty(userDOS)) {
            return Response.writeError("用户不存在");
        }
        // 检查用户名是否已存在（排除当前用户）
        if (!userDTO.getId().equals(userDOS.get(0).getId()) && userDOS.get(0).getUsername().equals(userDTO.getUsername())) {
            return Response.writeError("用户名已存在");
        }

        UserDO userDO = userDTODOConverterAssembler.dtoToDO(userDTO);
        if (userDAO.updateById(userDO) > 0) {
            // 保存用户角色
            boolean rolesChanged = userRoleService.saveUserRoles(userDTO.getId(), userDTO.getRoleIds());
            return Response.writeSuccess("修改成功", rolesChanged);
        }
        return Response.writeError("修改失败");
    }

    @Override
    public Response<?> deleteById(Long id) {
        if (userDAO.deleteById(id) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }

    @Override
    public Response deleteByIds(String ids) {
        Set<Long> idSet = Arrays.stream(ids.split(","))
                .filter(id -> id != null && !id.trim().isEmpty())
                .map(String::trim)
                .map(Long::valueOf)
                .collect(Collectors.toSet());
        if (userDAO.deleteByIds(idSet) > 0) {
            return Response.writeSuccess("删除成功");
        }
        return Response.writeError("删除失败");
    }


    @Override
    public UserAuthInfoDO getAuthInfoByUsername(String username) {
        return userDAO.getAuthInfoByUsername(username);
    }

    @Override
    public UserAuthInfoDO getAuthInfoByOpenId(String openid) {
        return userDAO.getAuthInfoByOpenId(openid);
    }

    @Override
    public UserAuthInfoDO getAuthInfoByMobile(String mobile) {
        return userDAO.getAuthInfoByMobile(mobile);
    }

    @Override
    public UserDO getUserProfile(Long userId) {
        return userDAO.getUserProfile(userId);
    }

}
