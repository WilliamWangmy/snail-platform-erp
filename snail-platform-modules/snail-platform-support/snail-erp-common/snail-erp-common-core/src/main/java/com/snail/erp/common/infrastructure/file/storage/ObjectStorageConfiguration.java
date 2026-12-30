package com.snail.erp.common.infrastructure.file.storage;

import com.snail.erp.common.application.file.ObjectStoragePort;
import com.snail.erp.common.config.CommonProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 对象存储装配：snail.common.file.storage.enabled=true 时装配 S3 适配器，否则装配不可用占位实现，
 * 保证未配置对象存储时应用仍可启动、元数据与绑定接口仍可用。
 */
@Configuration
public class ObjectStorageConfiguration {

    /**
     * 装配 S3 兼容对象存储适配器。
     *
     * @param properties common 配置
     * @return S3 适配器（返回具体类型以便容器推断 close 销毁方法）
     */
    @Bean
    @ConditionalOnProperty(prefix = "snail.common.file.storage", name = "enabled", havingValue = "true")
    public S3ObjectStorageAdapter s3ObjectStorage(CommonProperties properties) {
        return new S3ObjectStorageAdapter(properties.getFile().getStorage());
    }

    /**
     * 未启用存储时的占位实现。
     *
     * @return 不可用对象存储
     */
    @Bean
    @ConditionalOnMissingBean(ObjectStoragePort.class)
    public ObjectStoragePort unavailableObjectStorage() {
        return new UnavailableObjectStorage();
    }
}
