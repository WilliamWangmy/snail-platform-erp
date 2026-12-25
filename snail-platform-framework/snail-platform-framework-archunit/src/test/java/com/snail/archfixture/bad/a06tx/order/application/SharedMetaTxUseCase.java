package com.snail.archfixture.bad.a06tx.order.application;

import com.snail.archfixture.bad.a06tx.shared.SharedWmsTx;

public class SharedMetaTxUseCase {

    @SharedWmsTx
    public void sharedMeta() {
    }
}
