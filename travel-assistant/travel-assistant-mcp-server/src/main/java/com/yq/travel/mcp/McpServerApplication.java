package com.yq.travel.mcp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@ConfigurationPropertiesScan
@SpringBootApplication(proxyBeanMethods = false)
public class McpServerApplication {

    /**
     * 启动独立的 Spring AI 天气 MCP 服务并绑定本地配置。
     *
     * @param args Spring Boot 启动参数
     */
    public static void main(String[] args) {
        SpringApplication.run(McpServerApplication.class, args);
    }

}
