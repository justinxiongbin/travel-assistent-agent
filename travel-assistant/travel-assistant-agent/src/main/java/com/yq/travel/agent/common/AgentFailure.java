package com.yq.travel.agent.common;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.yq.travel.framework.exception.VisitorException;
import io.agentscope.core.model.ModelHttpException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.time.format.DateTimeParseException;
import java.util.concurrent.TimeoutException;

/**
 * 将 SDK 和网络异常转换为可记录的诊断信息。异常正文可能含请求地址、密钥或提示词，禁止直接输出。
 *
 * @param reason 固定的中文错误说明和可公开的状态码
 * @param type 发生错误的异常类型
 * @param timeout 是否超时
 */
public record AgentFailure(String reason, String type, boolean timeout) {

    /**
     * 在有限深度内查找被 Reactor 或 SDK 包装的根因，不读取上游异常正文。
     *
     * @param error 工具、模型或协议客户端抛出的异常
     * @return 不含原始参数的错误描述
     */
    public static AgentFailure from(Throwable error) {
        Throwable cause = error;
        for (int depth = 0; depth < 16 && cause != null; depth++, cause = cause.getCause()) {
            String type = cause.getClass().getSimpleName();
            if (cause instanceof VisitorException visitor) {
                return new AgentFailure("业务校验或服务调用未通过，状态=" + visitor.status(), type, visitor.status() == 504);
            }
            if (cause instanceof ModelHttpException http) {
                int status = http.getStatusCode();
                String reason = switch (status) {
                    case 401, 403 -> "模型服务鉴权或授权失败";
                    case 408, 504 -> "模型请求超时";
                    case 429 -> "模型服务限流或额度不足";
                    default -> "模型服务返回错误";
                };
                return new AgentFailure(reason + "，HTTP 状态=" + status, type, status == 408 || status == 504);
            }
            if (cause instanceof TimeoutException || cause instanceof HttpTimeoutException
                    || cause instanceof SocketTimeoutException) {
                return new AgentFailure("请求超时", type, true);
            }
            if (cause instanceof ConnectException) {
                return new AgentFailure("无法连接服务，请检查服务地址和端口", type, false);
            }
            if (cause instanceof UnknownHostException) {
                return new AgentFailure("服务域名解析失败", type, false);
            }
            if (cause instanceof JsonProcessingException) {
                return new AgentFailure("响应 JSON 格式或字段类型不正确", type, false);
            }
            if (cause instanceof DateTimeParseException) {
                return new AgentFailure("日期或时间格式不正确", type, false);
            }
            if (cause.getCause() == null) {
                return new AgentFailure(cause instanceof IllegalArgumentException ? "参数校验失败" : "执行异常", type, false);
            }
        }
        return new AgentFailure("执行异常", error.getClass().getSimpleName(), false);
    }

}
