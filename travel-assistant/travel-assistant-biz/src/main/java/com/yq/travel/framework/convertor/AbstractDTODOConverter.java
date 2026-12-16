package com.yq.travel.framework.convertor;

import com.yq.travel.framework.arch.contract.BaseDO;
import com.yq.travel.framework.arch.contract.BaseDTO;
import com.yq.travel.framework.exception.ApplicationSystemException;
import com.yq.travel.framework.utils.ReflectionUtils;
import org.springframework.beans.BeanUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public abstract class AbstractDTODOConverter<T extends BaseDTO, D extends BaseDO> implements DTODOConverter<T, D> {

    protected final Class<T> dtoClazz;

    protected final Class<D> doClazz;

    public AbstractDTODOConverter() {
        Class<?>[] classArray = ReflectionUtils.getSuperClassGenricTypes(this.getClass());
        dtoClazz = (Class<T>) classArray[0];
        doClazz = (Class<D>) classArray[1];
    }

    @Override
    public D dtoToDO(T dtoObject) {
        if (null == dtoObject) {
            return null;
        }

        D doObject;
        try {
            doObject = doClazz.newInstance();
        } catch (Exception e) {
            throw new ApplicationSystemException("DTO转换DO失败");
        }
        BeanUtils.copyProperties(dtoObject, doObject);
        return doObject;
    }

    @Override
    public T doToDTO(D doObject) {
        if (null == doObject) {
            return null;
        }

        T dtoObject;
        try {
            dtoObject = dtoClazz.newInstance();
        } catch (Exception e) {
            throw new ApplicationSystemException("DO转换DTO失败");
        }
        BeanUtils.copyProperties(doObject, dtoObject);
        return dtoObject;
    }

    @Override
    public List<D> dtoListToDOList(List<T> dtoList) {
        if (dtoList == null || dtoList.isEmpty()) {
            return Collections.emptyList();
        }
        List<D> list = new ArrayList<>();
        for (T dtoObject : dtoList) {
            list.add(dtoToDO(dtoObject));
        }
        return list;
    }

    @Override
    public List<T> doListToDTOList(List<D> doList) {
        if (doList == null || doList.isEmpty()) {
            return Collections.emptyList();
        }
        List<T> list = new ArrayList<>();
        for (D doObject : doList) {
            list.add(doToDTO(doObject));
        }
        return list;
    }

}
