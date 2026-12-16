package com.yq.travel.framework.biz.constants;

import org.apache.commons.lang3.RandomUtils;

public class CommonConstants {

    /**
     * 通用
     */
    public static final int SUCCESS = 0;

    public static final int FAIL = 1;

    public static final int HANDLE = 2;

    public static final int EXCEPTION = 3;

    public static final int WRONG = 4;

    public static final int VERFITY = 5;

    public static final int BALANCE = 6;

    public static final int VALIDPRODUCT = 7;

    public static final int PROFITBALANCE = 8;

    public static final int NUMBER = 9;

    public static final int ERROR = 10;

    public static final int IP = 11;

    public static final int SIGN = 12;

    public static final int NOORDER = 13;

    public static final int REQUESTFAST = 14;

    public static final int SAMEREQSTREAMID = 15;

    public static final String SUCCESS_MSG = "success";

    public static String getVerificationCode(int length) {
        StringBuffer vcode = new StringBuffer();
        for (int i = 0; i < length; i++) {
            vcode.append(RandomUtils.nextInt(0, 9));
        }
        return vcode.toString();
    }

}
