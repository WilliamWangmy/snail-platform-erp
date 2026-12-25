package com.snail.archfixture.bad.a01.purchase.api;

import com.snail.archfixture.bad.a01.purchase.application.PurchaseApp;
import com.snail.archfixture.bad.a01.sales.domain.SalesInternal;

public class LeakyApi {

    public PurchaseApp ownApplication;

    public SalesInternal foreignInternal;
}
