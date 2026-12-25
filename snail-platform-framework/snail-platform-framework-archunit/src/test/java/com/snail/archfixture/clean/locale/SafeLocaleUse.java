package com.snail.archfixture.clean.locale;

import java.util.Locale;

public final class SafeLocaleUse {

    private SafeLocaleUse() {
    }

    public static String currentLanguage() {
        return Locale.getDefault().toLanguageTag();
    }
}
