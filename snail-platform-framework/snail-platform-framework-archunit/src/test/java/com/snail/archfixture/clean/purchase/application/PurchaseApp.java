package com.snail.archfixture.clean.purchase.application;

import com.snail.archfixture.clean.purchase.domain.PurchaseOrder;
import com.snail.archfixture.clean.purchase.domain.PurchaseRepository;
import com.snail.archfixture.clean.purchase.infrastructure.PersistenceHelper;
import com.snail.archfixture.clean.sales.api.SalesView;
import com.snail.archfixture.clean.wms.wms.api.WmsLocalContract;
import org.springframework.transaction.annotation.Transactional;

public class PurchaseApp {

    public PurchaseOrder order;

    public PurchaseRepository repository;

    public PersistenceHelper helper;

    public SalesView salesView;

    public WmsLocalContract wmsLocalContract;

    @Transactional("purchaseTransactionManager")
    public void approve() {
    }
}
