package com.yq.travel.framework.utils;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.databind.type.MapType;
import com.yq.travel.framework.exception.ApplicationSystemException;
import org.apache.commons.lang3.StringUtils;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public class JsonUtils {

    public static final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule());

    static {
        objectMapper.setDefaultPropertyInclusion(JsonInclude.Include.NON_NULL);
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    public static JavaType getParametricType(Class<?> parametrized, Class<?>... elementClasses) {
        return objectMapper.getTypeFactory().constructParametricType(parametrized, elementClasses);
    }

    public static String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new ApplicationSystemException(e);
        }
    }

    public static <T> T toObject(String content, Class<T> clazz) {
        try {
            return objectMapper.readValue(content, clazz);
        } catch (IOException e) {
            throw new ApplicationSystemException(e);
        }
    }

    public static <K, V> Map<K, V> toMap(String json, Class<K> kClass, Class<V> vClass) {
        try {
            if (StringUtils.isNotBlank(json) && kClass != null && vClass != null) {
                MapType mapType = objectMapper.getTypeFactory().constructMapType(Map.class, kClass, vClass);
                return objectMapper.readValue(json, mapType);
            }
        } catch (IOException e) {
            throw new ApplicationSystemException(e);
        }
        return null;
    }

    public static <T> List<T> toList(String content, Class<T> clazz) {
        try {
            JavaType javaType = objectMapper.getTypeFactory().constructCollectionType(List.class, clazz);
            return objectMapper.readValue(content, javaType);
        } catch (IOException e) {
            throw new ApplicationSystemException(e);
        }
    }

    public static <T> T toObject(String content, JavaType javaType) {
        try {
            return objectMapper.readValue(content, javaType);
        } catch (IOException e) {
            throw new ApplicationSystemException(e);
        }
    }

}
