package com.yq.travel.assembler.dovsvo.system;

import com.google.common.collect.Sets;
import com.yq.travel.entity.domain.system.UserDO;
import com.yq.travel.entity.query.system.UserQuery;
import com.yq.travel.service.system.UserService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Component;

import com.yq.travel.framework.convertor.AbstractVODOConverterAssembler;
import com.yq.travel.entity.domain.system.LogDO;
import com.yq.travel.entity.vo.system.LogVO;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class LogVODOConverterAssembler extends AbstractVODOConverterAssembler<LogVO, LogDO> {

    private final UserService userService;

    @Override
    public List<LogVO> completeVOList(List<LogDO> doList) {
        List<LogVO> voList = super.completeVOList(doList);
        if (CollectionUtils.isEmpty(doList)) {
            return voList;
        }

        Set<Long> userIds = Sets.newHashSet();
        for (LogVO logVO : voList) {
            userIds.add(logVO.getCreateBy());
        }

        UserQuery userQuery = new UserQuery();
        userQuery.setIdList(userIds);
        List<UserDO> userDOS = userService.queryList(userQuery);
        Map<Long, UserDO> userMap = userDOS.stream().collect(Collectors.toMap(UserDO::getId, userDO -> userDO));

        for (LogVO logVO : voList) {
            if (!Objects.isNull(userMap.get(logVO.getCreateBy()))) {
                logVO.setOperator(userMap.get(logVO.getCreateBy()).getNickname());
            }
            logVO.setRegion(logVO.getProvince() + " " + logVO.getCity());
            logVO.setBrowser(logVO.getBrowser() + " " + logVO.getBrowserVersion());
        }

        return voList;
    }
}