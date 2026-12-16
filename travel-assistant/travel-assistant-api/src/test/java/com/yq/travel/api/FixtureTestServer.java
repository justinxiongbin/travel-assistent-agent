package com.yq.travel.api;

import org.springframework.boot.SpringApplication;

/** 仅用于客户端契约测试；显式覆盖开发机配置，防止写入业务库。 */
public final class FixtureTestServer {

    private FixtureTestServer() {
    }

    public static void main(String[] args) {
        new SpringApplication(ApiApplication.class, LocalProviders.class).run(
                "--TRAVEL_ASSISTANT_AMAP_WEB_KEY=",
                "--TRAVEL_ASSISTANT_VISITOR_AI_ENABLED=true",
                "--spring.profiles.active=test,fixture",
                "--server.address=127.0.0.1",
                "--server.port=18001",
                "--spring.datasource.url=jdbc:h2:mem:api;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "--spring.datasource.username=sa",
                "--spring.datasource.password=",
                "--spring.datasource.driver-class-name=org.h2.Driver",
                "--spring.sql.init.mode=always",
                "--spring.sql.init.schema-locations=classpath:api-h2.sql",
                "--TRAVEL_ASSISTANT_QDRANT_ENABLED=false",
                "--TRAVEL_ASSISTANT_AI_MODEL=none",
                "--TRAVEL_ASSISTANT_AI_EMBEDDING_PROVIDER=none",
                "--TRAVEL_ASSISTANT_MCP_URL=http://127.0.0.1:1/mcp");
    }

}
