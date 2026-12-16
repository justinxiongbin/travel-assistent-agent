package com.yq.travel.backend.service.travel;

import java.util.List;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.entity.domain.travel.TravelSensitiveWordDO;
import com.yq.travel.entity.dto.travel.TravelSensitiveWordDTO;
import com.yq.travel.entity.query.travel.TravelSensitiveWordQuery;

public interface TravelSensitiveWordService {

    TravelSensitiveWordDO queryById(Long id);

    List<TravelSensitiveWordDO> queryList(TravelSensitiveWordQuery travelSensitiveWordQuery);

    PagedResponse<TravelSensitiveWordDO> queryForPage(TravelSensitiveWordQuery travelSensitiveWordQuery);

    Response<Long> insert(TravelSensitiveWordDTO travelSensitiveWordDTO);

    Response<Void> updateById(Long id, TravelSensitiveWordDTO travelSensitiveWordDTO);

    Response<Void> deleteByIds(List<Long> ids);

}
