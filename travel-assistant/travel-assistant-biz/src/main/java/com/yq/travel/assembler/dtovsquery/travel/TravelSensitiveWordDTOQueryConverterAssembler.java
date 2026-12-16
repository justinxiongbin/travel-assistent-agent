package com.yq.travel.assembler.dtovsquery.travel;

import org.springframework.stereotype.Component;

import com.yq.travel.framework.convertor.AbstractDTOQueryConverterAssembler;
import com.yq.travel.entity.dto.travel.TravelSensitiveWordDTO;
import com.yq.travel.entity.query.travel.TravelSensitiveWordQuery;
import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.framework.exception.BusinessException;

@Component
public class TravelSensitiveWordDTOQueryConverterAssembler extends AbstractDTOQueryConverterAssembler<TravelSensitiveWordDTO, TravelSensitiveWordQuery> {

    @Override
    public TravelSensitiveWordQuery completeQuery(TravelSensitiveWordDTO travelSensitiveWordDTO) {
        if (travelSensitiveWordDTO == null) {
            throw new BusinessException(ResultCode.USER_REQUEST_PARAMETER_ERROR, "缺少分页参数");
        }
        TravelSensitiveWordQuery travelSensitiveWordQuery = super.completeQuery(travelSensitiveWordDTO);
        int curPage = travelSensitiveWordQuery.getCurPage() == null ? 1 : travelSensitiveWordQuery.getCurPage();
        int pageSize = travelSensitiveWordQuery.getPageSize() == null ? 10 : travelSensitiveWordQuery.getPageSize();
        if (curPage < 1 || pageSize < 1 || pageSize > 100 || (curPage - 1L) * pageSize > Integer.MAX_VALUE) {
            throw new BusinessException(ResultCode.USER_REQUEST_PARAMETER_ERROR, "分页参数超出范围");
        }
        travelSensitiveWordQuery.setCurPage(curPage);
        travelSensitiveWordQuery.setPageSize(pageSize);
        return travelSensitiveWordQuery;
    }

}
