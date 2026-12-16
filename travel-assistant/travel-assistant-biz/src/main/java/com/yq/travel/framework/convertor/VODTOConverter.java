package com.yq.travel.framework.convertor;

import com.yq.travel.framework.arch.contract.BaseDTO;
import com.yq.travel.framework.arch.contract.BaseVO;

import java.util.List;

public interface VODTOConverter<V extends BaseVO, T extends BaseDTO> {

    V dtoToVO(T dtoObject);

    T voToDTO(V voObject);

    List<V> dtoListToVOList(List<T> dtoList);

    List<T> voListToDTOList(List<V> voList);
}
