package com.yq.travel.framework.convertor;

import com.yq.travel.framework.arch.contract.BaseDTO;
import com.yq.travel.framework.arch.contract.BaseVO;

import java.util.List;

public interface VODTOAssembler<V extends BaseVO, T extends BaseDTO> {

    V completeVO(T dtoObject);

    List<V> completeVOList(List<T> dtoList);

}
