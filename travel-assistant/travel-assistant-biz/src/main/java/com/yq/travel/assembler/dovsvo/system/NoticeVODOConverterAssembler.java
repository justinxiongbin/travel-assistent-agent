package com.yq.travel.assembler.dovsvo.system;

import com.yq.travel.entity.domain.system.UserDO;
import com.yq.travel.entity.query.system.UserQuery;
import com.yq.travel.service.system.UserService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Component;

import com.yq.travel.framework.convertor.AbstractVODOConverterAssembler;
import com.yq.travel.entity.domain.system.NoticeDO;
import com.yq.travel.entity.vo.system.NoticeVO;

import java.util.*;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class NoticeVODOConverterAssembler extends AbstractVODOConverterAssembler<NoticeVO, NoticeDO> {

    private final UserService userService;


    @Override
    public List<NoticeVO> completeVOList(List<NoticeDO> doList) {
        List<NoticeVO> voList = new ArrayList<>();


        Set<Long> userIds = new HashSet<>();
        for (NoticeDO doObject : doList) {
            userIds.add(doObject.getPublisherId());
        }

        UserQuery userQuery = new UserQuery();
        userQuery.setIdList(userIds);
        List<UserDO> userDOS = userService.queryList(userQuery);
        Map<Long, UserDO> userMap = userDOS.stream().collect(Collectors.toMap(UserDO::getId, userDO -> userDO));

        for (NoticeDO doObject : doList) {
            NoticeVO vo = new NoticeVO();
            vo.setContent(doObject.getContent());
            vo.setId(doObject.getId());
            vo.setLevel(doObject.getLevel());
            vo.setPublishStatus(doObject.getPublishStatus());
            vo.setPublisherName(userMap.get(doObject.getPublisherId()).getNickname());
            vo.setTargetType(doObject.getTargetType());
            vo.setTitle(doObject.getTitle());
            vo.setType(doObject.getType());
            vo.setTargetUserIds(cn.hutool.core.util.StrUtil.split(doObject.getTargetUserIds(), ","));
            vo.setCreateAt(doObject.getCreateAt());
            vo.setUpdateAt(doObject.getUpdateAt());
            vo.setPublishTime(doObject.getPublishTime());
            vo.setRevokeTime(doObject.getRevokeTime());
            voList.add(vo);
        }

        return voList;
    }

    @Override
    public NoticeVO completeVO(NoticeDO doObject) {
        NoticeVO vo = new NoticeVO();
        vo.setContent(doObject.getContent());
        vo.setId(doObject.getId());
        vo.setLevel(doObject.getLevel());
        vo.setPublishStatus(doObject.getPublishStatus());
        vo.setPublishTime(doObject.getPublishTime());
        vo.setCreateAt(doObject.getCreateAt());
        vo.setUpdateAt(doObject.getUpdateAt());
        vo.setRevokeTime(doObject.getRevokeTime());
        vo.setTargetType(doObject.getTargetType());
        vo.setTitle(doObject.getTitle());
        vo.setType(doObject.getType());
        vo.setTargetUserIds(cn.hutool.core.util.StrUtil.split(doObject.getTargetUserIds(), ","));
        UserQuery userQuery = new UserQuery();
        userQuery.setId(doObject.getPublisherId());
        List<UserDO> userDOS = userService.queryList(userQuery);
        if (CollectionUtils.isNotEmpty(userDOS)) {
            vo.setPublisherName(userDOS.get(0).getNickname());
        }
        return vo;
    }
}