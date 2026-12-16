package com.yq.travel.service.operation;

import java.util.List;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.entity.query.operation.HealthTipQuery;
import com.yq.travel.entity.domain.operation.HealthTipDO;
import com.yq.travel.entity.dto.operation.HealthTipDTO;

public interface HealthTipService {

	HealthTipDO queryById(Long id);

	List<HealthTipDO> queryList(HealthTipQuery healthTipQuery);

	PagedResponse<HealthTipDO> queryForPage(HealthTipQuery healthTipQuery);

	Response<?> insert(HealthTipDTO healthTipDTO);

	Response<?> updateById(HealthTipDTO healthTipDTO);

	Response<?> deleteById(HealthTipDTO healthTipDTO);

}
