package com.yq.travel.backend.security.util;

import java.util.Set;

/**
 * 数据权限工具类 — 根据当前登录用户角色判断过滤规则
 *
 * @author xb
 * @since 2026-05-11
 */
public final class DataPermissionHelper {

    private static final String ROLE_ROOT = "ROOT";
    private static final String ROLE_ADMIN = "ADMIN";
    private static final String ROLE_SALES = "SALES";
    private static final String ROLE_CUST = "CUST";

    private DataPermissionHelper() {}

    public static boolean isAdminOrRoot() {
        Set<String> roles = SecurityUtils.getRoles();
        return roles.contains(ROLE_ROOT) || roles.contains(ROLE_ADMIN);
    }

    public static boolean isSalesOnly() {
        Set<String> roles = SecurityUtils.getRoles();
        return roles.contains(ROLE_SALES) && !roles.contains(ROLE_CUST);
    }

    public static boolean isCustOnly() {
        Set<String> roles = SecurityUtils.getRoles();
        return roles.contains(ROLE_CUST) && !roles.contains(ROLE_SALES);
    }

    public static boolean isBothSalesAndCust() {
        Set<String> roles = SecurityUtils.getRoles();
        return roles.contains(ROLE_SALES) && roles.contains(ROLE_CUST);
    }

    public static boolean needsFiltering() {
        return !isAdminOrRoot();
    }

    public static Long getFilterUserId() {
        return SecurityUtils.getUserId();
    }
}
