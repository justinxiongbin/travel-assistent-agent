package com.yq.travel.framework.convertor;

import com.yq.travel.framework.arch.contract.BaseDO;
import com.yq.travel.framework.arch.contract.BaseDTO;

import java.util.List;

public interface DTODOConverter<T extends BaseDTO, D extends BaseDO> {

    D dtoToDO(T dtoObject);

    T doToDTO(D doObject);

    List<D> dtoListToDOList(List<T> dtoList);

    List<T> doListToDTOList(List<D> doList);

}
