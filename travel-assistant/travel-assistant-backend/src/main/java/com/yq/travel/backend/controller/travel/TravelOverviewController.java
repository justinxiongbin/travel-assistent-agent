package com.yq.travel.backend.controller.travel;

import com.yq.travel.backend.common.annotation.SkipResponseLog;
import com.yq.travel.backend.service.travel.TravelOverviewService;
import com.yq.travel.entity.domain.travel.TravelConversationSummaryDO;
import com.yq.travel.entity.domain.travel.TravelTripSummaryDO;
import com.yq.travel.entity.domain.travel.TravelUserSummaryDO;
import com.yq.travel.entity.dto.travel.TravelStatusDTO;
import com.yq.travel.entity.query.travel.TravelOverviewQuery;
import com.yq.travel.framework.arch.contract.PageResult;
import com.yq.travel.framework.arch.contract.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "游客管理与脱敏统计")
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class TravelOverviewController {

    private final TravelOverviewService overviewService;

    /**
     * 分页查询注册账号资料，密码只返回是否已设置。
     *
     * @param curPage 当前页
     * @param pageSize 每页条数
     * @param id 可选游客编号
     * @param status 可选账号状态
     * @return 含用户名、昵称、头像和密码设置状态的账号摘要分页
     */
    @GetMapping("/travel-users")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:user:list')")
    @Operation(summary = "按游客编号和状态查看注册账号资料及密码设置状态")
    @SkipResponseLog
    public PageResult<TravelUserSummaryDO> listUsers(
            @RequestParam(name = "curPage", defaultValue = "1") int curPage,
            @RequestParam(name = "pageSize", defaultValue = "10") int pageSize,
            @RequestParam(name = "id", required = false) Long id,
            @RequestParam(name = "status", required = false) Integer status) {
        // 列表查询只投影可展示的资料和密码设置状态，不加载密码哈希。
        TravelOverviewQuery query = new TravelOverviewQuery(curPage, pageSize, id);
        query.setStatus(status);
        return PageResult.success(overviewService.listUsers(query));
    }

    /**
     * 启用或停用注册账号；停用时同步撤销该账号的有效会话。
     *
     * @param id 用户编号
     * @param form 目标启停状态
     * @return 不含用户资料的操作结果
     */
    @PutMapping("/travel-users/{id}/status")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:user:status')")
    @Operation(summary = "启用或停用游客账号")
    public Result<Void> updateUserStatus(@PathVariable("id") Long id, @RequestBody TravelStatusDTO form) {
        overviewService.updateUserStatus(id, form.requireStatus());
        return Result.success();
    }

    /**
     * 按会话编号、失败状态和 FAQ 命中情况查询会话摘要。
     *
     * @param curPage 当前页
     * @param pageSize 每页条数
     * @param id 可选会话编号
     * @param failureOnly 是否仅看存在回复失败的会话
     * @param faqMissOnly 是否仅看存在 FAQ 未命中的会话
     * @return 会话统计分页
     */
    @GetMapping("/travel-conversations")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:conversation:list')")
    @Operation(summary = "按会话查看回复状态、行程关联与 FAQ 匹配统计")
    public PageResult<TravelConversationSummaryDO> listConversations(
            @RequestParam(name = "curPage", defaultValue = "1") int curPage,
            @RequestParam(name = "pageSize", defaultValue = "10") int pageSize,
            @RequestParam(name = "id", required = false) Long id,
            @RequestParam(name = "failureOnly", defaultValue = "false") boolean failureOnly,
            @RequestParam(name = "faqMissOnly", defaultValue = "false") boolean faqMissOnly) {
        TravelOverviewQuery query = new TravelOverviewQuery(curPage, pageSize, id);
        query.setFailureOnly(failureOnly);
        query.setFaqMissOnly(faqMissOnly);
        return PageResult.success(overviewService.listConversations(query));
    }

    /**
     * 按行程编号与状态分页查询行程摘要。
     *
     * @param curPage 当前页
     * @param pageSize 每页条数
     * @param id 可选行程编号
     * @param tripStatus 行程状态筛选条件
     * @param pendingOnly 是否仅查询存在待核价费用的行程
     * @return 含活动与费用的行程摘要分页
     */
    @GetMapping("/travel-trips")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:trip:list')")
    @Operation(summary = "按行程状态查看人数、天数、活动及费用摘要")
    public PageResult<TravelTripSummaryDO> listTrips(
            @RequestParam(name = "curPage", defaultValue = "1") int curPage,
            @RequestParam(name = "pageSize", defaultValue = "10") int pageSize,
            @RequestParam(name = "id", required = false) Long id,
            @RequestParam(name = "tripStatus", required = false) String tripStatus,
            @RequestParam(name = "pendingOnly", defaultValue = "false") boolean pendingOnly) {
        TravelOverviewQuery query = new TravelOverviewQuery(curPage, pageSize, id);
        query.setTripStatus(tripStatus);
        query.setPendingOnly(pendingOnly);
        return PageResult.success(overviewService.listTrips(query));
    }

}
