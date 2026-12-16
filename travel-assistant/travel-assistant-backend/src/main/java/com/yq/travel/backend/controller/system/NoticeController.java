package com.yq.travel.backend.controller.system;

import cn.hutool.core.collection.CollectionUtil;
import com.yq.travel.assembler.dovsvo.system.MyUserNoticePageVODOConverterAssembler;
import com.yq.travel.assembler.dovsvo.system.NoticeVODOConverterAssembler;
import com.yq.travel.assembler.dtovsquery.system.NoticeDTOQueryConverterAssembler;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.backend.service.system.BackendNoticeService;
import com.yq.travel.entity.domain.system.MyUserNoticePageDO;
import com.yq.travel.entity.domain.system.NoticeDO;
import com.yq.travel.entity.dto.system.NoticeDTO;
import com.yq.travel.entity.dto.system.UserNoticeDTO;
import com.yq.travel.entity.query.system.MyUserNoticePageQuery;
import com.yq.travel.entity.query.system.NoticeQuery;
import com.yq.travel.entity.query.system.UserNoticeQuery;
import com.yq.travel.entity.vo.system.MyUserNoticePageVO;
import com.yq.travel.entity.vo.system.NoticeVO;
import com.yq.travel.framework.arch.contract.BaseQuery;
import com.yq.travel.framework.arch.contract.PageResult;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.framework.biz.enums.NoticeTargetEnum;
import com.yq.travel.framework.exception.BusinessException;
import com.yq.travel.service.system.NoticeService;
import com.yq.travel.service.system.UserNoticeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 通知公告前端控制层
 *
 * @author youlaitech
 * @since 2024-08-27 10:31
 */
@Tag(name = "09.通知公告")
@RestController
@RequestMapping("/api/v1/notices")
@RequiredArgsConstructor
public class NoticeController {

    private final NoticeService noticeService;

    private final UserNoticeService userNoticeService;

    private final NoticeDTOQueryConverterAssembler noticeDTOQueryConverterAssembler;

    private final NoticeVODOConverterAssembler noticeVODOConverterAssembler;

    private final BackendNoticeService backendNoticeService;

    private final MyUserNoticePageVODOConverterAssembler myUserNoticePageVODOConverterAssembler;

    @Operation(summary = "通知公告分页列表")
    @GetMapping
    @PreAuthorize("@ss.hasPerm('sys:notice:list')")
    public PageResult<NoticeVO> getNoticePage(NoticeDTO noticeDTO) {
        NoticeQuery noticeQuery = new NoticeQuery();
        noticeQuery.setTitle(noticeDTO.getTitle());
        noticeQuery.setPublishStatus(noticeDTO.getPublishStatus());
        noticeQuery.setCurPage(noticeDTO.getCurPage());
        noticeQuery.setPageSize(noticeDTO.getPageSize());
        noticeQuery.orderBy("create_at", BaseQuery.OrderType.Desc);
        PagedResponse<NoticeDO> pagedResponse = noticeService.queryForPage(noticeQuery);
        return PageResult.success(noticeVODOConverterAssembler.completeVOList(pagedResponse.getData()), pagedResponse.getPage());
    }

    @Operation(summary = "新增通知公告")
    @PostMapping
    @PreAuthorize("@ss.hasPerm('sys:notice:create')")
    public Result<?> saveNotice(@RequestBody @Valid NoticeDTO formData) {
        if (NoticeTargetEnum.SPECIFIED.getValue().equals(formData.getTargetType())) {
            List<String> targetUserIdList = formData.getTargetUserIds();
            if (CollectionUtil.isEmpty(targetUserIdList)) {
                throw new BusinessException("推送指定用户不能为空");
            }
        }
        formData.setCreateBy(SecurityUtils.getUserId());
        formData.setPublisherId(SecurityUtils.getUserId());
        boolean result = noticeService.insert(formData).getIsSuccess();
        return Result.judge(result);
    }

    @Operation(summary = "获取通知公告表单数据")
    @GetMapping("/{id}/form")
    @PreAuthorize("@ss.hasPerm('sys:notice:update')")
    public Result<NoticeVO> getNoticeForm(
            @Parameter(description = "通知公告ID") @PathVariable("id") Long id) {
        NoticeQuery noticeQuery = new NoticeQuery();
        noticeQuery.setId(id);
        List<NoticeDO> noticeDOS = noticeService.queryList(noticeQuery);
        if (CollectionUtil.isNotEmpty(noticeDOS)) {
            return Result.success(noticeVODOConverterAssembler.completeVO(noticeDOS.get(0)));
        }
        return Result.failed("为查询到相关信息");
    }

