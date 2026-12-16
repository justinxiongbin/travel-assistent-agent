package com.yq.travel.assembler.dtovsquery.travel;

import org.springframework.stereotype.Component;

import com.yq.travel.framework.convertor.AbstractDTOQueryConverterAssembler;
import com.yq.travel.entity.dto.travel.TravelKnowledgeBaseDTO;
import com.yq.travel.entity.query.travel.TravelKnowledgeBaseQuery;
import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.framework.exception.BusinessException;

@Component
public class TravelKnowledgeBaseDTOQueryConverterAssembler extends AbstractDTOQueryConverterAssembler<TravelKnowledgeBaseDTO, TravelKnowledgeBaseQuery> {

    @Override
    public TravelKnowledgeBaseQuery completeQuery(TravelKnowledgeBaseDTO travelKnowledgeBaseDTO) {
        if (travelKnowledgeBaseDTO == null) {
            throw new BusinessException(ResultCode.USER_REQUEST_PARAMETER_ERROR, "缺少分页参数");
        }
        TravelKnowledgeBaseQuery travelKnowledgeBaseQuery = super.completeQuery(travelKnowledgeBaseDTO);
        int curPage = travelKnowledgeBaseQuery.getCurPage() == null ? 1 : travelKnowledgeBaseQuery.getCurPage();
        int pageSize = travelKnowledgeBaseQuery.getPageSize() == null ? 10 : travelKnowledgeBaseQuery.getPageSize();
        if (curPage < 1 || pageSize < 1 || pageSize > 100 || (curPage - 1L) * pageSize > Integer.MAX_VALUE) {
            throw new BusinessException(ResultCode.USER_REQUEST_PARAMETER_ERROR, "分页参数超出范围");
        }
        travelKnowledgeBaseQuery.setCurPage(curPage);
        travelKnowledgeBaseQuery.setPageSize(pageSize);
        return travelKnowledgeBaseQuery;
    }

}
