package com.yq.travel.backend.service.system.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import com.yq.travel.assembler.dovsdto.system.NoticeDTODOConverterAssembler;
import com.yq.travel.backend.common.websocket.publisher.WebSocketPublisher;
import com.yq.travel.backend.common.websocket.topic.WebSocketTopics;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.backend.service.system.BackendNoticeService;
import com.yq.travel.entity.domain.system.NoticeDO;
import com.yq.travel.entity.domain.system.UserDO;
import com.yq.travel.entity.dto.system.NoticeDTO;
import com.yq.travel.entity.dto.system.UserNoticeDTO;
import com.yq.travel.entity.query.system.NoticeQuery;
import com.yq.travel.entity.query.system.UserNoticeQuery;
import com.yq.travel.entity.query.system.UserQuery;
import com.yq.travel.framework.biz.enums.NoticePublishStatusEnum;
import com.yq.travel.framework.biz.enums.NoticeTargetEnum;
import com.yq.travel.framework.exception.BusinessException;
import com.yq.travel.service.system.NoticeService;
import com.yq.travel.service.system.UserNoticeService;
import com.yq.travel.service.system.UserService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BackendNoticeServiceImpl implements BackendNoticeService {

    private final NoticeService noticeService;

    private final UserNoticeService userNoticeService;

    private final UserService userService;

    private final UserOnlineService userOnlineService;

    private final WebSocketPublisher webSocketPublisher;

    private final NoticeDTODOConverterAssembler noticeDTODOConverterAssembler;

    /**
     * 发布通知公告
     *
     * @param id 通知公告ID
     * @return 是否发布成功
     */
    @Override
    @Transactional
    public boolean publishNotice(Long id) {
        NoticeQuery noticeQuery = new NoticeQuery();
        noticeQuery.setId(id);
        List<NoticeDO> noticeDOS = noticeService.queryList(noticeQuery);
        if (CollectionUtils.isEmpty(noticeDOS)) {
            throw new BusinessException("通知公告不存在");
        }
        NoticeDO notice = noticeDOS.get(0);
        if (NoticePublishStatusEnum.PUBLISHED.getValue().equals(notice.getPublishStatus())) {
            throw new BusinessException("通知公告已发布");
        }

        Integer targetType = notice.getTargetType();
        String targetUserIds = notice.getTargetUserIds();
        if (NoticeTargetEnum.SPECIFIED.getValue().equals(targetType)
                && StrUtil.isBlank(targetUserIds)) {
            throw new BusinessException("推送指定用户不能为空");
        }

        NoticeDTO noticeDTO = new NoticeDTO();
        noticeDTO.setId(notice.getId());
        noticeDTO.setPublishStatus(NoticePublishStatusEnum.PUBLISHED.getValue());
        noticeDTO.setPublisherId(SecurityUtils.getUserId());
        noticeDTO.setUpdateBy(SecurityUtils.getUserId());
        boolean publishResult = noticeService.updateById(noticeDTO).getIsSuccess();

        if (publishResult) {
            // 发布通知公告的同时，删除该通告之前的用户通知数据，因为可能是重新发布
            UserNoticeQuery userNoticeQuery = new UserNoticeQuery();
            userNoticeQuery.setNoticeId(id);
            userNoticeService.deleteByCondition(userNoticeQuery);

            // 添加新的用户通知数据
            List<Long> targetUserIdList = null;
            if (NoticeTargetEnum.SPECIFIED.getValue().equals(targetType)) {
                targetUserIdList = Arrays.stream(targetUserIds.split(",")).map(Long::parseLong).toList();
            }

            UserQuery userQuery = new UserQuery();
            userQuery.setIdList(NoticeTargetEnum.SPECIFIED.getValue().equals(targetType) ? targetUserIdList : null);
            List<UserDO> targetUserList = userService.queryList(userQuery);

            List<UserNoticeDTO> userNoticeList = targetUserList.stream().map(user -> {
                UserNoticeDTO userNotice = new UserNoticeDTO();
                userNotice.setNoticeId(id);
                userNotice.setUserId(user.getId());
                userNotice.setIsRead(0);
                return userNotice;
            }).toList();

            if (CollectionUtil.isNotEmpty(userNoticeList)) {
                userNoticeService.insertBatch(userNoticeList);
            }

            Set<String> receivers = targetUserList.stream().map(UserDO::getUsername).collect(Collectors.toSet());

            Set<String> allOnlineUsers = userOnlineService.getOnlineUsers().stream()
                    .map(UserOnlineService.UserOnlineDTO::getUsername)
                    .collect(Collectors.toSet());

            // 找出在线用户的通知接收者
            Set<String> onlineReceivers = new HashSet<>(CollectionUtil.intersection(receivers, allOnlineUsers));

            NoticeDTO noticeDto = new NoticeDTO();
            noticeDto.setId(id);
            noticeDto.setTitle(notice.getTitle());
            noticeDto.setType(notice.getType());
            noticeDto.setPublishTime(notice.getPublishTime());

            onlineReceivers.forEach(receiver -> webSocketPublisher.publishToUser(receiver, WebSocketTopics.USER_QUEUE_MESSAGE, noticeDto));
        }
        return publishResult;
    }

    /**
     * 撤回通知公告
     *
     * @param id 通知公告ID
     * @return 是否撤回成功
     */
    @Override
    @Transactional
    public boolean revokeNotice(Long id) {
        NoticeQuery  noticeQuery = new NoticeQuery();
        noticeQuery.setId(id);
        List<NoticeDO> noticeDOS = noticeService.queryList(noticeQuery);
        if (CollectionUtils.isEmpty(noticeDOS)) {
            throw new BusinessException("通知公告不存在");
        }
        NoticeDO notice =  noticeDOS.get(0);
        if (!NoticePublishStatusEnum.PUBLISHED.getValue().equals(notice.getPublishStatus())) {
            throw new BusinessException("通知公告未发布或已撤回");
        }

        NoticeDTO noticeDTO = noticeDTODOConverterAssembler.doToDTO(notice);
        noticeDTO.setPublishStatus(NoticePublishStatusEnum.REVoKED.getValue());
        noticeDTO.setUpdateBy(SecurityUtils.getUserId());

        boolean revokeResult =  noticeService.updateById(noticeDTO).getIsSuccess();

        if (revokeResult) {
            // 撤回通知公告的同时，需要删除通知公告对应的用户通知状态
            UserNoticeQuery  userNoticeQuery = new UserNoticeQuery();
            userNoticeQuery.setNoticeId(id);
            userNoticeService.deleteByCondition(userNoticeQuery);
        }
        return revokeResult;
    }


    /**
     * 删除通知公告
     *
     * @param ids 通知公告ID，多个以英文逗号(,)分割
     * @return {@link Boolean} 是否删除成功
     */
    @Override
    @Transactional
    public boolean deleteNotices(String ids) {
        if (StrUtil.isBlank(ids)) {
            throw new BusinessException("删除的通知公告数据为空");
        }

        // 逻辑删除
        List<Long> idList = Arrays.stream(ids.split(","))
                .map(Long::parseLong)
                .toList();
        NoticeQuery noticeQuery = new NoticeQuery();
        noticeQuery.setIdList(idList);
        boolean isRemoved = noticeService.deleteByCondition(noticeQuery).getIsSuccess();
        if (isRemoved) {
            // 删除通知公告的同时，需要删除通知公告对应的用户通知状态
            UserNoticeQuery userNoticeQuery = new UserNoticeQuery();
            userNoticeQuery.setNoticeIdList(idList);
            userNoticeService.deleteByCondition(userNoticeQuery);
        }
        return isRemoved;
    }

}
