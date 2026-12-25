package com.snail.archfixture.bad.a06tx.shared;

import org.springframework.transaction.annotation.Transactional;

@Transactional(transactionManager = "wmsTransactionManager")
public abstract class SharedClassTxBase {
}