    @Operation(summary = "阅读获取通知公告详情")
    @GetMapping("/{id}/detail")
    public Result<NoticeVO> getNoticeDetail(
            @Parameter(description = "通知公告ID") @PathVariable("id") Long id) {
        NoticeQuery noticeQuery = new NoticeQuery();
        noticeQuery.setId(id);
        List<NoticeDO> noticeDOS = noticeService.queryList(noticeQuery);
        // 更新用户通知公告的阅读状态
        Long userId = SecurityUtils.getUserId();
        UserNoticeQuery userNoticeQuery = new UserNoticeQuery();
        userNoticeQuery.setUserId(userId);
        userNoticeQuery.setIsRead(1);
        userNoticeQuery.setUpdateBy(userId);
        userNoticeService.updateByRead(userNoticeQuery);
        if (CollectionUtil.isNotEmpty(noticeDOS)) {
            NoticeVO detailVo = noticeVODOConverterAssembler.completeVO(noticeDOS.get(0));
            return Result.success(detailVo);
        }
        return Result.failed("查询失败");
    }

    @Operation(summary = "修改通知公告")
    @PutMapping(value = "/{id}")
    @PreAuthorize("@ss.hasPerm('sys:notice:update')")
    public Result<Void> updateNotice(
            @Parameter(description = "通知公告ID") @PathVariable("id") Long id,
            @RequestBody @Validated NoticeDTO formData) {
        formData.setId(id);
        formData.setUpdateBy(SecurityUtils.getUserId());
        boolean result = noticeService.updateById(formData).getIsSuccess();
        return Result.judge(result);
    }

    @Operation(summary = "发布通知公告")
    @PutMapping("/{id}/publish")
    @PreAuthorize("@ss.hasPerm('sys:notice:publish')")
    public Result<Void> publishNotice(
            @Parameter(description = "通知公告ID") @PathVariable("id") Long id
    ) {
        boolean result = backendNoticeService.publishNotice(id);
        return Result.judge(result);
    }

    @Operation(summary = "撤回通知公告")
    @PutMapping("/{id}/revoke")
    @PreAuthorize("@ss.hasPerm('sys:notice:revoke')")
    public Result<Void> revokeNotice(
            @Parameter(description = "通知公告ID") @PathVariable("id") Long id
    ) {
        boolean result = backendNoticeService.revokeNotice(id);
        return Result.judge(result);
    }

    @Operation(summary = "删除通知公告")
    @DeleteMapping("/{ids}")
    @PreAuthorize("@ss.hasPerm('sys:notice:delete')")
    public Result<Void> deleteNotices(
            @Parameter(description = "通知公告ID，多个以英文逗号(,)分割") @PathVariable("ids") String ids
    ) {
        boolean result = backendNoticeService.deleteNotices(ids);
        return Result.judge(result);
    }

    @Operation(summary = "全部已读")
    @PutMapping("/read-all")
    public Result<Void> readAll() {
        Long userId = SecurityUtils.getUserId();
        UserNoticeQuery userNoticeQuery = new UserNoticeQuery();
        userNoticeQuery.setUserId(userId);
        userNoticeQuery.setIsRead(1);
        userNoticeQuery.setUpdateBy(userId);
        userNoticeService.updateByRead(userNoticeQuery);
        return Result.success();
    }

    @Operation(summary = "获取我的通知公告分页列表")
    @GetMapping("/my")
    public PageResult<MyUserNoticePageVO> getMyNoticePage(UserNoticeDTO queryParams) {
        MyUserNoticePageQuery query = new MyUserNoticePageQuery();
        Long userId = SecurityUtils.getUserId();
        query.setUserId(userId);
        query.setTitle(queryParams.getTitle());
        query.setIsRead(queryParams.getIsRead());
        query.setCurPage(queryParams.getCurPage());
        query.setPageSize(queryParams.getPageSize());
        PagedResponse<MyUserNoticePageDO> pagedResponse = userNoticeService.getMyNoticePage(query);
        return PageResult.success(myUserNoticePageVODOConverterAssembler.completeVOList(pagedResponse.getData()), pagedResponse.getPage());
    }
}
