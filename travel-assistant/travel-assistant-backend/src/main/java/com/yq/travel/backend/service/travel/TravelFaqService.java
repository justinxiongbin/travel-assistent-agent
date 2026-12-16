package com.yq.travel.backend.service.travel;

import com.yq.travel.entity.dto.travel.TravelFaqDTO;
import com.yq.travel.entity.query.travel.TravelIndexQuery;
import com.yq.travel.entity.vo.travel.TravelFaqVO;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;

import java.util.List;

public interface TravelFaqService {

    PagedResponse<TravelFaqVO> queryForPage(TravelIndexQuery query);

    TravelFaqVO queryById(Long id);

    Response<Long> insert(TravelFaqDTO form);

    Response<Void> updateById(Long id, TravelFaqDTO form);

    Response<Void> changeStatus(Long id, int status);

    Response<Void> reindex(Long id);

    Response<Void> deleteByIds(List<Long> ids);
}
