package com.yq.travel.agent;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;

import java.util.stream.Collectors;

/** 只收集本次测试的 Agent 业务日志，关闭时恢复原来的日志输出。 */
public final class AgentLogCapture implements AutoCloseable {

    private final Logger logger = (Logger) LoggerFactory.getLogger("com.yq.travel.agent");

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    /** 在执行被测流程前开始捕获。 */
    public AgentLogCapture() {
        appender.start();
        logger.addAppender(appender);
    }

    /**
     * 读取已格式化的业务日志，与控制台实际占位符替换规则保持一致。
     *
     * @return 按记录顺序拼接的日志
     */
    public String messages() {
        return appender.list.stream().map(ILoggingEvent::getFormattedMessage).collect(Collectors.joining("\n"));
    }

    /** 移除当前测试注册的输出器，避免影响后续测试。 */
    @Override
    public void close() {
        logger.detachAppender(appender);
        appender.stop();
    }

}
