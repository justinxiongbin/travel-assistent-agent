package com.yq.travel.agent.planning;

import com.yq.travel.agent.common.AgentFailure;
import com.yq.travel.agent.weather.WeatherTools;
import com.yq.travel.entity.dto.visitor.Reply;
import com.yq.travel.framework.exception.VisitorException;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** 记录本次提问用了几次模型和工具、工具有没有出错、生成了哪张预览卡。下次提问重新记录。 */
@Slf4j
final class TravelTurn {

    private static final int MAX_TOOL_CALLS = 8;

    // 行程编排可能在另一条线程里调用模型。用原子变量计数，不等待外层工具释放 guard 的锁。
    private final AtomicInteger modelCalls = new AtomicInteger();

    private final AtomicReference<String> guidePurpose = new AtomicReference<>();

    private int calls;

    private RuntimeException failure;

    private Reply card;

    /** 给本次提问中的每次模型调用编号，供日志使用。模型和工具的次数限制另算。 */
    int nextModelCall() {
        return modelCalls.incrementAndGet();
    }

    /** 记下 searchGuide 实际查到了什么，下一次调用模型时用它标注日志用途。 */
    void guideReturned(String purpose) {
        guidePurpose.set(purpose);
    }

    String consumeGuidePurpose() {
        return guidePurpose.getAndSet(null);
    }

    /**
     * 执行工具前检查次数。执行失败时记下原始异常，只给模型固定提示，不发送异常详情。
     *
     * @param tool 由白名单工具提供的固定名称
     * @param cacheHit 在本轮工具锁内检查是否已有可复用的结果
     * @param operation 本次只读查询或预览生成操作
     * @return 可发给模型的工具内容，失败时只给出固定提示
     */
    synchronized String guard(String tool, BooleanSupplier cacheHit, Supplier<String> operation) {
        String type = switch (tool) {
            case WeatherTools.CURRENT, WeatherTools.FORECAST, WeatherTools.RANGE -> "天气 MCP 工具";
            default -> "本地工具";
        };
        if (failure == null) {
            long started = System.nanoTime();
            try {
                // 复用查过的结果不占用工具次数，但调用模型的次数仍然照算。
                boolean cached = cacheHit.getAsBoolean();
                if (!cached && ++calls > MAX_TOOL_CALLS) {
                    log.warn("{} {} 被拒绝，本轮已达到{}次非缓存工具执行上限", type, tool, MAX_TOOL_CALLS);
                    throw new VisitorException(429, "本次查询过多，请缩小范围后重试。");
                }
                if (cached) {
                    log.info("{} {}（{}）复用本轮缓存，不重复查询", type, tool, purpose(tool));
                } else {
                    log.info("开始执行{} {}（{}），本轮第{}次工具执行，上限{}次", type, tool, purpose(tool), calls, MAX_TOOL_CALLS);
                }
                String result = operation.get();
                log.info("{} {} {}，耗时{}ms", type, tool, cached ? "已返回缓存结果" : "执行结束",
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                return result;
            } catch (RuntimeException ex) {
                AgentFailure error = AgentFailure.from(ex);
                log.warn("{} {}（{}）执行失败，原因：{}，异常类型={}，耗时{}ms", type, tool, purpose(tool),
                        error.reason(), error.type(),
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                failure = ex;
            }
        } else {
            log.warn("跳过{} {}，本轮已有工具执行失败", type, tool);
        }
        return "工具未能完成，请停止本次操作。";
    }

    /**
     * 使用本地白名单中的固定名称解释工具职责，不把模型提供的参数当作日志打印。
     *
     * @param tool 注册到 HarnessAgent 的白名单工具名
     * @return 中文用途，具体远程调用由相应客户端另行记录
     */
    private static String purpose(String tool) {
        return switch (tool) {
            case WeatherTools.CURRENT, WeatherTools.FORECAST, WeatherTools.RANGE -> "查询天气";
            case "searchGuide" -> "检索攻略与地点";
            case "placeDetail" -> "查询地点详情";
            case "searchNearby" -> "搜索周边地点";
            case "queryTransit" -> "查询公交路线";
            case "planTrip" -> "生成或调整行程";
            case "rememberPreference" -> "生成偏好预览";
            case "quoteBudget" -> "核算行程预算";
            default -> "未识别的工具";
        };
    }

    /**
     * 把工具生成的预览卡留给 TravelAgent。一次提问只能生成一张预览卡，不能用第二张覆盖第一张。
     *
     * @param tool 预览工具名
     * @param build 生成卡片的业务操作
     * @return 交给框架直接返回的卡片正文
     */
    String preview(String tool, Supplier<Reply> build) {
        return guard(tool, () -> false, () -> {
            if (card != null) {
                log.warn("跳过本地工具 {} 的预览生成，本轮已经存在预览，禁止覆盖", tool);
                throw new VisitorException(422, "请一次只提交一个行程或偏好变更。");
            }
            card = build.get();
            return card.text();
        });
    }

    /**
     * 工具出错就抛出之前记录的异常，避免把错误提示当成答案。没有出错才返回预览卡。
     *
     * @return 已校验的行程、账单或偏好预览；纯查询返回 null
     */
    synchronized Reply result() {
        if (failure != null) {
            throw failure;
        }
        return card;
    }

}
