package com.yq.travel.backend;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.data.redis.autoconfigure.DataRedisRepositoriesAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@Slf4j
@SpringBootApplication(scanBasePackages = "com.yq.travel",
        exclude = {DataSourceAutoConfiguration.class, DataRedisRepositoriesAutoConfiguration.class})
@EnableScheduling // 开启定时任务
@EnableTransactionManagement //开启事务
@EnableAspectJAutoProxy //开启AOP
public class BackendApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext ctx = SpringApplication.run(BackendApplication.class, args);
        String[] activeProfiles = ctx.getEnvironment().getActiveProfiles();
        String profile = String.join(",", activeProfiles);
        log.info("travel-assistant-backend 启用profile:【{}】--load success", profile);
    }
}
