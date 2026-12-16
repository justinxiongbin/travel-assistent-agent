package com.yq.travel.service.system;

import java.util.List;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.entity.query.system.DictItemQuery;
import com.yq.travel.entity.domain.system.DictItemDO;
import com.yq.travel.entity.dto.system.DictItemDTO;

public interface DictItemService {

	DictItemDO queryById(Long id);

	List<DictItemDO> queryList(DictItemQuery dictItemQuery);

	PagedResponse<DictItemDO> queryForPage(DictItemQuery dictItemQuery);

	Response<?> insert(DictItemDTO dictItemDTO);

	Response<?> updateById(DictItemDTO dictItemDTO);

	Response<?>   updateByIds(DictItemQuery dictItemQuery);

	Response<?> deleteById(Long id);

	Response<?> deleteByCondition(DictItemQuery dictItemQuery);

}
