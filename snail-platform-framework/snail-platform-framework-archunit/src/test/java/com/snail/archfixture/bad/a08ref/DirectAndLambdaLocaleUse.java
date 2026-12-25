package com.snail.archfixture.bad.a08ref;

import java.util.Locale;

public class DirectAndLambdaLocaleUse {

    public void direct() {
        Locale.setDefault(Locale.FRANCE);
    }

    public Runnable lambda() {
        return () -> Locale.setDefault(Locale.GERMANY);
    }
}
