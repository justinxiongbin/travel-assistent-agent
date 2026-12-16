package com.yq.travel.framework.utils;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

public class ResponseUtils {

    protected final Logger logger = LoggerFactory.getLogger(getClass());

    final int CODE_SUCCESS = 0;

    final int CODE_EXPIRE = 1;

    final int CODE_FAILURE = 2;

    final String MSG_SUCCESS = "成功";

    final String MSG_FAILURE = "失败";

    public Map<String, Object> newJson(Integer code, Object meta, Object data, String msg) {
        Map<String, Object> response = new HashMap<>();
        response.put("code", code);
        response.put("msg", StringUtils.isBlank(msg) ? "" : msg);
        Map<String, Object> result = new HashMap<>();
        result.put("data", data);
        result.put("meta", meta);
        response.put("result", result);
        return response;
    }

    public final Map<String, Object> newReturnJson(Object meta, Object data, String msg) {
        return newJson(CODE_SUCCESS, meta, data, msg);
    }

    public final Map<String, Object> newReturnJson(Object data, String msg) {
        return newReturnJson(null, data, msg);
    }

    public final Map<String, Object> newReturnJson(Object data) {
        return newReturnJson(data, MSG_SUCCESS);
    }

    public final Map<String, Object> newReturnJson() {
        return newReturnJson(null);
    }

    public final Map<String, Object> newErrorReturnJson(Object meta, Object data, String msg) {
        return newJson(CODE_FAILURE, meta, data, msg);
    }

    public final Map<String, Object> newErrorReturnJson(Object data, String msg) {
        return newErrorReturnJson(null, data, msg);
    }

    public final Map<String, Object> newErrorReturnJson(String msg) {
        return newErrorReturnJson(null, msg);
    }

    public final Map<String, Object> newErrorReturnJson() {
        return newErrorReturnJson(MSG_FAILURE);
    }

}
