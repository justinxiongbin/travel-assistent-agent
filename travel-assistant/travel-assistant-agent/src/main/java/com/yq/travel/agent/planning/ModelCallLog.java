package com.yq.travel.agent.planning;

import com.yq.travel.agent.common.AgentFailure;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.middleware.ModelCallInput;
import io.agentscope.core.model.ChatUsage;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** 单个 Harness 的模型日志。只在请求级 TravelTurn 上共享序号，不依赖线程或全局 traceId 表。 */
@Slf4j
final class ModelCallLog {

    private final TravelTurn turn;

    private final boolean details;

    private final int attempt;

    private final AtomicReference<Call> pending = new AtomicReference<>();

    ModelCallLog(TravelTurn turn, boolean details, int attempt) {
        this.turn = turn;
        this.details = details;
        this.attempt = attempt;
    }

    void start(ModelCallInput input, int round) {
        String purpose;
        if (attempt > 0) {
            purpose = attempt == 1 ? "行程结构化编排" : "纠正行程结构化结果";
        } else if (round == 1) {
            purpose = "识别用户意图";
        } else {
            String guide = turn.consumeGuidePurpose();
            purpose = guide == null ? "根据工具结果继续处理" : guide;
        }
        Call call = new Call(turn.nextModelCall(), purpose, System.nanoTime());
        pending.set(call);
        log.info("第{}次调用模型【{}】：{}", call.number(), purpose, ModelLogData.request(input, details));
    }

    /** 工具调用在 onActing 执行前记录，其余响应在本轮结束时记录，直返结果不会再次占用编号。 */
    void reply(List<String> chunks, List<ToolUseBlock> tools, ChatUsage usage) {
        Call call = pending.getAndSet(null);
        if (call != null) {
            log.info("第{}次模型回复【{}】：{}，耗时{}ms", call.number(), call.purpose(),
                    ModelLogData.reply(chunks, tools, usage, details), call.elapsedMs());
        }
    }

    void failed(AgentFailure failure) {
        Call call = pending.getAndSet(null);
        if (call != null) {
            log.warn("第{}次模型回复【{}】：调用失败，原因：{}，异常类型={}，耗时{}ms",
                    call.number(), call.purpose(), failure.reason(), failure.type(), call.elapsedMs());
        }
    }

    void cancelled() {
        Call call = pending.getAndSet(null);
        if (call != null) {
            log.info("第{}次模型回复【{}】：调用已取消，耗时{}ms", call.number(), call.purpose(), call.elapsedMs());
        }
    }

    private record Call(int number, String purpose, long started) {
        long elapsedMs() {
            return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        }
    }
}
