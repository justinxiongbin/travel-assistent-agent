package com.yq.travel.framework.convertor;

import com.yq.travel.framework.arch.contract.BaseDO;
import com.yq.travel.framework.arch.contract.BaseVO;

import java.util.List;

public interface VODOConverter<V extends BaseVO, T extends BaseDO> {

    V doToVO(T doObject);

    T voToDO(V voObject);

    List<V> doListToVOList(List<T> doList);

    List<T> voListToDOList(List<V> voList);
}
