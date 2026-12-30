package com.snail.erp.common.api.notify;

import java.util.Map;

/**
 * 模板预览请求：按示例变量严格渲染，不创建消息、不发送。
 *
 * @param locale 请求语言，空时使用默认语言；按模板回退
 * @param variables 示例变量映射
 */
public record PreviewTemplateRequest(String locale, Map<String, Object> variables) {
}
