package com.snail.erp.common.infrastructure.file.storage;

import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.api.file.DownloadDisposition;
import com.snail.erp.common.application.file.ObjectHead;
import com.snail.erp.common.application.file.ObjectStoragePort;
import com.snail.platform.framework.core.error.BizException;
import java.time.Duration;

/**
 * 未启用对象存储时的占位实现：仅依赖存储的操作抛出 COMMON_FILE_STORAGE_UNAVAILABLE，
 * 元数据查询与绑定等不依赖存储的接口不受影响。
 */
public class UnavailableObjectStorage implements ObjectStoragePort {

    /** 构造不可用异常。 */
    private BizException unavailable() {
        return new BizException(CommonErrorCode.COMMON_FILE_STORAGE_UNAVAILABLE);
    }

    /** 生成上传地址时拒绝。 */
    @Override
    public String presignPut(String key, String contentType, long maxSize, Duration ttl) {
        throw unavailable();
    }

    /** 生成下载地址时拒绝。 */
    @Override
    public String presignGet(String key, String downloadFileName, DownloadDisposition disposition, Duration ttl) {
        throw unavailable();
    }

    /** 查询对象元数据时拒绝。 */
    @Override
    public ObjectHead head(String key) {
        throw unavailable();
    }

    /** 读取对象前缀时拒绝。 */
    @Override
    public byte[] readPrefix(String key, int maxBytes) {
        throw unavailable();
    }

    /** 读取对象内容时拒绝。 */
    @Override
    public byte[] readBytes(String key, long maxBytes) {
        throw unavailable();
    }

    /** 删除对象时拒绝。 */
    @Override
    public void delete(String key) {
        throw unavailable();
    }

    /** 返回存储桶时拒绝。 */
    @Override
    public String bucket() {
        throw unavailable();
    }
}
