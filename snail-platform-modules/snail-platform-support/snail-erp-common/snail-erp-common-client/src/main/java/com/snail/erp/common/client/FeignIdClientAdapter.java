package com.snail.erp.common.client;

import com.snail.erp.common.api.client.IdClient;
import com.snail.erp.common.api.id.IssuedNumber;
import java.util.List;

/**
 * 远程取号业务客户端：通过 OpenFeign 网关调用 common 服务并转换响应。
 */
public class FeignIdClientAdapter extends FeignCommonClientAdapter implements IdClient {

    /**
     * 构造远程取号客户端。
     *
     * @param gateway 远程网关
     */
    public FeignIdClientAdapter(CommonRemoteGateway gateway) {
        super(gateway);
    }

    @Override
    public IssuedNumber next(String ruleCode) {
        return unwrap(gateway().next(ruleCode));
    }

    @Override
    public List<IssuedNumber> batchNext(String ruleCode, int count) {
        return unwrap(gateway().batchNext(ruleCode, count));
    }
}
