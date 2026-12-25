package com.snail.archfixture.bad.a03.purchase.application;

import com.snail.archfixture.bad.a03.sales.domain.SalesOrder;
import com.snail.archfixture.bad.a03.sales.infrastructure.SalesInternal;
import com.snail.archfixture.bad.a03.sales.starter.SalesStarter;

public class BadPurchaseApp {

    public SalesOrder domain;

    public SalesInternal internal;

    public SalesStarter starter;
}
