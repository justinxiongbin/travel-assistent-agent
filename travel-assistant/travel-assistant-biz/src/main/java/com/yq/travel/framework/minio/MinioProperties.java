package com.yq.travel.framework.minio;

import lombok.Data;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "minio")
@ConditionalOnProperty(prefix = "minio", name = "enabled", havingValue = "true")
public class MinioProperties {

    private String endpoint;
    private String accessKey;
    private String secretKey;

    /** 文件公开访问 URL 前缀，如 https://api.example.com/minio */
    private String publicUrl;

}
