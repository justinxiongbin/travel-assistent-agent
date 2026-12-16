package com.yq.travel.backend.security.handler;

import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.framework.arch.contract.WebResponseWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * 无权限访问处理器
 *
 * @author Ray.Hao
 * @since 2.0.0
 */
public class MyAccessDeniedHandler implements AccessDeniedHandler {

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException accessDeniedException) {
        WebResponseWriter.writeError(response, ResultCode.ACCESS_UNAUTHORIZED);
    }

}
