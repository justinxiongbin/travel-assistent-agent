package com.yq.travel.framework.convertor;

import com.yq.travel.framework.arch.contract.BaseDTO;
import com.yq.travel.framework.arch.contract.BaseVO;

import java.util.List;

public abstract class AbstractVODTOConverterAssembler<V extends BaseVO, D extends BaseDTO>
        extends AbstractVODTOConverter<V, D> implements VODTOAssembler<V, D> {

    @Override
    public V completeVO(D dtoObject) {
        return super.dtoToVO(dtoObject);
    }

    public List<V> completeVOList(List<D> dtoList) {
        return super.dtoListToVOList(dtoList);
    }

}
