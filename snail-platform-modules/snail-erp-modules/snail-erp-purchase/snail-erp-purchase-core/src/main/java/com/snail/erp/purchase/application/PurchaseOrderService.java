package com.snail.erp.purchase.application;

import com.snail.erp.common.api.facade.NumberingFacade;
import com.snail.erp.purchase.api.dto.PurchaseOrderDto;
import com.snail.erp.purchase.domain.PurchaseOrder;
import com.snail.erp.purchase.infrastructure.PurchaseOrderRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/**
 * 采购单应用服务——业务校验与事务边界。
 *
 * <p>跨模块协作示范：单据编号通过 {@link NumberingFacade}（通用支撑服务的
 * 契约）生成，采购模块内部不自产编号。同一 JVM 内为本地 Facade 调用，
 * 拆分部署后切换为远程调用，本类代码不变。</p>
 */
public class PurchaseOrderService {

    /** 编号服务业务键：采购单的编号序列独立于其他单据类型。 */
    private static final String BIZ_KEY = "purchase-order";

    /** 采购单仓储。 */
    private final PurchaseOrderRepository repository;

    /** 通用支撑服务的编号契约（进程内实现或远程代理）。 */
    private final NumberingFacade numberingFacade;

    /**
     * 构造采购单应用服务。
     *
     * @param repository       采购单仓储
     * @param numberingFacade  编号服务契约
     */
    public PurchaseOrderService(PurchaseOrderRepository repository, NumberingFacade numberingFacade) {
        this.repository = repository;
        this.numberingFacade = numberingFacade;
    }

    /**
     * 创建采购单草稿：校验入参 → 生成编号 → 落库。
     *
     * <p>方法标记事务：编号生成（含序列更新）与单据插入在同一事务内完成。</p>
     *
     * @param supplierName 供应商名称，不得为空白
     * @param remark       备注说明，可为空
     * @return 创建后的采购单
     */
    @Transactional
    public PurchaseOrderDto createOrder(String supplierName, String remark) {
        // 供应商名称是业务必填项
        if (supplierName == null || supplierName.isBlank()) {
            throw new IllegalArgumentException("supplierName must not be blank");
        }
        // 编号由通用支撑服务生成，失败时整个事务回滚
        String code = numberingFacade.nextNumber(BIZ_KEY);
        // 落库为草稿状态
        PurchaseOrder saved = repository.insert(new PurchaseOrder(
                null, code, supplierName, remark, PurchaseOrder.STATUS_DRAFT));
        return toDto(saved);
    }

    /**
     * 按单据编号查询。
     *
     * @param code 单据编号
     * @return 命中时返回采购单，否则返回空
     */
    public Optional<PurchaseOrderDto> findOrderByCode(String code) {
        return repository.findByCode(code).map(this::toDto);
    }

    /**
     * 查询全部采购单。
     *
     * @return 采购单列表
     */
    public List<PurchaseOrderDto> listOrders() {
        return repository.findAll().stream().map(this::toDto).toList();
    }

    /**
     * 提交采购单：仅草稿状态可提交。
     *
     * <p>方法标记事务：状态校验与更新在同一事务内完成。</p>
     *
     * @param code 单据编号
     * @return 提交后的采购单
     */
    @Transactional
    public PurchaseOrderDto submitOrder(String code) {
        // 先取单据做状态校验
        PurchaseOrder order = repository.findByCode(code)
                .orElseThrow(() -> new IllegalStateException("purchase order not found: " + code));
        // 只有草稿可以提交，重复提交直接拒绝
        if (!PurchaseOrder.STATUS_DRAFT.equals(order.status())) {
            throw new IllegalStateException("purchase order is not in DRAFT status: " + code);
        }
        // 更新状态；影响行数为 0 属于并发删除等异常场景
        int updated = repository.updateStatus(code, PurchaseOrder.STATUS_SUBMITTED);
        if (updated != 1) {
            throw new IllegalStateException("purchase order update affected " + updated + " rows: " + code);
        }
        return toDto(new PurchaseOrder(order.id(), order.code(), order.supplierName(),
                order.remark(), PurchaseOrder.STATUS_SUBMITTED));
    }

    /**
     * 领域模型转 DTO。
     *
     * @param order 领域模型
     * @return 传输对象
     */
    private PurchaseOrderDto toDto(PurchaseOrder order) {
        return new PurchaseOrderDto(order.id(), order.code(), order.supplierName(),
                order.remark(), order.status());
    }
}
