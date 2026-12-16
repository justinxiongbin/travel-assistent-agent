package com.yq.travel.framework.arch.contract;

import org.apache.commons.lang3.StringUtils;

import java.io.Serializable;

public class Response<T> implements Serializable {

    private static final long serialVersionUID = 5227998250284456236L;

    private Integer code;

    private String message;

    private T data;

    private Boolean isSuccess = true;

    public Integer getCode() {
        return code;
    }

    public void setCode(Integer code) {
        this.code = code;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }

    public void setSuccess(Boolean success) {
        isSuccess = success;
    }

    public Boolean getIsSuccess() {
        if (isSuccess) {
            return true;
        }
        return message != null && ResponseConstants.CODE_SUCCESS.equals(code);
    }

    public static <T> Response<T> initializedResult() {
        Response<T> response = new Response<>();
        response.setCode(ResponseConstants.CODE_SUCCESS);
        return response;
    }

    public static <T> Response<T> writeSuccess() {
        return writeSuccess(null, null);
    }

    public static <T> Response<T> writeSuccess(String messageText) {
        return writeSuccess(messageText, null);
    }

    public static <T> Response<T> writeSuccess(T data) {
        return writeSuccess(null, data);
    }

    public static <T> Response<T> writeSuccess(String messageText, T data) {
        Response<T> response = new Response<>();
        response.setSuccess(true);
        response.setCode(ResponseConstants.CODE_SUCCESS);
        response.setMessage(StringUtils.isEmpty(messageText) ? ResponseConstants.MSG_SUCCESS : messageText);
        response.setData(data);
        return response;
    }

    public static <T> Response<T> writeSuccess(Integer messageCode, String messageText, T data) {
        Response<T> response = new Response<>();
        response.setSuccess(true);
        response.setCode(messageCode);
        response.setMessage(StringUtils.isEmpty(messageText) ? ResponseConstants.MSG_SUCCESS : messageText);
        response.setData(data);
        return response;
    }

    public static <T> Response<T> writeError(String messageText) {
        return writeError(null, messageText);
    }

    public static <T> Response<T> writeError(Integer messageCode, String messageText) {
        Response<T> response = Response.initializedResult();
        response.setSuccess(false);
        response.setCode(null == messageCode || ResponseConstants.CODE_SUCCESS.equals(messageCode) ?
                ResponseConstants.CODE_DEFAULT_FAILURE : messageCode);
        response.setMessage(StringUtils.isEmpty(messageText) ? ResponseConstants.MSG_DEFAULT_FAILURE : messageText);
        return response;
    }

    public static <T> Response<T> writeError(Integer messageCode, String messageText, T data) {
        Response<T> response = Response.initializedResult();
        response.setSuccess(false);
        response.setCode(null == messageCode || ResponseConstants.CODE_SUCCESS.equals(messageCode) ?
                ResponseConstants.CODE_DEFAULT_FAILURE : messageCode);
        response.setMessage(StringUtils.isEmpty(messageText) ? ResponseConstants.MSG_DEFAULT_FAILURE : messageText);
        response.setData(data);
        return response;
    }

    public static class Builder<T> {

        private Integer code;

        private String message;

        private T data;

        private boolean success = true;

        public Builder setCode(Integer code) {
            this.code = code;
            return this;
        }

        public Builder setMessage(String message) {
            this.message = message;
            return this;
        }

        public Builder setSuccess(boolean success) {
            this.success = success;
            return this;
        }

        public Builder setData(T data) {
            this.data = data;
            return this;
        }

        public <T> Response<T> build() {
            Response response = Response.initializedResult();
            response.setSuccess(success);
            response.setData(data);
            response.setCode(code);
            response.setMessage(message);
            return response;
        }
    }

}
