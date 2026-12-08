/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.benchmarks;

import dev.handlebarsjava.Helper;
import dev.handlebarsjava.TemplateBlock;

@Helper.Provider
public class StockHelper {
    public static CharSequence even(
            int index, @Helper.Context StocksModel.Stock stock, TemplateBlock fn, TemplateBlock inverse) {
        return ((index + 1) % 2 == 0) ? fn.apply(stock) : inverse.apply(stock);
    }
}
