package com.snail.platform.framework.cache.internal;

/**
 * 提供者健康快照，仅暴露是否可用及提供者类别。
 *
 * @param available 当前是否可用
 * @param provider 本地或 redis
 */
public record CacheHealth(boolean available, String provider) {
}
