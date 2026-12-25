package com.snail.archfixture.bad.a07.purchase.application;

import com.alibaba.nacos.client.NacosClient;
import org.apache.apisix.client.ApisixClient;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

public class BadPurchaseApp {

    public NacosClient nacos;

    public RocketMQTemplate rocketMq;

    public RabbitTemplate rabbit;

    public ApisixClient apisix;
}
