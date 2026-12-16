package com.yq.travel.framework.utils;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.StringUtils;


public class CookieUtils {

    public static Cookie newCookie(String name, String value, String domain) {
        return newCookie(name, value, domain, null);
    }

    public static Cookie delCookie(HttpServletRequest request, String name) {
        Cookie cookie = getCookie(request, name);
        if (null != cookie) {
            cookie.setValue(null);
            cookie.setPath("/");
            cookie.setMaxAge(0);
        }
        return cookie;
    }

    public static Cookie getCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (ArrayUtils.isEmpty(cookies) || StringUtils.isEmpty(name)) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (!name.equals(cookie.getName())) {
                continue;
            }
            return cookie;
        }
        return null;
    }

    public static Cookie newCookie(String name, String value, String domain, Integer maxAge) {
        return newCookie(name, value, domain, maxAge, null);
    }

    public static Cookie newCookie(String name, String value, String domain, Integer maxAge, String path) {
        Cookie cookie = new Cookie(name, value);
        if (!StringUtils.isEmpty(domain)) {
            cookie.setDomain(domain);
        }
        if (null != maxAge) {
            cookie.setMaxAge(maxAge);
        }
        if (!StringUtils.isEmpty(path)) {
            cookie.setPath(path);
        }
        return cookie;
    }

    public static String getStringFromCookie(HttpServletRequest request, String name, String defaultValue) {
        Cookie cookie = getCookie(request, name);
        if (null != cookie) {
            return cookie.getValue();
        }
        return defaultValue;
    }

}
