package com.yq.travel.framework.convertor;

import com.yq.travel.framework.arch.contract.BaseDTO;
import com.yq.travel.framework.arch.contract.BaseVO;
import com.yq.travel.framework.exception.ApplicationSystemException;
import com.yq.travel.framework.utils.ReflectionUtils;
import org.springframework.beans.BeanUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public abstract class AbstractVODTOConverter<V extends BaseVO, T extends BaseDTO> implements VODTOConverter<V, T> {

    private Class<V> voClazz;
    private Class<T> dtoClazz;

    public AbstractVODTOConverter() {
        Class<?>[] classArray = ReflectionUtils.getSuperClassGenricTypes(this.getClass());
        voClazz = (Class<V>) classArray[0];
        dtoClazz = (Class<T>) classArray[1];
    }

    @Override
    public T voToDTO(V voObject) {
        if (null == voObject) {
            return null;
        }

        T dtoObject;
        try {
            dtoObject = dtoClazz.newInstance();
        } catch (Exception e) {
            throw new ApplicationSystemException("VO转换DO失败");
        }
        BeanUtils.copyProperties(voObject, dtoObject);
        return dtoObject;
    }

    @Override
    public V dtoToVO(T dtoObject) {
        if (null == dtoObject) {
            return null;
        }

        V voObject;
        try {
            voObject = voClazz.newInstance();
        } catch (Exception e) {
            throw new ApplicationSystemException("DO转换VO失败");
        }
        BeanUtils.copyProperties(dtoObject, voObject);
        return voObject;
    }

    @Override
    public List<T> voListToDTOList(List<V> voList) {
        if (voList == null || voList.isEmpty()) {
            return Collections.emptyList();
        }
        List<T> list = new ArrayList<>();
        for (V voObject : voList) {
            list.add(voToDTO(voObject));
        }
        return list;
    }

    @Override
    public List<V> dtoListToVOList(List<T> dtoList) {
        if (dtoList == null || dtoList.isEmpty()) {
            return Collections.emptyList();
        }
        List<V> list = new ArrayList<>();
        for (T dtoObject : dtoList) {
            list.add(dtoToVO(dtoObject));
        }
        return list;
    }
}
