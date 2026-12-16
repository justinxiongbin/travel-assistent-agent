package com.yq.travel.api;

import com.yq.travel.datasource.DataSourceConfiguration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.data.redis.autoconfigure.DataRedisRepositoriesAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/** 复用 biz 数据源与事务，不加载后台安全链、定时任务或权限预热。 */
@Slf4j
@SpringBootApplication(
        scanBasePackages = {"com.yq.travel.api", "com.yq.travel.agent", "com.yq.travel.service.visitor"},
        exclude = {DataSourceAutoConfiguration.class, DataRedisRepositoriesAutoConfiguration.class})
@EnableTransactionManagement
@Import(DataSourceConfiguration.class)
public class ApiApplication {

    /**
     * 启动独立游客 API，加载行程助手和游客业务服务。
     *
     * @param args 传递给 Spring Boot 的启动参数
     */
    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(ApiApplication.class, args);
        // 仅记录实际启用的环境名称，不输出可能携带凭据的启动参数。
        log.info("travel-assistant-api 启动成功，启用环境={}",
                String.join(",", context.getEnvironment().getActiveProfiles()));
    }

}
