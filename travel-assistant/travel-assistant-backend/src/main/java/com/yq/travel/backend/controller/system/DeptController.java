package com.yq.travel.backend.controller.system;

import com.yq.travel.assembler.dovsvo.system.DeptVODOConverterAssembler;
import com.yq.travel.assembler.dtovsquery.system.DeptDTOQueryConverterAssembler;
import com.yq.travel.backend.common.annotation.Log;
import com.yq.travel.backend.common.annotation.RepeatSubmit;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.entity.domain.system.DeptDO;
import com.yq.travel.entity.dto.system.DeptDTO;
import com.yq.travel.entity.query.system.DeptQuery;
import com.yq.travel.entity.vo.system.DeptVO;
import com.yq.travel.framework.arch.contract.BaseQuery;
import com.yq.travel.framework.biz.enums.LogModuleEnum;
import com.yq.travel.framework.biz.enums.StatusEnum;
import com.yq.travel.framework.biz.model.Option;
import com.yq.travel.service.system.DeptService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 部门控制器
 *
 * @author Ray.Hao
 * @since 2020/11/6
 */
@Tag(name = "05.部门接口")
@RestController
@RequestMapping("/api/v1/depts")
@RequiredArgsConstructor
public class DeptController {

    private final DeptService deptService;

    private final DeptVODOConverterAssembler deptVODOConverterAssembler;

    private final DeptDTOQueryConverterAssembler deptDTOQueryConverterAssembler;

    @Operation(summary = "部门列表")
    @GetMapping
    @Log(value = "部门列表", module = LogModuleEnum.DEPT)
    public Result<List<DeptVO>> getDeptList(DeptDTO queryParams) {
        DeptQuery deptQuery = deptDTOQueryConverterAssembler.completeQuery(queryParams);
        deptQuery.orderBy("sort", BaseQuery.OrderType.Asc);
        if (!SecurityUtils.isRoot()) {
        }
        List<DeptVO> list = deptService.getDeptList(deptQuery);
        return Result.success(list);
    }

    @Operation(summary = "部门下拉列表")
    @GetMapping("/options")
    public Result<List<Option<Long>>> getDeptOptions() {
        DeptQuery deptQuery = new DeptQuery();
        deptQuery.setStatus(StatusEnum.ENABLE.getValue());
        deptQuery.orderBy("sort", BaseQuery.OrderType.Asc);
        List<Option<Long>> list = deptService.listDeptOptions(deptQuery);
        return Result.success(list);
    }

    @Operation(summary = "新增部门")
    @PostMapping
    @PreAuthorize("@ss.hasPerm('sys:dept:create')")
    @RepeatSubmit
    public Result<?> saveDept(@Valid @RequestBody DeptDTO formData) {
        if (!SecurityUtils.isRoot()) {
        }
        formData.setCreateBy(SecurityUtils.getUserId());
        Long id = deptService.saveDept(formData);
        return Result.success(id);
    }

    @Operation(summary = "获取部门表单数据")
    @GetMapping("/{deptId}/form")
    public Result<DeptVO> getDeptForm(@Parameter(description = "部门ID") @PathVariable("deptId") Long deptId) {
        DeptDO deptDO = deptService.queryById(deptId);
        if (deptDO == null) {
            return Result.failed("获取部门表单失败");
        }
        if (!SecurityUtils.isRoot()) {
        }
        return Result.success(deptVODOConverterAssembler.completeVO(deptDO));
    }

    @Operation(summary = "修改部门")
    @PutMapping(value = "/{deptId}")
    @PreAuthorize("@ss.hasPerm('sys:dept:update')")
    public Result<?> updateDept(
            @PathVariable("deptId") Long deptId,
            @Valid @RequestBody DeptDTO deptDTO) {
        DeptDO existDept = deptService.queryById(deptId);
        if (existDept == null) {
            return Result.failed("部门不存在");
        }
        if (!SecurityUtils.isRoot()) {
        }
        deptDTO.setId(deptId);
        deptDTO.setUpdateBy(SecurityUtils.getUserId());
        deptId = deptService.updateDept(deptDTO);
        return Result.success(deptId);
    }

    @Operation(summary = "删除部门")
    @DeleteMapping("/{ids}")
    @PreAuthorize("@ss.hasPerm('sys:dept:delete')")
    public Result<?> deleteDepartments(
            @Parameter(description = "部门ID，多个以英文逗号(,)分割") @PathVariable("ids") String ids) {
        boolean result = deptService.deleteByIds(ids, SecurityUtils.getUserId());
        return Result.judge(result);
    }

}
