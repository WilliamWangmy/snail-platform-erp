package com.snail.archfixture.bad.a06tx.shared;

import org.springframework.transaction.annotation.Transactional;

public interface SharedTxContract {

    @Transactional(transactionManager = "wmsTransactionManager")
    void contractForeignManager();

    @Transactional("wmsTransactionManager")
    void contractForeignValueAlias();

    @Transactional("purchaseTransactionManager")
    void contractOwnManager();
}
