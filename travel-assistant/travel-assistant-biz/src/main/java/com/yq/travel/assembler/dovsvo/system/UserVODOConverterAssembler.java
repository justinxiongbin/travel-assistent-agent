package com.yq.travel.assembler.dovsvo.system;

import com.yq.travel.entity.domain.system.DeptDO;
import com.yq.travel.entity.domain.system.UserRoleDO;
import com.yq.travel.entity.query.system.DeptQuery;
import com.yq.travel.entity.query.system.UserRoleQuery;
import com.yq.travel.entity.vo.system.UserRoleVO;
import com.yq.travel.service.system.DeptService;
import com.yq.travel.service.system.UserRoleService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Component;

import com.yq.travel.framework.convertor.AbstractVODOConverterAssembler;
import com.yq.travel.entity.domain.system.UserDO;
import com.yq.travel.entity.vo.system.UserVO;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class UserVODOConverterAssembler extends AbstractVODOConverterAssembler<UserVO, UserDO> {

    private final UserRoleService userRoleService;

    private final DeptService deptService;

    private final UserRoleVODOConverterAssembler userRoleVODOConverterAssembler;

    @Override
    public List<UserVO> completeVOList(List<UserDO> doList) {
        List<UserVO> voList = super.completeVOList(doList);
        if (CollectionUtils.isEmpty(voList)) {
            return voList;
        }

        Set<Long> deptIds = doList.stream().map(UserDO::getDeptId).collect(Collectors.toSet());
        DeptQuery deptQuery = new DeptQuery();
        deptQuery.setIdList(deptIds);
        List<DeptDO> deptDOS = deptService.queryList(deptQuery);
        Map<Long, String> deptMap = deptDOS.stream().collect(Collectors.toMap(DeptDO::getId, DeptDO::getName));

        Set<Long> userIds = doList.stream().map(UserDO::getId).collect(Collectors.toSet());
        UserRoleQuery userRoleQuery = new UserRoleQuery();
        userRoleQuery.setUserIdList(userIds);
        List<UserRoleDO> userRoleDOS = userRoleService.queryList(userRoleQuery);
        List<UserRoleVO> userRoleVOS = userRoleVODOConverterAssembler.completeVOList(userRoleDOS);
        // 按 userId 分组，同一 userId 的 roleName 用逗号连接
        Map<Long, String> userIdToRoleNames = userRoleVOS.stream()
                .collect(Collectors.groupingBy(
                        UserRoleVO::getUserId,
                        Collectors.mapping(UserRoleVO::getRoleName,
                                Collectors.joining(","))));

        for (UserVO userVO : voList) {
            userVO.setDeptName(deptMap.get(userVO.getDeptId()));
            userVO.setRoleNames(Objects.isNull(userIdToRoleNames.get(userVO.getId())) ? "" : userIdToRoleNames.get(userVO.getId()));
        }

        return voList;
    }

    @Override
    public UserVO completeVO(UserDO doObject) {
        UserVO userVO = super.completeVO(doObject);
        UserRoleQuery userRoleQuery = new UserRoleQuery();
        userRoleQuery.setUserId(doObject.getId());
        List<UserRoleDO> userRoleDOS = userRoleService.queryList(userRoleQuery);
        userVO.setRoleIds(userRoleDOS.stream().map(UserRoleDO::getRoleId).collect(Collectors.toList()));
        return userVO;
    }
}