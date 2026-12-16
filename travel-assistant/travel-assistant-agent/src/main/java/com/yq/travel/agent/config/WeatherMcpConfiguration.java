package com.yq.travel.agent.config;

import io.agentscope.core.tool.mcp.McpClientBuilder;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class WeatherMcpConfiguration {

    /** 创建连接配置但不发起握手。MCP 离线不应阻断登录、工作区或精确 FAQ。 */
    @Bean(destroyMethod = "close")
    public McpClientWrapper weatherClient(
            @Value("${TRAVEL_ASSISTANT_MCP_URL:http://127.0.0.1:8002/mcp}") String url) {
        return McpClientBuilder.create("weather")
                .streamableHttpTransport(url)
                .customizeStreamableHttpClient(builder -> builder.connectTimeout(Duration.ofSeconds(2)))
                .initializationTimeout(Duration.ofSeconds(3))
                .timeout(Duration.ofSeconds(9))
                .propagateMeta(false)
                .buildSync();
    }

}
