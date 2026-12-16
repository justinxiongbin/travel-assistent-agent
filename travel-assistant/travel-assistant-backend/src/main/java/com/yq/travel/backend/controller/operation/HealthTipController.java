package com.yq.travel.backend.controller.operation;

import cn.hutool.core.collection.CollectionUtil;
import com.yq.travel.assembler.dovsvo.operation.HealthTipVODOConverterAssembler;
import com.yq.travel.assembler.dtovsquery.operation.HealthTipDTOQueryConverterAssembler;
import com.yq.travel.backend.common.annotation.Log;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.entity.domain.operation.HealthTipDO;
import com.yq.travel.entity.dto.operation.HealthTipDTO;
import com.yq.travel.entity.query.operation.HealthTipQuery;
import com.yq.travel.entity.vo.operation.HealthTipVO;
import com.yq.travel.framework.arch.contract.BaseQuery;
import com.yq.travel.framework.arch.contract.PageResult;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.framework.biz.enums.LogModuleEnum;
import com.yq.travel.service.operation.HealthTipService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;

/**
 * 康养小贴士前端控制层
 *
 * @author Theo
 * @since 2026-04-29
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@Tag(name = "10.康养小贴士")
@RequestMapping("/api/v1/health-tips")
public class HealthTipController {

	private final HealthTipService healthTipService;

	private final HealthTipDTOQueryConverterAssembler healthTipDTOQueryConverterAssembler;

	private final HealthTipVODOConverterAssembler healthTipVODOConverterAssembler;

	@Operation(summary = "康养小贴士分页列表")
	@GetMapping
	@PreAuthorize("@ss.hasPerm('operation:healthtip:list')")
	@Log(value = "康养小贴士分页列表", module = LogModuleEnum.OPERATION)
	public PageResult<HealthTipVO> page(@ParameterObject HealthTipDTO healthTipDTO) {
		HealthTipQuery query = healthTipDTOQueryConverterAssembler.completeQuery(healthTipDTO);
		query.orderBy("create_at", BaseQuery.OrderType.Desc);
		PagedResponse<HealthTipDO> pagedResponse = healthTipService.queryForPage(query);
		return PageResult.success(healthTipVODOConverterAssembler.completeVOList(pagedResponse.getData()), pagedResponse.getPage());
	}

	@Operation(summary = "新增康养小贴士")
	@PostMapping
	@PreAuthorize("@ss.hasPerm('operation:healthtip:create')")
	@Log(value = "新增康养小贴士", module = LogModuleEnum.OPERATION)
	public Result<?> save(@RequestBody @Valid HealthTipDTO healthTipDTO) {
		healthTipDTO.setCreateBy(SecurityUtils.getUserId());
		return Result.judge(healthTipService.insert(healthTipDTO).getIsSuccess());
	}

	@Operation(summary = "获取康养小贴士表单数据")
	@GetMapping("/{id}/form")
	public Result<HealthTipVO> getHealthTipForm(@Parameter(description = "康养小贴士ID") @PathVariable("id") Long id) {
		HealthTipQuery healthTipQuery = new HealthTipQuery();
		healthTipQuery.setId(id);
		List<HealthTipDO> healthTipDOS = healthTipService.queryList(healthTipQuery);
		if (CollectionUtil.isNotEmpty(healthTipDOS)) {
			return Result.success(healthTipVODOConverterAssembler.completeVO(healthTipDOS.get(0)));
		}
		return Result.failed("未查询到相关信息");
	}

	@Operation(summary = "修改康养小贴士")
	@PutMapping(value = "/{id}")
	@PreAuthorize("@ss.hasPerm('operation:healthtip:update')")
	@Log(value = "修改康养小贴士", module = LogModuleEnum.OPERATION)
	public Result<?> update(@Valid @PathVariable("id") Long id, @RequestBody HealthTipDTO healthTipDTO) {
		healthTipDTO.setUpdateBy(SecurityUtils.getUserId());
		healthTipDTO.setId(id);
		return Result.judge(healthTipService.updateById(healthTipDTO).getIsSuccess());
	}

	@Operation(summary = "批量删除康养小贴士")
	@DeleteMapping("/{ids}")
	@PreAuthorize("@ss.hasPerm('operation:healthtip:delete')")
	@Log(value = "批量删除康养小贴士", module = LogModuleEnum.OPERATION)
	public Result<?> delete(@Parameter(description = "康养小贴士ID，多个以英文逗号(,)分割") @PathVariable("ids") String ids) {
		List<Long> idList = Arrays.stream(ids.split(","))
				.map(String::trim)
				.filter(s -> !s.isEmpty())
				.map(Long::valueOf)
				.toList();
		for (Long id : idList) {
			HealthTipDTO healthTipDTO = new HealthTipDTO();
			healthTipDTO.setId(id);
			healthTipDTO.setUpdateBy(SecurityUtils.getUserId());
			healthTipService.deleteById(healthTipDTO);
		}
		return Result.success();
	}

	@Operation(summary = "发布/下架康养小贴士")
	@PutMapping("/{id}/publish")
	@PreAuthorize("@ss.hasPerm('operation:healthtip:update')")
	@Log(value = "发布/下架康养小贴士", module = LogModuleEnum.OPERATION)
	public Result<?> updatePublishStatus(
			@Parameter(description = "康养小贴士ID") @PathVariable("id") Long id,
			@Parameter(description = "发布状态：1-发布，2-下架") @RequestParam("publishStatus") Integer publishStatus) {
		HealthTipDTO healthTipDTO = new HealthTipDTO();
		healthTipDTO.setId(id);
		healthTipDTO.setPublishStatus(publishStatus);
		healthTipDTO.setUpdateBy(SecurityUtils.getUserId());
		return Result.judge(healthTipService.updateById(healthTipDTO).getIsSuccess());
	}

}
