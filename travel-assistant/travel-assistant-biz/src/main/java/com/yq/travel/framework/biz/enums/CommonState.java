package com.yq.travel.framework.biz.enums;

public enum CommonState {

    ON(0, "正常"),
    OFF(1, "关闭");

    private final Integer state;

    private final String desc;

    CommonState(Integer state, String desc) {
        this.state = state;
        this.desc = desc;
    }

    public Integer getState() {
        return state;
    }

    public String getDesc() {
        return desc;
    }

}
