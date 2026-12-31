package com.snail.erp.common.infrastructure.client;

import com.snail.erp.common.api.client.IdClient;
import com.snail.erp.common.api.id.IssuedNumber;
import com.snail.erp.common.application.id.IdService;
import java.util.List;

/**
 * 本地调用模式的取号业务客户端适配器：直接委托同进程编号应用服务，不经过 HTTP。
 */
public class IdLocalClientAdapter implements IdClient {

    /** 编号应用服务。 */
    private final IdService idService;

    /**
     * 构造本地取号客户端。
     *
     * @param idService 编号应用服务
     */
    public IdLocalClientAdapter(IdService idService) {
        this.idService = idService;
    }

    /** 按规则取下一个编号。 */
    @Override
    public IssuedNumber next(String ruleCode) {
        return idService.next(ruleCode);
    }

    /** 原子预取一批连续编号。 */
    @Override
    public List<IssuedNumber> batchNext(String ruleCode, int count) {
        return idService.batchNext(ruleCode, count);
    }
}
