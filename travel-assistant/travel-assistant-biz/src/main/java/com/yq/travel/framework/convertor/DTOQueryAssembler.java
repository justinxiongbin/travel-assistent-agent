package com.yq.travel.framework.convertor;

import com.yq.travel.framework.arch.contract.BaseDTO;
import com.yq.travel.framework.arch.contract.BaseQuery;

public interface DTOQueryAssembler<T extends BaseDTO, Q extends BaseQuery> {

    Q completeQuery(T dtoObject);

}
