package com.snail.erp.common.api.id;

import java.util.List;

/**
 * 取号预览响应，不落库不占用序列。
 *
 * @param samples 按序列升序的预览样例
 * @param note 预览口径说明
 */
public record PreviewNumberResponse(List<NumberSample> samples, String note) {
    /**
     * 固化样例列表防止调用方修改。
     */
    public PreviewNumberResponse {
        samples = samples == null ? List.of() : List.copyOf(samples);
    }
}
