package com.yq.travel.framework.convertor;

import com.yq.travel.framework.arch.contract.BaseDTO;
import com.yq.travel.framework.arch.contract.BaseQuery;
import com.yq.travel.framework.exception.ApplicationSystemException;
import com.yq.travel.framework.utils.ReflectionUtils;
import org.springframework.beans.BeanUtils;

public abstract class AbstractDTOQueryConverter<T extends BaseDTO, Q extends BaseQuery> implements DTOQueryConverter<T, Q> {

    protected final Class<T> dtoClazz;

    protected final Class<Q> queryClazz;

    public AbstractDTOQueryConverter() {
        Class<?>[] classArray = ReflectionUtils.getSuperClassGenricTypes(this.getClass());
        dtoClazz = (Class<T>) classArray[0];
        queryClazz = (Class<Q>) classArray[1];
    }

    @Override
    public Q dtoToQuery(T dtoObject) {
        if (null == dtoObject) {
            return null;
        }

        Q queryObject;
        try {
            queryObject = queryClazz.newInstance();
        } catch (Exception e) {
            throw new ApplicationSystemException("DTO转换Query失败");
        }
        BeanUtils.copyProperties(dtoObject, queryObject);
        return queryObject;
    }

}
