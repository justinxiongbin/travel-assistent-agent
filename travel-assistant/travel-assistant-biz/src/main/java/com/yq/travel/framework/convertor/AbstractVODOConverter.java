package com.yq.travel.framework.convertor;

import com.yq.travel.framework.arch.contract.BaseDO;
import com.yq.travel.framework.arch.contract.BaseVO;
import com.yq.travel.framework.exception.ApplicationSystemException;
import com.yq.travel.framework.utils.ReflectionUtils;
import org.springframework.beans.BeanUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public abstract class AbstractVODOConverter<V extends BaseVO, T extends BaseDO> implements VODOConverter<V, T> {

    private Class<V> voClazz;
    private Class<T> dtoClazz;

    public AbstractVODOConverter() {
        Class<?>[] classArray = ReflectionUtils.getSuperClassGenricTypes(this.getClass());
        voClazz = (Class<V>) classArray[0];
        dtoClazz = (Class<T>) classArray[1];
    }

    @Override
    public T voToDO(V voObject) {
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
    public V doToVO(T doObject) {
        if (null == doObject) {
            return null;
        }

        V voObject;
        try {
            voObject = voClazz.newInstance();
        } catch (Exception e) {
            throw new ApplicationSystemException("DO转换VO失败");
        }
        BeanUtils.copyProperties(doObject, voObject);
        return voObject;
    }

    @Override
    public List<T> voListToDOList(List<V> voList) {
        if (voList == null || voList.isEmpty()) {
            return Collections.emptyList();
        }
        List<T> list = new ArrayList<>();
        for (V voObject : voList) {
            list.add(voToDO(voObject));
        }
        return list;
    }

    @Override
    public List<V> doListToVOList(List<T> doList) {
        if (doList == null || doList.isEmpty()) {
            return Collections.emptyList();
        }
        List<V> list = new ArrayList<>();
        for (T dtoObject : doList) {
            list.add(doToVO(dtoObject));
        }
        return list;
    }
}
