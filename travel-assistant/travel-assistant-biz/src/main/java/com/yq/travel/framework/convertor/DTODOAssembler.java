package com.yq.travel.framework.convertor;

import com.yq.travel.framework.arch.contract.BaseDO;
import com.yq.travel.framework.arch.contract.BaseDTO;

import java.util.List;

public interface DTODOAssembler<T extends BaseDTO, D extends BaseDO> {

    T completeDTO(D doObject);

    List<T> completeDTOList(List<D> doList);

}
