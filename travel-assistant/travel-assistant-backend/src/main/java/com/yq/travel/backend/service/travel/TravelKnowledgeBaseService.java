package com.yq.travel.backend.service.travel;

import java.util.List;

import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.entity.domain.travel.TravelKnowledgeBaseDO;
import com.yq.travel.entity.dto.travel.TravelKnowledgeBaseDTO;
import com.yq.travel.entity.query.travel.TravelKnowledgeBaseQuery;

public interface TravelKnowledgeBaseService {

    TravelKnowledgeBaseDO queryById(Long id);

    List<TravelKnowledgeBaseDO> queryList(TravelKnowledgeBaseQuery travelKnowledgeBaseQuery);

    PagedResponse<TravelKnowledgeBaseDO> queryForPage(TravelKnowledgeBaseQuery travelKnowledgeBaseQuery);

    Response<Long> insert(TravelKnowledgeBaseDTO travelKnowledgeBaseDTO);

    Response<Void> updateById(Long id, TravelKnowledgeBaseDTO travelKnowledgeBaseDTO);

    Response<Void> deleteByIds(List<Long> ids);

}
