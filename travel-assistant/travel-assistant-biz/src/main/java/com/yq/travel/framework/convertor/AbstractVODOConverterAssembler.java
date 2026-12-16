package com.yq.travel.framework.convertor;

import com.yq.travel.framework.arch.contract.BaseDO;
import com.yq.travel.framework.arch.contract.BaseVO;

import java.util.List;

public abstract class AbstractVODOConverterAssembler<V extends BaseVO, D extends BaseDO>
        extends AbstractVODOConverter<V, D> implements VODOAssembler<V, D> {

    @Override
    public V completeVO(D doObject) {
        return super.doToVO(doObject);
    }

    @Override
    public List<V> completeVOList(List<D> doList) {
        return super.doListToVOList(doList);
    }

}
