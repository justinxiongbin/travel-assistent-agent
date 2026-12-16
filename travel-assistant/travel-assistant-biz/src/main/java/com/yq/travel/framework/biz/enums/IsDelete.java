package com.yq.travel.framework.biz.enums;

public enum IsDelete {

    YES(0, "不删除"),
    NO(1, "已删除");

    private final Integer code;

    private final String desc;

    IsDelete(Integer code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public Integer getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

}
