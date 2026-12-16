package com.yq.travel.framework.convertor;

import com.yq.travel.framework.arch.contract.BaseDO;
import com.yq.travel.framework.arch.contract.BaseVO;

import java.util.List;

public interface VODOAssembler<V extends BaseVO, D extends BaseDO> {

    V completeVO(D doObject);

    List<V> completeVOList(List<D> doList);

}
