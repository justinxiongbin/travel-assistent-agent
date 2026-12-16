package com.yq.travel.framework.convertor;


import com.yq.travel.framework.arch.contract.BaseDTO;
import com.yq.travel.framework.arch.contract.BaseQuery;

public abstract class AbstractDTOQueryConverterAssembler<T extends BaseDTO, Q extends BaseQuery>
        extends AbstractDTOQueryConverter<T, Q> implements DTOQueryAssembler<T, Q> {

    @Override
    public Q completeQuery(T dtoObject) {
        return super.dtoToQuery(dtoObject);
    }
}
