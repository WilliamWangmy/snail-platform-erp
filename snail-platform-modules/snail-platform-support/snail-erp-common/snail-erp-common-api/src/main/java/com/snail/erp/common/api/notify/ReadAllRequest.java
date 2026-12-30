package com.snail.erp.common.api.notify;

/**
 * 全部已读请求。
 *
 * @param category 可选通知分类，限定只读该分类下的未读消息
 */
public record ReadAllRequest(String category) {
}
