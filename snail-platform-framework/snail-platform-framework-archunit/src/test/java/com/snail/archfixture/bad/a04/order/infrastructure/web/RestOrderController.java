package com.snail.archfixture.bad.a04.order.infrastructure.web;

import com.snail.archfixture.bad.a04.order.application.OrderApp;
import com.snail.archfixture.bad.a04.order.application.repository.OrderRepository;
import com.snail.archfixture.bad.a04.order.domain.OrderAggregate;
import com.snail.archfixture.bad.a04.order.infrastructure.OrderInfrastructure;
import com.snail.archfixture.bad.a04.order.infrastructure.persistence.OrderMapper;
import org.springframework.web.bind.annotation.Controller;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RestOrderController {

    public OrderApp app;

    public OrderAggregate aggregate;

    public OrderInfrastructure infrastructure;

    public OrderMapper mapper;

    public OrderRepository repository;
}

@Controller
class LegacyOrderController {

    public OrderAggregate aggregate;
}
