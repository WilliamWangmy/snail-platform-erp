package com.snail.archfixture.bad.a06.order.application;

import org.springframework.transaction.annotation.Transactional;

public class TransactionBoundaryUseCase {

    @Transactional(transactionManager = "wmsTransactionManager")
    public void foreignManager() {
    }

    @Transactional("purchaseTransactionManager")
    public void ownManager() {
    }

    @Transactional(transactionManager = "transactionManager")
    public void defaultManager() {
    }
}
