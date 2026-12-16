package com.yq.travel.backend.aspect;

import com.yq.travel.backend.common.annotation.SkipResponseLog;
import com.yq.travel.framework.biz.constants.Constants;
import com.yq.travel.framework.utils.JsonUtils;
import com.yq.travel.framework.utils.RequestUtils;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.StringUtils;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;

@Aspect
@Component
@Order(1)
public class BackendLogAspect {

    private static final Logger logger = LoggerFactory.getLogger(BackendLogAspect.class);

    /** 限定后台控制器的请求与响应日志切点。 */
    @Pointcut("execution(* com.yq.travel.backend.controller..*.*(..))")
    private void controllerAspect() {
    }

    /**
     * 关联同一次后台请求的访问日志和执行耗时，敏感响应不写入日志。
     *
     * @param joinPoint 当前控制器方法及参数
     * @return 控制器原始返回值
     * @throws Throwable 透传控制器异常，由统一异常处理器处理
     */
    @Around(value = "controllerAspect()")
    public Object methodAround(JoinPoint joinPoint) throws Throwable {
        String uuid = Constants.uuid();
        long start = System.currentTimeMillis();
        ServletRequestAttributes requestAttributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        HttpServletRequest request = requestAttributes.getRequest();
        String ip = RequestUtils.getClientIp();

        if (StringUtils.isNotBlank(request.getContentType())) {
            if (request.getContentType().contains(MediaType.APPLICATION_JSON_VALUE)) {
                logger.info("请求ID:[{}],客户端【{}】请求:[{}],方式[{}],参数【{}】",
                        uuid, ip,
                        request.getRequestURL().toString(),
                        request.getMethod(),
                        request.getMethod().equals("GET") ? Arrays.toString(joinPoint.getArgs()) : JsonUtils.toJson(joinPoint.getArgs()));
            } else {
                logger.info("请求ID:[{}],客户端【{}】请求:[{}],方式[{}]",
                        uuid, ip,
                        request.getRequestURL().toString(),
                        request.getMethod());
            }
        }

        Object result = null;
        try {
            result = ((ProceedingJoinPoint) joinPoint).proceed();
            return result;
        } finally {
            long end = System.currentTimeMillis();
            // 必须在序列化前判断，避免把个人资料和头像写入控制台及滚动日志。
            if (joinPoint.getSignature() instanceof MethodSignature signature
                    && signature.getMethod().isAnnotationPresent(SkipResponseLog.class)) {
                logger.info("请求ID:[{}],backend响应耗时【{}ms】", uuid, end - start);
            } else {
                logger.info("请求ID:[{}],backend响应耗时【{}ms】\n{}", uuid, end - start, JsonUtils.toJson(result));
            }
        }
    }
}
