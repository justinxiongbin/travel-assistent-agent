package com.yq.travel.backend.controller.operation;

import com.yq.travel.assembler.dovsvo.operation.MomentVODOConverterAssembler;
import com.yq.travel.assembler.dtovsquery.operation.MomentDTOQueryConverterAssembler;
import com.yq.travel.backend.common.annotation.Log;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.entity.domain.operation.MomentDO;
import com.yq.travel.entity.dto.operation.MomentDTO;
import com.yq.travel.entity.query.operation.MomentQuery;
import com.yq.travel.entity.vo.operation.MomentVO;
import com.yq.travel.framework.arch.contract.PageResult;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.framework.biz.enums.LogModuleEnum;
import com.yq.travel.service.operation.MomentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;

/**
 * 与心同行动态前端控制层
 *
 * @author xb
 * @since 2026-04-29
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@Tag(name = "10.与心同行动态")
@RequestMapping("/api/v1/moments")
public class MomentController {

    private final MomentService momentService;

    private final MomentDTOQueryConverterAssembler momentDTOQueryConverterAssembler;

    private final MomentVODOConverterAssembler momentVODOConverterAssembler;

    @Operation(summary = "与心同行动态分页列表")
    @GetMapping
    @PreAuthorize("@ss.hasPerm('operation:moment:list')")
    @Log(value = "与心同行动态分页列表", module = LogModuleEnum.OPERATION)
    public PageResult<MomentVO> page(MomentDTO momentDTO) {
        MomentQuery query = momentDTOQueryConverterAssembler.completeQuery(momentDTO);
        PagedResponse<MomentDO> pagedResponse = momentService.queryForPage(query);
        return PageResult.success(momentVODOConverterAssembler.completeVOList(pagedResponse.getData()), pagedResponse.getPage());
    }

    @Operation(summary = "新增与心同行动态")
    @PostMapping
    @PreAuthorize("@ss.hasPerm('operation:moment:create')")
    @Log(value = "新增与心同行动态", module = LogModuleEnum.OPERATION)
    public Result<?> save(@RequestBody @Valid MomentDTO momentDTO) {
        momentDTO.setCreateBy(SecurityUtils.getUserId());
        return Result.judge(momentService.insert(momentDTO).getIsSuccess());
    }

    @Operation(summary = "获取与心同行动态表单数据")
    @GetMapping("/{id}/form")
    public Result<MomentVO> getForm(@Parameter(description = "动态ID") @PathVariable("id") Long id) {
        MomentQuery momentQuery = new MomentQuery();
        momentQuery.setId(id);
        List<MomentDO> moments = momentService.queryList(momentQuery);
        if (CollectionUtils.isNotEmpty(moments)) {
            return Result.success(momentVODOConverterAssembler.completeVO(moments.get(0)));
        }
        return Result.failed("未查询到相关信息");
    }

    @Operation(summary = "修改与心同行动态")
    @PutMapping(value = "/{id}")
    @PreAuthorize("@ss.hasPerm('operation:moment:update')")
    @Log(value = "修改与心同行动态", module = LogModuleEnum.OPERATION)
    public Result<?> update(@Parameter(description = "动态ID") @PathVariable("id") Long id,
                            @RequestBody @Valid MomentDTO momentDTO) {
        momentDTO.setUpdateBy(SecurityUtils.getUserId());
        momentDTO.setId(id);
        return Result.judge(momentService.updateById(momentDTO).getIsSuccess());
    }

    @Operation(summary = "删除与心同行动态")
    @DeleteMapping("/{ids}")
    @PreAuthorize("@ss.hasPerm('operation:moment:delete')")
    @Log(value = "删除与心同行动态", module = LogModuleEnum.OPERATION)
    public Result<?> delete(@Parameter(description = "动态ID，多个以英文逗号(,)拼接") @PathVariable("ids") String ids) {
        List<Long> idList = Arrays.stream(ids.split(",")).map(Long::parseLong).toList();
        boolean allSuccess = true;
        for (Long id : idList) {
            MomentDTO momentDTO = new MomentDTO();
            momentDTO.setId(id);
            momentDTO.setUpdateBy(SecurityUtils.getUserId());
            if (!momentService.deleteById(momentDTO).getIsSuccess()) {
                allSuccess = false;
            }
        }
        return Result.judge(allSuccess);
    }

    @Operation(summary = "发布/下架动态")
    @PutMapping("/{id}/publish")
    @PreAuthorize("@ss.hasPerm('operation:moment:update')")
    @Log(value = "发布/下架动态", module = LogModuleEnum.OPERATION)
    public Result<?> publish(@Parameter(description = "动态ID") @PathVariable("id") Long id,
                             @Parameter(description = "1-发布，2-下架") @RequestParam Integer publishStatus) {
        return Result.judge(momentService.publish(id, publishStatus).getIsSuccess());
    }

    @Operation(summary = "置顶/取消置顶动态")
    @PutMapping("/{id}/top")
    @PreAuthorize("@ss.hasPerm('operation:moment:update')")
    @Log(value = "置顶/取消置顶动态", module = LogModuleEnum.OPERATION)
    public Result<?> toggleTop(@Parameter(description = "动态ID") @PathVariable("id") Long id,
                               @Parameter(description = "0-取消置顶，1-置顶") @RequestParam Integer isTop) {
        return Result.judge(momentService.toggleTop(id, isTop).getIsSuccess());
    }

}
