package com.snail.erp.purchase.web;

import com.snail.erp.purchase.api.dto.PurchaseOrderDto;
import com.snail.erp.purchase.application.PurchaseOrderService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 采购单 REST 控制器，暴露 /purchase/orders 接口。
 *
 * <p>控制器只做协议适配：参数绑定与响应状态码，业务校验全部在应用服务。</p>
 */
@RestController
@RequestMapping("/purchase/orders")
public class PurchaseOrderController {

    /** 采购单应用服务，业务入口。 */
    private final PurchaseOrderService orderService;

    /**
     * 构造控制器。
     *
     * @param orderService 采购单应用服务
     */
    public PurchaseOrderController(PurchaseOrderService orderService) {
        this.orderService = orderService;
    }

    /**
     * 创建采购单草稿。
     *
     * <p>请求体仅含 supplierName 与 remark，编号由通用支撑服务生成。</p>
     *
     * @param request 创建请求体
     * @return 201 与创建后的采购单
     */
    @PostMapping
    public ResponseEntity<PurchaseOrderDto> create(@RequestBody CreateOrderRequest request) {
        // 委托应用服务创建草稿
        PurchaseOrderDto created = orderService.createOrder(request.supplierName(), request.remark());
        // 创建成功返回 201
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * 按单据编号查询。
     *
     * @param code 单据编号
     * @return 200 与采购单，或 404
     */
    @GetMapping("/{code}")
    public ResponseEntity<PurchaseOrderDto> getByCode(@PathVariable String code) {
        // 查无此单返回 404
        return orderService.findOrderByCode(code)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * 查询全部采购单。
     *
     * @return 200 与采购单列表
     */
    @GetMapping
    public List<PurchaseOrderDto> list() {
        return orderService.listOrders();
    }

    /**
     * 提交采购单。
     *
     * @param code 单据编号
     * @return 200 与提交后的采购单
     */
    @PostMapping("/{code}/submit")
    public PurchaseOrderDto submit(@PathVariable String code) {
        return orderService.submitOrder(code);
    }

    /**
     * 创建采购单的请求体。
     *
     * @param supplierName 供应商名称，必填
     * @param remark       备注说明，可空
     */
    public record CreateOrderRequest(String supplierName, String remark) {
    }
}
