package com.yq.travel.framework.arch.contract;

public final class NoCacheDO {

    private NoCacheDO() {
    }

    static final NoCacheDO instance = new NoCacheDO();

    public static NoCacheDO get() {
        return instance;
    }

}
