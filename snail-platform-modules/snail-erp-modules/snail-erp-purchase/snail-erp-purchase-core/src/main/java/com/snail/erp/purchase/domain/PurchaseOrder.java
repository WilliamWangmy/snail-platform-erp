package com.snail.erp.purchase.domain;

/**
 * 采购单领域模型。
 *
 * <p>单据生命周期：DRAFT（创建）→ SUBMITTED（提交）。
 * 编号由通用支撑服务的编号服务生成，模块内不自产编号。</p>
 *
 * @param id           数据库主键
 * @param code         单据编号，全局唯一
 * @param supplierName 供应商名称
 * @param remark       备注说明，可为空
 * @param status       单据状态：DRAFT / SUBMITTED
 */
public record PurchaseOrder(
        Long id,
        String code,
        String supplierName,
        String remark,
        String status) {

    /** 草稿状态常量：新建单据的初始状态。 */
    public static final String STATUS_DRAFT = "DRAFT";

    /** 已提交状态常量：单据流转的目标状态。 */
    public static final String STATUS_SUBMITTED = "SUBMITTED";
}
