package com.snail.archfixture.bad.a08;

import java.util.Locale;

public class BadLocaleUse {

    public void setDefaultLocale() {
        Locale.setDefault(Locale.ENGLISH);
    }

    public void setDefaultLocaleForCategory() {
        Locale.setDefault(Locale.Category.FORMAT, Locale.ENGLISH);
    }

    public Locale readDefaultLocale() {
        return Locale.getDefault();
    }
}
