package com.yq.travel.api.common;

import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.framework.exception.VisitorException;

/** 普通接口和已建立的 SSE 流共用游客错误码，只向客户端转发允许公开的业务提示。 */
public final class VisitorErrorResults {

    /** 禁止实例化，所有错误转换均通过静态方法完成。 */
    private VisitorErrorResults() {
    }

    /**
     * 为已建立的 SSE 连接生成错误事件数据，不使用登录或注册专属错误码。
     *
     * @param exception 包含可公开提示的游客业务异常
     * @return 通用游客错误码和业务提示
     */
    public static Result<Void> from(VisitorException exception) {
        return from(exception, null);
    }

    /**
     * 将普通响应和 SSE 错误归纳为可记录的固定原因，不使用可能包含业务数据的响应消息。
     *
     * @param status 建流前的 HTTP 状态或建流后的业务失败状态
     * @param result 已完成错误码映射的失败结果
     * @return 可以公开的失败原因，不含请求、异常及上游响应原文
     */
    public static String reason(int status, Result<Void> result) {
        return switch (status) {
            case 400 -> "请求参数缺失或格式不正确";
            case 401 -> ResultCode.USER_PASSWORD_ERROR.getCode().equals(result.getCode())
                    ? "账号或密码不正确" : "登录凭据缺失或已失效";
            case 403 -> ResultCode.ACCOUNT_FROZEN.getCode().equals(result.getCode())
                    ? "账号状态不允许此操作" : "当前操作未获授权";
            case 404 -> "接口不存在";
            case 405 -> "接口不支持该请求方法";
            case 409 -> ResultCode.USER_REGISTRATION_ERROR.getCode().equals(result.getCode())
                    ? "账号已注册" : "记录版本冲突或预览已失效";
            case 415 -> "请求媒体类型不受支持";
            case 422 -> "业务数据未通过校验";
            case 429 -> "请求频率超过限制";
            case 502 -> "上游服务调用失败或返回结果无效";
            case 503 -> "服务未就绪或暂时不可用";
            case 504 -> "服务响应超时";
            default -> status >= 500 ? "服务内部处理异常" : "请求未通过校验";
        };
    }

    /**
     * 将游客业务异常映射为统一响应，区分相同 HTTP 状态下的不同业务原因。
     *
     * @param exception 包含 HTTP 状态及可公开提示的游客业务异常
     * @param requestPattern MVC 匹配的路由模板，未提供时按普通游客接口处理
     * @return 与当前接口匹配的错误码及业务提示
     */
    static Result<Void> from(VisitorException exception, String requestPattern) {
        // 使用 MVC 已匹配的路由区分登录与令牌错误，不依赖提示文案或用户传入的请求参数。
        boolean login = "/api/v1/auth/login".equals(requestPattern);
        boolean register = "/api/v1/auth/register".equals(requestPattern);
        ResultCode resultCode = switch (exception.status()) {
            case 400 -> ResultCode.USER_REQUEST_PARAMETER_ERROR;
            case 401 -> login ? ResultCode.USER_PASSWORD_ERROR : ResultCode.ACCESS_TOKEN_INVALID;
            case 403 -> login || register ? ResultCode.ACCOUNT_FROZEN : ResultCode.ACCESS_UNAUTHORIZED;
            case 409 -> register ? ResultCode.USER_REGISTRATION_ERROR : ResultCode.USER_REQUEST_SERVICE_EXCEPTION;
            case 422 -> ResultCode.INVALID_USER_INPUT;
            case 429 -> ResultCode.REQUEST_CONCURRENCY_LIMIT_EXCEEDED;
            case 502 -> ResultCode.THIRD_PARTY_SERVICE_ERROR;
            case 504 -> ResultCode.SYSTEM_EXECUTION_TIMEOUT;
            default -> ResultCode.SYSTEM_ERROR;
        };
        return Result.failed(resultCode, exception.getMessage());
    }

}
