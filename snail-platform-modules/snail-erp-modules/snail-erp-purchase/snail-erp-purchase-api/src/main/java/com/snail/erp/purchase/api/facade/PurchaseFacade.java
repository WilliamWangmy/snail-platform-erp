package com.snail.erp.purchase.api.facade;

import com.snail.erp.purchase.api.dto.PurchaseOrderDto;
import java.util.List;
import java.util.Optional;

/**
 * 采购管理系统——采购单契约。
 *
 * <p>模块间同步调用的进程内契约：BFF 聚合层与其他业务模块通过本接口
 * 操作采购单，不得直接访问采购模块的内部实现。远程调用形态下由该契约
 * 生成对应的 Feign 接口。</p>
 */
public interface PurchaseFacade {

    /**
     * 创建采购单草稿。
     *
     * <p>单据编号由通用支撑服务的编号服务自动生成，状态为 DRAFT。</p>
     *
     * @param supplierName 供应商名称，不得为空白
     * @param remark       备注说明，可为空
     * @return 创建后的采购单（含回填主键与生成的编号）
     * @throws IllegalArgumentException 供应商名称为空白时抛出
     */
    PurchaseOrderDto createOrder(String supplierName, String remark);

    /**
     * 按单据编号查询采购单。
     *
     * @param code 单据编号
     * @return 命中时返回采购单，否则返回空
     */
    Optional<PurchaseOrderDto> findOrderByCode(String code);

    /**
     * 查询全部采购单，按创建顺序返回。
     *
     * @return 采购单列表，无数据时返回空列表
     */
    List<PurchaseOrderDto> listOrders();

    /**
     * 提交采购单：状态由 DRAFT 变更为 SUBMITTED。
     *
     * @param code 单据编号
     * @return 提交后的采购单
     * @throws IllegalStateException 单据不存在或状态不是 DRAFT 时抛出
     */
    PurchaseOrderDto submitOrder(String code);
}
