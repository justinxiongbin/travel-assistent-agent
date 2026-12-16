package com.yq.travel.backend.controller.system;

import com.yq.travel.assembler.dovsvo.system.ConfigVODOConverterAssembler;
import com.yq.travel.assembler.dtovsquery.system.ConfigDTOQueryConverterAssembler;
import com.yq.travel.backend.common.annotation.Log;
import com.yq.travel.framework.arch.contract.PageResult;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.entity.domain.system.ConfigDO;
import com.yq.travel.entity.dto.system.ConfigDTO;
import com.yq.travel.entity.query.system.ConfigQuery;
import com.yq.travel.entity.vo.system.ConfigVO;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.biz.enums.LogModuleEnum;
import com.yq.travel.service.system.ConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 系统配置前端控制层
 *
 * @author Theo
 * @since 2024-07-30 11:25
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@Tag(name = "08.系统配置")
@RequestMapping("/api/v1/configs")
public class ConfigController {

    private final ConfigService configService;

    private final ConfigDTOQueryConverterAssembler configDTOQueryConverterAssembler;

    private final ConfigVODOConverterAssembler configVODOConverterAssembler;

    @Operation(summary = "系统配置分页列表")
    @GetMapping
    @PreAuthorize("@ss.hasPerm('sys:config:list')")
    @Log(value = "系统配置分页列表", module = LogModuleEnum.SETTING)
    public PageResult<ConfigVO> page(@ParameterObject ConfigDTO configDTO) {
        ConfigQuery query = configDTOQueryConverterAssembler.completeQuery(configDTO);
        PagedResponse<ConfigDO> pagedResponse = configService.queryForPage(query);
        return PageResult.success(configVODOConverterAssembler.completeVOList(pagedResponse.getData()), pagedResponse.getPage());
    }

    @Operation(summary = "新增系统配置")
    @PostMapping
    @PreAuthorize("@ss.hasPerm('sys:config:create')")
    @Log(value = "新增系统配置", module = LogModuleEnum.SETTING)
    public Result<?> save(@RequestBody @Valid ConfigDTO configDTO) {
        configDTO.setCreateBy(SecurityUtils.getUserId());
        return Result.judge(configService.insert(configDTO).getIsSuccess());
    }

    @Operation(summary = "获取系统配置表单数据")
    @GetMapping("/{id}/form")
    public Result<ConfigVO> getConfigForm(@Parameter(description = "系统配置ID") @PathVariable("id") Long id) {
        ConfigQuery configQuery = new ConfigQuery();
        configQuery.setId(id);
        List<ConfigDO> configDOS = configService.queryList(configQuery);
        if (CollectionUtils.isNotEmpty(configDOS)) {
            return Result.success(configVODOConverterAssembler.completeVO(configDOS.get(0)));
        }
        return Result.failed("未查询到相关信息");
    }

    @Operation(summary = "刷新系统配置缓存")
    @PutMapping("/refresh")
    @PreAuthorize("@ss.hasPerm('sys:config:refresh')")
    @Log(value = "刷新系统配置缓存", module = LogModuleEnum.SETTING)
    public Result<ConfigVO> refreshCache() {
        return Result.judge(configService.refreshCache());
    }

    @Operation(summary = "修改系统配置")
    @PutMapping(value = "/{id}")
    @PreAuthorize("@ss.hasPerm('sys:config:update')")
    @Log(value = "修改系统配置", module = LogModuleEnum.SETTING)
    public Result<?> update(@Valid @PathVariable("id") Long id, @RequestBody ConfigDTO configDTO) {
        configDTO.setUpdateBy(SecurityUtils.getUserId());
        configDTO.setId(id);
        return Result.judge(configService.updateById(configDTO).getIsSuccess());
    }

    @Operation(summary = "删除系统配置")
    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('sys:config:delete')")
    @Log(value = "删除系统配置", module = LogModuleEnum.SETTING)
    public Result<?> delete(@PathVariable("id") Long id) {
        ConfigDTO configDTO = new ConfigDTO();
        configDTO.setId(id);
        configDTO.setUpdateBy(SecurityUtils.getUserId());
        return Result.judge(configService.deleteById(configDTO).getIsSuccess());
    }

}
