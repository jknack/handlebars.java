/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.benchmarks;

import java.util.ArrayList;
import java.util.List;

/** StockTests fixture, kept independent of the test harness and its dependencies. */
public record StocksModel(List<StocksModel.Stock> items) {
    public static StocksModel create(boolean utf8) {
        var items = new ArrayList<Stock>();
        items.add(new Stock("Adobe Systems", "Adobe Systems Inc.", "http://www.adobe.com", "ADBE", 39.26, 0.13, 0.33));
        items.add(new Stock(
                "Advanced Micro Devices",
                "Advanced Micro Devices Inc.",
                "http://www.amd.com",
                "AMD",
                16.22,
                0.17,
                1.06));
        items.add(new Stock("Amazon.com", "Amazon.com Inc", "http://www.amazon.com", "AMZN", 36.85, -0.23, -0.62));
        items.add(new Stock("Apple", "Apple Inc.", "http://www.apple.com", "AAPL", 85.38, -0.87, -1.01));
        items.add(new Stock("BEA Systems", "BEA Systems Inc.", "http://www.bea.com", "BEAS", 12.46, 0.09, 0.73));
        items.add(new Stock("CA", "CA, Inc.", "http://www.ca.com", "CA", 24.66, 0.38, 1.57));
        items.add(new Stock("Cisco Systems", "Cisco Systems Inc.", "http://www.cisco.com", "CSCO", 26.35, 0.13, 0.5));
        items.add(new Stock("Dell", "Dell Corp.", "http://www.dell.com/", "DELL", 23.73, -0.42, -1.74));
        items.add(new Stock("eBay", "eBay Inc.", "http://www.ebay.com", "EBAY", 31.65, -0.8, -2.47));
        items.add(new Stock("Google", "Google Inc.", "http://www.google.com", "GOOG", 495.84, 7.75, 1.59));
        items.add(new Stock("Hewlett-Packard", "Hewlett-Packard Co.", "http://www.hp.com", "HPQ", 41.69, -0.02, -0.05));
        items.add(new Stock(
                "IBM", "International Business Machines Corp.", "http://www.ibm.com", "IBM", 97.45, -0.06, -0.06));
        items.add(new Stock("Intel", "Intel Corp.", "http://www.intel.com", "INTC", 20.53, -0.07, -0.34));
        items.add(new Stock(
                "Juniper Networks", "Juniper Networks, Inc", "http://www.juniper.net/", "JNPR", 18.96, 0.5, 2.71));
        items.add(new Stock("Microsoft", "Microsoft Corp", "http://www.microsoft.com", "MSFT", 30.6, 0.15, 0.49));
        items.add(new Stock("Oracle", "Oracle Corp.", "http://www.oracle.com", "ORCL", 17.15, 0.17, 1.1));
        items.add(new Stock("SAP", "SAP AG", "http://www.sap.com", "SAP", 46.2, -0.16, -0.35));
        items.add(new Stock(
                "Seagate Technology", "Seagate Technology", "http://www.seagate.com/", "STX", 27.35, -0.36, -1.3));
        items.add(new Stock(
                "Sun Microsystems", "Sun Microsystems Inc.", "http://www.sun.com", "SUNW", 6.33, -0.01, -0.16));
        items.add(new Stock("Yahoo", "Yahoo! Inc.", "http://www.yahoo.com", "YHOO", 28.04, -0.17, -0.6));
        if (utf8) {
            items.add(new Stock("\u30c8\u30e8\u30bf", "Toyota", "http://www.toyota.com", "TM", 141.40, -0.17, -0.6));
            items.add(new Stock(
                    "\u817e\u8baf", "Tencent", "https://www.tencent.com/en-us/", "TCEHY", 44.17, -0.17, -0.6));
        }
        return new StocksModel(List.copyOf(items));
    }

    public static class Stock {
        private final String name;
        private final String name2;
        private final String url;
        private final String symbol;
        private final double price;
        private final double change;
        private final double ratio;

        public Stock(String name, String name2, String url, String symbol, double price, double change, double ratio) {
            this.name = name;
            this.name2 = name2;
            this.url = url;
            this.symbol = symbol;
            this.price = price;
            this.change = change;
            this.ratio = ratio;
        }

        public String getName() {
            return name;
        }

        public String getName2() {
            return name2;
        }

        public String getUrl() {
            return url;
        }

        public String getSymbol() {
            return symbol;
        }

        public double getPrice() {
            return price;
        }

        public double getChange() {
            return change;
        }

        public double getRatio() {
            return ratio;
        }
    }
}
