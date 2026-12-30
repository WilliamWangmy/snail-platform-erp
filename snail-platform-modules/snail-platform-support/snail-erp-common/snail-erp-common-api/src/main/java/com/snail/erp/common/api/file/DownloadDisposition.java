package com.snail.erp.common.api.file;

/**
 * 预签名下载响应的 Content-Disposition 策略，仅影响响应头，不改变对象访问权限。
 */
public enum DownloadDisposition {
    /** 浏览器内联预览。 */
    INLINE("inline"),
    /** 作为附件下载。 */
    ATTACHMENT("attachment");

    /** 对外小写取值。 */
    private final String value;

    DownloadDisposition(String value) {
        this.value = value;
    }

    /**
     * 返回对外小写取值。
     *
     * @return inline 或 attachment
     */
    public String value() {
        return value;
    }
}
