package com.snail.erp.purchase.api.dto;

/**
 * 采购单数据传输对象。
 *
 * <p>语言无关的模块间传输载体：单据编号由通用支撑服务的编号服务生成，
 * 调用方创建时无需提供。</p>
 *
 * @param id           数据库主键，创建后由数据库回填
 * @param code         单据编号，全局唯一
 * @param supplierName 供应商名称
 * @param remark       备注说明，可为空
 * @param status       单据状态：DRAFT（草稿）/ SUBMITTED（已提交）
 */
public record PurchaseOrderDto(
        Long id,
        String code,
        String supplierName,
        String remark,
        String status) {
}
