package com.yq.travel.assembler.dovsvo.system;

import com.yq.travel.entity.domain.system.RoleDO;
import com.yq.travel.entity.query.system.RoleQuery;
import com.yq.travel.service.system.RoleService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Component;

import com.yq.travel.framework.convertor.AbstractVODOConverterAssembler;
import com.yq.travel.entity.domain.system.UserRoleDO;
import com.yq.travel.entity.vo.system.UserRoleVO;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class UserRoleVODOConverterAssembler extends AbstractVODOConverterAssembler<UserRoleVO, UserRoleDO> {

    private final RoleService roleService;

    @Override
    public List<UserRoleVO> completeVOList(List<UserRoleDO> doList) {
        List<UserRoleVO> voList = super.completeVOList(doList);
        if (CollectionUtils.isEmpty(voList)) {
            return voList;
        }

        Set<Long> roleIds = doList.stream().map(UserRoleDO::getRoleId).collect(Collectors.toSet());
        RoleQuery roleQuery = new RoleQuery();
        roleQuery.setIdList(roleIds);
        List<RoleDO> roleDOS = roleService.queryList(roleQuery);
        Map<Long, String> roleMap = roleDOS.stream().collect(Collectors.toMap(RoleDO::getId, RoleDO::getName));

        for (UserRoleVO userRoleVO : voList) {
            userRoleVO.setRoleName(Objects.isNull(roleMap.get(userRoleVO.getRoleId())) ? "" : roleMap.get(userRoleVO.getRoleId()));
        }

        return voList;
    }
}