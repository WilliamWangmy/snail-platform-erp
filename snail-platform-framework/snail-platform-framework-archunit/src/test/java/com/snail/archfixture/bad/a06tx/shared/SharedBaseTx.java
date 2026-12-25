package com.snail.archfixture.bad.a06tx.shared;

import org.springframework.transaction.annotation.Transactional;

public abstract class SharedBaseTx {

    @Transactional(transactionManager = "wmsTransactionManager")
    public void inheritedForeignManager() {
    }

    @Transactional("wmsTransactionManager")
    public void inheritedForeignValueAlias() {
    }

    @Transactional("purchaseTransactionManager")
    public void inheritedOwnManager() {
    }

    @Transactional(transactionManager = "transactionManager")
    public void inheritedDefaultManager() {
    }
}
