package com.snail.archfixture.bad.a04inherit.order.web;

import com.snail.archfixture.bad.a04inherit.order.domain.OrderAggregate;
import org.springframework.stereotype.Component;

@Component
public class InheritedController extends AbstractInheritedController {

    public OrderAggregate aggregate;
}
