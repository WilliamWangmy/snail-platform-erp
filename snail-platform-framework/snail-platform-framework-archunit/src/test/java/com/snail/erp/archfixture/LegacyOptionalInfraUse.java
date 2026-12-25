package com.snail.erp.archfixture;

import com.alibaba.nacos.client.NacosClient;
import org.apache.rocketmq.spring.core.RocketMQTemplate;

public class LegacyOptionalInfraUse {

    public NacosClient nacos;

    public RocketMQTemplate rocketMq;
}
