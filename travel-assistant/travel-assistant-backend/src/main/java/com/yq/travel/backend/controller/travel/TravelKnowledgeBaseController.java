package com.yq.travel.backend.controller.travel;

import com.yq.travel.framework.arch.contract.PageResult;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.assembler.dovsvo.travel.TravelKnowledgeBaseVODOConverterAssembler;
import com.yq.travel.assembler.dtovsquery.travel.TravelKnowledgeBaseDTOQueryConverterAssembler;
import com.yq.travel.entity.domain.travel.TravelKnowledgeBaseDO;
import com.yq.travel.entity.dto.travel.TravelKnowledgeBaseDTO;
import com.yq.travel.entity.query.travel.TravelKnowledgeBaseQuery;
import com.yq.travel.entity.vo.travel.TravelKnowledgeBaseVO;
import com.yq.travel.backend.service.travel.TravelKnowledgeBaseService;
import com.yq.travel.backend.service.travel.TravelDemandType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.validation.Validator;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.InitBinder;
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

@Tag(name = "TravelKnowledgeBase 管理")
@RestController
@RequestMapping("/api/v1/admin/travel-knowledge-bases")
@RequiredArgsConstructor
public class TravelKnowledgeBaseController {

    private final TravelKnowledgeBaseService travelKnowledgeBaseService;
    private final TravelKnowledgeBaseDTOQueryConverterAssembler travelKnowledgeBaseDTOQueryConverterAssembler;
    private final TravelKnowledgeBaseVODOConverterAssembler travelKnowledgeBaseVODOConverterAssembler;

    @InitBinder
    void validateForm(WebDataBinder binder, HttpServletRequest request) {
        boolean creating = "POST".equals(request.getMethod());
        if (!(binder.getTarget() instanceof TravelKnowledgeBaseDTO)
                || (!creating && !"PUT".equals(request.getMethod()))) return;
        binder.addValidators(Validator.forType(TravelKnowledgeBaseDTO.class, (form, errors) -> {
            Long city = form.getDistrictId();
            if (city == null ? creating : city <= 0) {
                errors.rejectValue("districtId", "invalid", "请选择城市");
            }
            String name = form.getName();
            if ((creating || name != null) && !TravelDemandType.supports(name)) {
                errors.rejectValue("name", "invalid", "请选择六种旅游需求类型之一");
            }
        }));
    }

    @Operation(summary = "分页列表")
    @GetMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:knowledge-base:list')")
    public PageResult<TravelKnowledgeBaseVO> getPage(TravelKnowledgeBaseDTO travelKnowledgeBaseDTO) {
        TravelKnowledgeBaseQuery travelKnowledgeBaseQuery = travelKnowledgeBaseDTOQueryConverterAssembler.completeQuery(travelKnowledgeBaseDTO);
        PagedResponse<TravelKnowledgeBaseDO> pagedResponse = travelKnowledgeBaseService.queryForPage(travelKnowledgeBaseQuery);
        return PageResult.success(travelKnowledgeBaseVODOConverterAssembler.completeVOList(pagedResponse.getData()), pagedResponse.getPage());
    }

    @Operation(summary = "获取表单数据")
    @GetMapping("/{id}/form")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:knowledge-base:list')")
    public Result<TravelKnowledgeBaseVO> getFormData(@PathVariable("id") Long id) {
        TravelKnowledgeBaseDO row = travelKnowledgeBaseService.queryById(id);
        return Result.success(travelKnowledgeBaseVODOConverterAssembler.completeVO(row));
    }

    @Operation(summary = "新增")
    @PostMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:knowledge-base:create')")
    public Result<String> create(@Valid @RequestBody TravelKnowledgeBaseDTO formData) {
        Response<Long> response = travelKnowledgeBaseService.insert(formData);
        if (response.getIsSuccess()) {
            return Result.success(Long.toString(response.getData()));
        }
        return Result.failed(response.getMessage());
    }

    @Operation(summary = "修改")
    @PutMapping("/{id}")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:knowledge-base:update')")
    public Result<Void> update(
            @PathVariable("id") Long id,
            @Valid @RequestBody TravelKnowledgeBaseDTO formData) {
        return Result.judge(travelKnowledgeBaseService.updateById(id, formData).getIsSuccess());
    }

    @Operation(summary = "批量删除")
    @DeleteMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:knowledge-base:delete')")
    public Result<Void> deleteByIds(@RequestBody List<Long> ids) {
        return Result.judge(travelKnowledgeBaseService.deleteByIds(ids).getIsSuccess());
    }

}
