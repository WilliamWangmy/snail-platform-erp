package com.snail.archfixture.bad.a08ref;

import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class MethodReferenceLocaleUse {

    public Consumer<Locale> oneArg() {
        return Locale::setDefault;
    }

    public BiConsumer<Locale.Category, Locale> twoArg() {
        return Locale::setDefault;
    }
}
