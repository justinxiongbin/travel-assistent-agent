package com.yq.travel.api.common;

import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.framework.exception.VisitorException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.HandlerMapping;

import java.time.DateTimeException;

/** 统一处理独立 API 的异常，包括选定控制器之前的媒体类型错误。 */
@Slf4j
@RestControllerAdvice
public class VisitorExceptionHandler {

    /**
     * 保留游客业务异常的 HTTP 状态，并按当前路由确定客户端错误码。
     *
     * @param ex 包含可公开提示的业务异常
     * @param request 携带 MVC 匹配信息的当前请求
     * @return 与实际业务失败原因对应的错误响应
     */
    @ExceptionHandler(VisitorException.class)
    public ResponseEntity<Result<Void>> handleVisitor(
            VisitorException ex,
            HttpServletRequest request) {
        String requestPattern = (String) request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        // 阶段来自固定的服务端分类，未匹配的地址不使用请求路径作为回退值。
        String phase = switch (requestPattern == null ? "" : requestPattern) {
            case "/api/v1/auth/register" -> "注册账号";
            case "/api/v1/auth/login" -> "账号登录";
            case "/api/v1/auth/logout" -> "退出登录";
            case "/api/v1/workspace" -> "读取工作区";
            case "/api/v1/workspace/command" -> "执行工作区命令";
            case "/api/v1/chat/preview" -> "生成问答预览";
            case "/api/v1/chat/stream" -> "建立问答事件流";
            case "/api/v1/map/static" -> "获取静态地图";
            case "/api/v1/map/personal" -> "生成个人地图";
            case "/api/v1/map/navigation" -> "生成导航链接";
            default -> "业务校验";
        };
        return error(phase, ex.status(), VisitorErrorResults.from(ex, requestPattern), ex);
    }

    /**
     * 将请求解析、参数校验和日期转换失败统一处理为输入错误。
     *
     * @param ex 解析或校验过程中抛出的异常
     * @return 不回显原始入参的 HTTP 400 响应
     */
    @ExceptionHandler({
            MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            IllegalArgumentException.class,
            DateTimeException.class
    })
    public ResponseEntity<Result<Void>> handleInput(Exception ex) {
        return error("解析和校验参数", 400, Result.failed(ResultCode.USER_REQUEST_PARAMETER_ERROR, "请核对填写内容或重新选择记录"), ex);
    }

    /**
     * 处理未被其他异常处理方法覆盖的服务错误。
     *
     * @param ex 未预期的服务异常
     * @return 保留框架客户端错误状态，服务异常仅返回通用提示
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleOther(Exception ex) {
        // 路由和媒体类型在方法执行前匹配，不能把已退役的接口或不支持的请求格式误报为 500。
        if (ex instanceof ErrorResponse response && response.getStatusCode().is4xxClientError()) {
            int status = response.getStatusCode().value();
            if (status == 404) {
                return error("匹配接口", status, Result.failed(ResultCode.INTERFACE_NOT_EXIST, "接口不存在"), ex);
            }
            return error("匹配请求格式", status, Result.failed(ResultCode.USER_REQUEST_PARAMETER_ERROR, "请检查请求格式"), ex);
        }
        return error("执行业务请求", 500, Result.failed(ResultCode.SYSTEM_ERROR, "服务暂时不可用，请稍后重试"), ex);
    }

    /**
     * 构造具有明确 HTTP 状态和 JSON 媒体类型的错误响应。
     *
     * @param phase 发生异常的处理阶段
     * @param status 要返回的 HTTP 状态码
     * @param result 已转换的游客错误结果
     * @param exception 原始异常，仅记录类型
     * @return 可由 Spring MVC 直接写入的错误响应
     */
    private ResponseEntity<Result<Void>> error(
            String phase,
            int status,
            Result<Void> result,
            Exception exception) {
        // 不输出异常消息和堆栈，避免日志包含 SQL、令牌、地址或游客原文。
        String reason = VisitorErrorResults.reason(status, result);
        String type = exception.getClass().getSimpleName();
        if (status >= 500) {
            log.error("游客请求处理失败，阶段={}，原因={}，错误类型={}，HTTP 状态={}，业务码={}",
                    phase, reason, type, status, result.getCode());
        } else {
            log.warn("游客请求被拒绝，阶段={}，原因={}，错误类型={}，HTTP 状态={}，业务码={}",
                    phase, reason, type, status, result.getCode());
        }
        // SSE 建流前和地图请求失败时均返回 JSON，不受客户端期望的流或图片类型影响。
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(result);
    }

}
