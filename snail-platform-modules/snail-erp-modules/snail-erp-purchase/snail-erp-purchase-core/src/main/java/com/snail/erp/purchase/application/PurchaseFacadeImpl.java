package com.snail.erp.purchase.application;

import com.snail.erp.purchase.api.dto.PurchaseOrderDto;
import com.snail.erp.purchase.api.facade.PurchaseFacade;
import java.util.List;
import java.util.Optional;

/**
 * {@link PurchaseFacade} 契约的进程内实现。
 *
 * <p>仅做委托：业务逻辑全部在 {@link PurchaseOrderService} 中，
 * Facade 保持薄层，便于将来替换为远程代理。</p>
 */
public class PurchaseFacadeImpl implements PurchaseFacade {

    /** 采购单应用服务，实际业务入口。 */
    private final PurchaseOrderService orderService;

    /**
     * 构造 Facade 实现。
     *
     * @param orderService 采购单应用服务
     */
    public PurchaseFacadeImpl(PurchaseOrderService orderService) {
        this.orderService = orderService;
    }

    /**
     * 创建采购单草稿，委托应用服务完成校验与落库。
     *
     * @param supplierName 供应商名称
     * @param remark       备注说明
     * @return 创建后的采购单
     */
    @Override
    public PurchaseOrderDto createOrder(String supplierName, String remark) {
        return orderService.createOrder(supplierName, remark);
    }

    /**
     * 按单据编号查询，委托应用服务。
     *
     * @param code 单据编号
     * @return 命中时返回采购单，否则返回空
     */
    @Override
    public Optional<PurchaseOrderDto> findOrderByCode(String code) {
        return orderService.findOrderByCode(code);
    }

    /**
     * 查询全部采购单，委托应用服务。
     *
     * @return 采购单列表
     */
    @Override
    public List<PurchaseOrderDto> listOrders() {
        return orderService.listOrders();
    }

    /**
     * 提交采购单，委托应用服务完成状态流转。
     *
     * @param code 单据编号
     * @return 提交后的采购单
     */
    @Override
    public PurchaseOrderDto submitOrder(String code) {
        return orderService.submitOrder(code);
    }
}
