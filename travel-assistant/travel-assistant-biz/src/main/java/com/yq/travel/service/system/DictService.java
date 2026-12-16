package com.yq.travel.service.system;

import java.util.List;

import org.springframework.transaction.annotation.Transactional;

import com.yq.travel.entity.domain.system.DictDO;
import com.yq.travel.entity.dto.system.DictDTO;
import com.yq.travel.entity.query.system.DictQuery;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;

public interface DictService {

    @Transactional
    boolean updateDict(DictDTO dictForm);

    @Transactional
	void deleteDictByIds(List<Long> ids);

	List<String> getDictCodesByIds(List<Long> ids);

	DictDO queryById(Long id);

	List<DictDO> queryList(DictQuery dictQuery);

	PagedResponse<DictDO> queryForPage(DictQuery dictQuery);

	Response<?> insert(DictDTO dictDTO);

	Response<?> updateById(DictDTO dictDTO);

	Response<?> deleteById(Long id);
	
}
