package com.yq.travel.backend.controller.travel;

import com.yq.travel.framework.arch.contract.PageResult;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.assembler.dovsvo.travel.TravelSensitiveWordVODOConverterAssembler;
import com.yq.travel.assembler.dtovsquery.travel.TravelSensitiveWordDTOQueryConverterAssembler;
import com.yq.travel.entity.domain.travel.TravelSensitiveWordDO;
import com.yq.travel.entity.dto.travel.TravelSensitiveWordDTO;
import com.yq.travel.entity.query.travel.TravelSensitiveWordQuery;
import com.yq.travel.entity.vo.travel.TravelSensitiveWordVO;
import com.yq.travel.backend.service.travel.TravelSensitiveWordService;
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

@Tag(name = "TravelSensitiveWord 管理")
@RestController
@RequestMapping("/api/v1/admin/travel-sensitive-words")
@RequiredArgsConstructor
public class TravelSensitiveWordController {

    private final TravelSensitiveWordService travelSensitiveWordService;
    private final TravelSensitiveWordDTOQueryConverterAssembler travelSensitiveWordDTOQueryConverterAssembler;
    private final TravelSensitiveWordVODOConverterAssembler travelSensitiveWordVODOConverterAssembler;

    @Operation(summary = "分页列表")
    @GetMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:sensitive-word:list')")
    public PageResult<TravelSensitiveWordVO> getPage(TravelSensitiveWordDTO travelSensitiveWordDTO) {
        TravelSensitiveWordQuery travelSensitiveWordQuery = travelSensitiveWordDTOQueryConverterAssembler.completeQuery(travelSensitiveWordDTO);
        PagedResponse<TravelSensitiveWordDO> pagedResponse = travelSensitiveWordService.queryForPage(travelSensitiveWordQuery);
        return PageResult.success(travelSensitiveWordVODOConverterAssembler.completeVOList(pagedResponse.getData()), pagedResponse.getPage());
    }

    @Operation(summary = "获取表单数据")
    @GetMapping("/{id}/form")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:sensitive-word:list')")
    public Result<TravelSensitiveWordVO> getFormData(@PathVariable("id") Long id) {
        TravelSensitiveWordDO row = travelSensitiveWordService.queryById(id);
        return Result.success(travelSensitiveWordVODOConverterAssembler.completeVO(row));
    }

    @Operation(summary = "新增")
    @PostMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:sensitive-word:create')")
    public Result<String> create(@Valid @RequestBody TravelSensitiveWordDTO formData) {
        Response<Long> response = travelSensitiveWordService.insert(formData);
        if (response.getIsSuccess()) {
            return Result.success(Long.toString(response.getData()));
        }
        return Result.failed(response.getMessage());
    }

    @Operation(summary = "修改")
    @PutMapping("/{id}")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:sensitive-word:update')")
    public Result<Void> update(
            @PathVariable("id") Long id,
            @Valid @RequestBody TravelSensitiveWordDTO formData) {
        return Result.judge(travelSensitiveWordService.updateById(id, formData).getIsSuccess());
    }

    @Operation(summary = "批量删除")
    @DeleteMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:sensitive-word:delete')")
    public Result<Void> deleteByIds(@RequestBody List<Long> ids) {
        return Result.judge(travelSensitiveWordService.deleteByIds(ids).getIsSuccess());
    }

}
