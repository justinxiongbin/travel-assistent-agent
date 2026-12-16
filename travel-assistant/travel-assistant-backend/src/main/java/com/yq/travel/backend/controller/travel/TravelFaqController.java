package com.yq.travel.backend.controller.travel;

import com.yq.travel.backend.service.travel.TravelFaqService;
import com.yq.travel.entity.dto.travel.TravelFaqDTO;
import com.yq.travel.entity.dto.travel.TravelStatusDTO;
import com.yq.travel.entity.query.travel.TravelIndexQuery;
import com.yq.travel.entity.vo.travel.TravelFaqVO;
import com.yq.travel.framework.arch.contract.PageResult;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.arch.contract.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "标准问答管理")
@RestController
@RequestMapping("/api/v1/admin/travel-faqs")
@RequiredArgsConstructor
public class TravelFaqController {

    private final TravelFaqService faqService;

    @Operation(summary = "标准问答分页")
    @GetMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:faq:list')")
    public PageResult<TravelFaqVO> getPage(TravelIndexQuery query) {
        return PageResult.success(faqService.queryForPage(query));
    }

    @Operation(summary = "标准问答详情")
    @GetMapping("/{id}/form")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:faq:list')")
    public Result<TravelFaqVO> getFormData(@PathVariable("id") Long id) {
        return Result.success(faqService.queryById(id));
    }

    @Operation(summary = "新增标准问答及相似问法")
    @PostMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:faq:create')")
    public Result<String> create(@Valid @RequestBody TravelFaqDTO form) {
        Response<Long> response = faqService.insert(form);
        return Result.success(response.getData().toString());
    }

    @Operation(summary = "整体更新标准问答及相似问法")
    @PutMapping("/{id}")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:faq:update')")
    public Result<Void> update(@PathVariable("id") Long id, @Valid @RequestBody TravelFaqDTO form) {
        return Result.judge(faqService.updateById(id, form).getIsSuccess());
    }

    @Operation(summary = "启停标准问答")
    @PutMapping("/{id}/status")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:faq:status')")
    public Result<Void> changeStatus(@PathVariable("id") Long id, @RequestBody TravelStatusDTO form) {
        return Result.judge(faqService.changeStatus(id, form.requireStatus()).getIsSuccess());
    }

    @Operation(summary = "提交标准问答索引重建请求")
    @PostMapping("/{id}/reindex")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:faq:reindex')")
    public Result<Void> reindex(@PathVariable("id") Long id) {
        return Result.judge(faqService.reindex(id).getIsSuccess());
    }

    @Operation(summary = "批量删除标准问答")
    @DeleteMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:faq:delete')")
    public Result<Void> deleteByIds(@RequestBody List<Long> ids) {
        return Result.judge(faqService.deleteByIds(ids).getIsSuccess());
    }
}
