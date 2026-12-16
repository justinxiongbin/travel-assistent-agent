package com.yq.travel.framework.convertor;

import com.yq.travel.framework.arch.contract.BaseDO;
import com.yq.travel.framework.arch.contract.BaseDTO;

import java.util.List;

public abstract class AbstractDTODOConverterAssembler<T extends BaseDTO, D extends BaseDO>
        extends AbstractDTODOConverter<T, D> implements DTODOAssembler<T, D> {

    @Override
    public T completeDTO(D doObject) {
        return super.doToDTO(doObject);
    }

    @Override
    public List<T> completeDTOList(List<D> doList) {
        return super.doListToDTOList(doList);
    }

}
