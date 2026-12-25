package com.snail.archfixture.bad.a04inherit.order.web;

import com.snail.archfixture.bad.a04inherit.order.infrastructure.OrderInfrastructure;
import org.springframework.stereotype.Component;

@Component
public class InterfaceInheritedController implements ControllerContract {

    public OrderInfrastructure infrastructure;
}
