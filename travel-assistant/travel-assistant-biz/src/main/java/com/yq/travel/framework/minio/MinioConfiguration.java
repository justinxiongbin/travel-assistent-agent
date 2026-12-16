package com.yq.travel.framework.minio;

import com.yq.travel.framework.storage.StorageHttp;
import io.minio.MinioClient;
import lombok.Data;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConditionalOnBean(MinioProperties.class)
public class MinioConfiguration {

    @Bean
    public MinioClient minioClient(MinioProperties minioProperties) {
        var builder = MinioClient.builder()
                .endpoint(minioProperties.getEndpoint())
                .credentials(minioProperties.getAccessKey(), minioProperties.getSecretKey());
        String size = System.getenv("TRAVEL_ASSISTANT_STORAGE_WRITE_SIZE");
        if (size != null && !size.isBlank() && !"0".equals(size)) {
            builder.httpClient(StorageHttp.builder().build(), true);
        }
        return builder.build();
    }

}
