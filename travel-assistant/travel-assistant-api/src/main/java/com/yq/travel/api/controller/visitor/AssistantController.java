package com.yq.travel.api.controller.visitor;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.agent.planning.TravelEvents;
import com.yq.travel.api.common.VisitorErrorResults;
import com.yq.travel.api.model.PreviewRequest;
import com.yq.travel.api.model.PreviewResult;
import com.yq.travel.api.security.SignInLimiter;
import com.yq.travel.api.service.visitor.VisitorApplicationService;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.framework.exception.VisitorException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 接收用户提问。普通请求一次返回完整回答，流式请求还会发送进度和正文片段。
 */
@Slf4j
@Tag(name = "行程助手")
@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
public class AssistantController {

    private final VisitorApplicationService visitorApplicationService;

    private final ObjectMapper objectMapper;

    private final SignInLimiter signInLimiter;

    /**
     * 等回答生成完毕，再一次性返回回答和 previewId。此时还没有写入聊天记录。
     *
     * @param authorization  游客的 Bearer 认证头
     * @param previewRequest 工作区版本、问题、重新生成标记及本轮联网授权
     * @param request        用于取得请求来源地址的 HTTP 请求
     * @return 完整回答和提交这轮对话时要用的 previewId
     */
    @Operation(summary = "生成回答预览，不自动写入会话")
    @PostMapping("/preview")
    public Result<PreviewResult> preview(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody PreviewRequest previewRequest,
            HttpServletRequest request) {
        // 1. 检查这个 IP 的提问次数是否超限。普通和流式请求共用同一个限额。
        signInLimiter.check("chats:" + request.getRemoteAddr());
        // 2. 调用问答服务生成回答，等它返回后再把完整结果作为 JSON 发给客户端。
        return Result.success(visitorApplicationService.preview(authorization, previewRequest));
    }

    /**
     * 通过 SSE 依次发送进度（status）、回答正文（delta）和完整结果（reply）。生成失败时发送 error。
     *
     * @param authorization  游客的 Bearer 认证头
     * @param previewRequest 工作区版本、问题、重新生成标记及本轮联网授权
     * @param request        用于取得请求来源地址的 HTTP 请求
     * @param response       用于持续写入 SSE 事件的 HTTP 响应
     */
    @Operation(summary = "按 SSE 返回生成状态、分段文字和待提交预览")
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public void stream(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody PreviewRequest previewRequest,
            HttpServletRequest request,
            HttpServletResponse response) {
        // 1. 检查 IP 的提问次数，再创建 stream。先不发消息，等服务端确认用户身份和数据版本。
        signInLimiter.check("chats:" + request.getRemoteAddr());
        ChatStream stream = new ChatStream(response);
        try {
            // 2. 调用 Agent 生成回答。传入 stream 后，客户端不用等 preview() 返回就能收到消息。
            //    status 告诉客户端当前在做什么，delta 发送已经核对过的回答正文。
            //    服务端暂存完整回答，再把回答和 previewId 一起返回到这里。
            PreviewResult preview = visitorApplicationService.preview(authorization, previewRequest, stream);

            // 3. 通过 SSE 发送最后一条 reply 消息，包含完整正文、previewId 和本次生成的卡片、来源。
            //    这一步不再调用模型。客户端展示完整回答后，用 previewId 提交这轮对话。
            stream.reply(preview);
        } catch (RuntimeException failure) {
            // 4. 还没开始发送消息时，交给统一异常处理返回 HTTP 错误；已经开始发送时，由 stream 处理。
            if (!stream.opened) {
                throw failure;
            }
            stream.handleFailure(failure);
        }
    }

    /**
     * 把本次问答的进度、正文和最终结果分别发给客户端。每次请求都使用自己的连接。
     */
    @RequiredArgsConstructor
    private final class ChatStream implements TravelEvents {

        private final HttpServletResponse response;

        private boolean opened;

        private long started;

        private String phase;

        /**
         * 发送进度提示，例如“正在查找旅行资料”。第一次收到进度时才设置 SSE 响应头。
         *
         * @param message 可向游客展示的进度提示
         */
        @Override
        public void status(String message) {
            if (!opened) {
                response.setContentType("text/event-stream;charset=UTF-8");
                response.setHeader("Cache-Control", "no-store");
                started = System.nanoTime();
                phase = "发送首次进度";
                opened = true;
                response.setHeader("X-Accel-Buffering", "no");
                log.info("问答 SSE 开始");
            }
            send("status", Result.success(Map.of("message", message)));
            phase = "生成问答预览";
        }

        /**
         * 把核对后的正文发给客户端追加显示，不发送模型调用工具前写的草稿。
         *
         * @param text 本次新增的正文
         */
        @Override
        public void delta(String text) {
            send("delta", Result.success(Map.of("text", text)));
        }

        /**
         * 把完整回答和 previewId 一起发给客户端。这里只发送结果，不保存聊天记录。
         *
         * @param preview 问答服务返回的完整回答和 previewId
         */
        private void reply(PreviewResult preview) {
            phase = "发送完整预览";
            send("reply", Result.success(preview));
            log.info("问答 SSE 预览发送完成，卡片={}，等待客户端提交，耗时{}ms",
                    preview.reply().card(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        }

        /**
         * 生成失败时发送 error 事件。若连接已断开或写入失败，只记日志，不再尝试发送。
         *
         * @param failure 生成预览或发送事件时发生的异常
         */
        private void handleFailure(RuntimeException failure) {
            long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            if (failure instanceof UncheckedIOException disconnected) {
                IOException cause = disconnected.getCause();
                String reason = cause instanceof JsonProcessingException ? "事件序列化失败" : "响应写入失败或客户端已断开";
                log.warn("问答 SSE 中断，阶段={}，原因={}，错误类型={}，本轮未提交，耗时{}ms",
                        phase, reason, cause.getClass().getSimpleName(), elapsed);
                return;
            }

            Result<Void> result;
            if (failure instanceof VisitorException ex) {
                result = VisitorErrorResults.from(ex);
                log.warn("问答 SSE 业务失败，阶段={}，原因={}，错误类型={}，业务状态={}，业务码={}，耗时{}ms",
                        phase, VisitorErrorResults.reason(ex.status(), result), ex.getClass().getSimpleName(),
                        ex.status(), result.getCode(), elapsed);
            } else {
                result = Result.failed(ResultCode.SYSTEM_ERROR, "生成失败，请重试");
                log.error("问答 SSE 处理失败，阶段={}，原因=服务内部处理异常，错误类型={}，业务码={}，耗时{}ms",
                        phase, failure.getClass().getSimpleName(), result.getCode(), elapsed);
            }
            try {
                send("error", result);
            } catch (UncheckedIOException ex) {
                log.warn("问答 SSE 中断，阶段=发送错误事件，原因=响应写入失败，错误类型={}，业务码={}",
                        ex.getCause().getClass().getSimpleName(), result.getCode());
            }
        }

        /**
         * 把一条消息写成 SSE 格式并立即发出，让客户端不用等到整个请求结束。
         *
         * @param name   客户端监听的事件名
         * @param result 要编码到事件数据中的统一响应
         * @throws UncheckedIOException 事件序列化、响应写入失败或连接已断开
         */
        private void send(String name, Result<?> result) {
            try {
                PrintWriter writer = response.getWriter();
                writer.write("event: " + name + "\ndata: " + objectMapper.writeValueAsString(result) + "\n\n");
                response.flushBuffer();
                // 写入失败时 PrintWriter 不一定抛异常，再检查一次写入是否成功。
                if (writer.checkError()) {
                    throw new IOException("SSE disconnected");
                }
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        }

    }

}
