package com.snail.erp.common.api.id;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * 取号预览请求。
 *
 * @param count 预览数量，1-10
 */
public record PreviewNumberRequest(@Min(1) @Max(10) Integer count) {
}
