package com.snail.archfixture.bad.a02.order.api;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.snail.archfixture.bad.a02.order.infrastructure.entity.OrderEntity;
import com.snail.archfixture.bad.a02.order.infrastructure.persistence.OrderRecordMapper;
import jakarta.servlet.http.HttpServlet;

public class LeakyApi {

    public OrderRecordMapper mapper;

    public OrderEntity entity;

    public HttpServlet servlet;

    public MybatisPlusInterceptor interceptor;
}
