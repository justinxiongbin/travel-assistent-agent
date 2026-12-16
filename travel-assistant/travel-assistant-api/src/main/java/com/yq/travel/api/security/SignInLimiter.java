package com.yq.travel.api.security;

import com.yq.travel.framework.exception.VisitorException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** 限制注册、密码校验、问答和地图查询的成本；不直接采信客户端提供的转发头。 */
@Component
public class SignInLimiter {

    private final Map<String, Attempts> attemptsByKey = new LinkedHashMap<>(128, 0.75f, true) {

        /**
         * 限制本实例保留的计数条目数，由映射在插入新条目后调用。
         *
         * @param eldest 最近最少访问的条目
         * @return 超过 4096 个条目时返回 true，通知映射移除该条目
         */
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Attempts> eldest) {
            return size() > 4096;
        }

    };

    /**
     * 校验并记录当前分钟内的一次操作。达到上限后拒绝本次操作，不增加计数。
     *
     * @param rateLimitKey 由服务端依据操作类型、游客身份或连接地址生成的计数键
     * @throws VisitorException 同一计数键在一分钟内超过 30 次时抛出，HTTP 状态为 429
     */
    public synchronized void check(String rateLimitKey) {
        // 使用固定的分钟窗口；进入下一分钟时从本次操作重新计数。
        long minute = System.currentTimeMillis() / 60_000;
        Attempts attempts = attemptsByKey.get(rateLimitKey);
        int count = attempts != null && attempts.minute() == minute ? attempts.count() + 1 : 1;
        if (count > 30) {
            throw new VisitorException(429, "操作频繁，请稍后重试");
        }
        attemptsByKey.put(rateLimitKey, new Attempts(minute, count));
    }

    /**
     * 单个计数键最近使用的时间窗口及操作次数。
     *
     * @param minute 自 Unix 纪元起经过的整分钟数
     * @param count 当前窗口内已经放行的操作次数
     */
    private record Attempts(long minute, int count) {
    }

}
