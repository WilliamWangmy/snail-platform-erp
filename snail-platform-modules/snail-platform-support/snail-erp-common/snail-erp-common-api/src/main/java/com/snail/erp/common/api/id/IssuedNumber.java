package com.snail.erp.common.api.id;

/**
 * 一次取号结果。
 *
 * @param ruleCode 规则编码
 * @param number 按规则渲染后的最终编号
 * @param cycleKey 序列所属重置周期键，NONE 周期为空字符串
 * @param sequence 当前周期内的序列值
 */
public record IssuedNumber(String ruleCode, String number, String cycleKey, Long sequence) {
}
