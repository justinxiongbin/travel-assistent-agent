package com.yq.travel.backend.controller.system;

import java.util.List;

import org.apache.commons.collections4.CollectionUtils;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.yq.travel.assembler.dovsvo.system.DistrictVODOConverterAssembler;
import com.yq.travel.assembler.dtovsquery.system.DistrictDTOQueryConverterAssembler;
import com.yq.travel.backend.common.annotation.Log;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.entity.domain.system.DistrictDO;
import com.yq.travel.entity.dto.system.DistrictDTO;
import com.yq.travel.entity.query.system.DistrictQuery;
import com.yq.travel.entity.vo.system.DistrictVO;
import com.yq.travel.framework.arch.contract.PageResult;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.framework.biz.enums.LogModuleEnum;
import com.yq.travel.service.system.DistrictService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 行政区域表 Controller
 */
@Slf4j
@Tag(name = "行政区域管理")
@RestController
@RequestMapping("/api/v1/districts")
@RequiredArgsConstructor
public class DistrictController {

    private final DistrictService districtService;
    private final DistrictDTOQueryConverterAssembler districtDTOQueryConverterAssembler;
    private final DistrictVODOConverterAssembler districtVODOConverterAssembler;

    @Operation(summary = "查询行政区域列表（不分页）")
    @GetMapping("/list")
    @Log(value = "查询行政区域列表", module = LogModuleEnum.SETTING)
    public Result<List<DistrictVO>> getList(DistrictDTO districtDTO) {
        DistrictQuery query = districtDTOQueryConverterAssembler.completeQuery(districtDTO);
        List<DistrictDO> list = districtService.queryList(query);
        return Result.success(districtVODOConverterAssembler.completeVOList(list));
    }

    @Operation(summary = "分页查询行政区域列表")
    @GetMapping
    @PreAuthorize("@ss.hasPerm('sys:district:list')")
    @Log(value = "行政区域分页列表", module = LogModuleEnum.SETTING)
    public PageResult<DistrictVO> page(DistrictDTO districtDTO) {
        DistrictQuery query = districtDTOQueryConverterAssembler.completeQuery(districtDTO);
        PagedResponse<DistrictDO> pagedResponse = districtService.queryForPage(query);
        return PageResult.success(
                districtVODOConverterAssembler.completeVOList(pagedResponse.getData()),
                pagedResponse.getPage()
        );
    }

    @Operation(summary = "获取行政区域表单数据")
    @GetMapping("/{id}/form")
    public Result<DistrictVO> getFormData(
            @Parameter(description = "行政区域ID") @PathVariable("id") Long id) {
        DistrictQuery query = new DistrictQuery();
        query.setId(id);
        List<DistrictDO> list = districtService.queryList(query);
        if (CollectionUtils.isNotEmpty(list)) {
            return Result.success(districtVODOConverterAssembler.completeVO(list.get(0)));
        }
        return Result.failed("未查询到相关信息");
    }

    @Operation(summary = "新增行政区域")
    @PostMapping
    @PreAuthorize("@ss.hasPerm('sys:district:create')")
    @Log(value = "新增行政区域", module = LogModuleEnum.SETTING)
    public Result<?> create(@RequestBody @Valid DistrictDTO districtDTO) {
        districtDTO.setCreateBy(SecurityUtils.getUserId());
        return Result.judge(districtService.insert(districtDTO).getIsSuccess());
    }

    @Operation(summary = "修改行政区域")
    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('sys:district:update')")
    @Log(value = "修改行政区域", module = LogModuleEnum.SETTING)
    public Result<?> update(
            @Valid @PathVariable("id") Long id,
            @RequestBody DistrictDTO districtDTO) {
        districtDTO.setId(id);
        districtDTO.setUpdateBy(SecurityUtils.getUserId());
        return Result.judge(districtService.updateById(districtDTO).getIsSuccess());
    }

    @Operation(summary = "批量删除行政区域")
    @DeleteMapping
    @PreAuthorize("@ss.hasPerm('sys:district:delete')")
    @Log(value = "批量删除行政区域", module = LogModuleEnum.SETTING)
    public Result<?> deleteByIds(@RequestBody List<Long> ids) {
        return Result.judge(districtService.deleteByIds(ids).getIsSuccess());
    }

}
