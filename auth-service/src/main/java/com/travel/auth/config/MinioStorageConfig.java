package com.travel.auth.config;

import com.travel.common.storage.config.StorageProperties;
import com.travel.common.storage.service.MinioStorageService;
import com.travel.common.storage.service.StorageService;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MinioStorageConfig {

    @Bean
    @ConfigurationProperties(prefix = "minio")
    public StorageProperties storageProperties() {
        return new StorageProperties();
    }

    @Bean
    public StorageService storageService(StorageProperties storageProperties) {
        return new MinioStorageService(storageProperties);
    }
}
