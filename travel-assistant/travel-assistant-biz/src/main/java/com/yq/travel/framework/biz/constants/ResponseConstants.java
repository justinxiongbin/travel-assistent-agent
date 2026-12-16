package com.yq.travel.framework.biz.constants;

public enum ResponseConstants {

    SUCCESS(0, "操作成功"),
    EXPIRE(1, "您未登录"),
    DEFAULT_FAILURE(2, "操作失败"),
    REGISTER(3, "未注册"),
    EXCEPTION(4, "服务器内部错误"),
//    UNBIND_PHONE(5, "未绑定手机号"),
    AUTHENTICATION_FAIL(401, "用户名不存在"),
    FORBIDDEN(403, "未授权"),
    SERVER_EXCEPTION(500, "服务器内部错误");

    private Integer code;
    private String msg;

    ResponseConstants(Integer code, String msg) {
        this.code = code;
        this.msg = msg;
    }

    public Integer getCode() {
        return code;
    }

    public String getMsg() {
        return msg;
    }
}
