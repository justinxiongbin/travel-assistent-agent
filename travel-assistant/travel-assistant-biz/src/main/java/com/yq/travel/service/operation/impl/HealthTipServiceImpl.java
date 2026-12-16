package com.yq.travel.service.operation.impl;

import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.assembler.dovsdto.operation.HealthTipDTODOConverterAssembler;
import com.yq.travel.dao.operation.HealthTipDAO;
import com.yq.travel.entity.dto.operation.HealthTipDTO;
import com.yq.travel.entity.domain.operation.HealthTipDO;
import com.yq.travel.entity.query.operation.HealthTipQuery;
import com.yq.travel.service.operation.HealthTipService;
import org.apache.commons.collections4.CollectionUtils;

@Service
@RequiredArgsConstructor
public class HealthTipServiceImpl implements HealthTipService {

	private final HealthTipDAO healthTipDAO;

	private final HealthTipDTODOConverterAssembler healthTipDTODOConverterAssembler;

	@Override
	public HealthTipDO queryById(Long id) {
		HealthTipQuery healthTipQuery = new HealthTipQuery();
		healthTipQuery.setId(id);
		List<HealthTipDO> healthTipDOS = queryList(healthTipQuery);
		if (CollectionUtils.isNotEmpty(healthTipDOS)) {
			return healthTipDOS.get(0);
		}
		return null;
	}

	@Override
	public List<HealthTipDO> queryList(HealthTipQuery healthTipQuery) {
		return healthTipDAO.queryList(healthTipQuery);
	}

	@Override
	public PagedResponse<HealthTipDO> queryForPage(HealthTipQuery healthTipQuery) {
		int total = healthTipDAO.queryCount(healthTipQuery);
		List<HealthTipDO> doList = healthTipDAO.queryForPage(healthTipQuery);
		return PagedResponse.writeSuccess(doList, new Pagination(total, healthTipQuery));
	}

	@Override
	public Response<?> insert(HealthTipDTO healthTipDTO) {
		HealthTipDO healthTipDO = healthTipDTODOConverterAssembler.dtoToDO(healthTipDTO);
		if (healthTipDAO.insert(healthTipDO) > 0) {
			return Response.writeSuccess("新增成功");
		}
		return Response.writeError("新增失败");
	}

	@Override
	public Response<?> updateById(HealthTipDTO healthTipDTO) {
		HealthTipDO healthTipDO = healthTipDTODOConverterAssembler.dtoToDO(healthTipDTO);
		if (healthTipDAO.updateById(healthTipDO) > 0) {
			return Response.writeSuccess("修改成功");
		}
		return Response.writeError("修改失败");
	}

	@Override
	public Response<?> deleteById(HealthTipDTO healthTipDTO) {
		HealthTipDO healthTipDO = healthTipDTODOConverterAssembler.dtoToDO(healthTipDTO);
		if (healthTipDAO.deleteById(healthTipDO) > 0) {
			return Response.writeSuccess("删除成功");
		}
		return Response.writeError("删除失败");
	}

}
