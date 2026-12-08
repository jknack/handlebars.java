/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;

import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.ArrayList;
import java.util.List;

public class StockTests {
    public static class Stock {

        private String name;

        private String name2;

        private String url;

        private String symbol;

        private double price;

        private double change;

        private double ratio;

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
            return this.name;
        }

        public String getName2() {
            return this.name2;
        }

        public String getUrl() {
            return this.url;
        }

        public String getSymbol() {
            return this.symbol;
        }

        public double getPrice() {
            return this.price;
        }

        public double getChange() {
            return this.change;
        }

        public double getRatio() {
            return this.ratio;
        }

        public static List<Stock> dummyItems() {
            List<Stock> items = new ArrayList<Stock>();
            items.add(new Stock(
                    "Adobe Systems", "Adobe Systems Inc.", "http://www.adobe.com", "ADBE", 39.26, 0.13, 0.33));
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
            items.add(
                    new Stock("Cisco Systems", "Cisco Systems Inc.", "http://www.cisco.com", "CSCO", 26.35, 0.13, 0.5));
            items.add(new Stock("Dell", "Dell Corp.", "http://www.dell.com/", "DELL", 23.73, -0.42, -1.74));
            items.add(new Stock("eBay", "eBay Inc.", "http://www.ebay.com", "EBAY", 31.65, -0.8, -2.47));
            items.add(new Stock("Google", "Google Inc.", "http://www.google.com", "GOOG", 495.84, 7.75, 1.59));
            items.add(new Stock(
                    "Hewlett-Packard", "Hewlett-Packard Co.", "http://www.hp.com", "HPQ", 41.69, -0.02, -0.05));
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
            if (Boolean.getBoolean("benchmark.utf8")) {
                // we need some non ascii/latin 1 characters
                items.add(new Stock("トヨタ", "Toyota", "http://www.toyota.com", "TM", 141.40, -0.17, -0.6));
                items.add(new Stock("腾讯", "Tencent", "https://www.tencent.com/en-us/", "TCEHY", 44.17, -0.17, -0.6));
            }

            return items;
        }
    }

    public record StocksModel(List<Stock> items) {}

    public static class StockHelper {
        public static CharSequence even(int index, Options options) {
            return ((index + 1) % 2 == 0) ? options.fn() : options.inverse();
        }
    }

    @HandlebarsTest
    public void check() {
        expectTemplate("""
                {{@model dev.handlebarsjava.StockTests$StocksModel}}
                <!DOCTYPE html>
                <html>
                <head>
                <title>Stock Prices</title>
                <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
                <meta http-equiv="Content-Style-Type" content="text/css" />
                <meta http-equiv="Content-Script-Type" content="text/javascript" />
                <link rel="shortcut icon" href="/images/favicon.ico" />
                <link rel="stylesheet" type="text/css" href="/css/style.css" media="all" />a
                <script type="text/javascript" src="/js/util.js"></script>
                <style type="text/css">
                /*<![CDATA[*/
                body {
                  color: #333333;
                  line-height: 150%;
                }

                thead {
                  font-weight: bold;
                  background-color: #CCCCCC;
                }

                .odd {
                  background-color: #FFCCCC;
                }

                .even {
                  background-color: #CCCCFF;
                }

                .minus {
                  color: #FF0000;
                }

                /*]]>*/
                </style>

                </head>

                <body>

                  <h1>Stock Prices</h1>

                  <table>
                    <thead>
                      <tr>
                        <th>#</th>
                        <th>symbol</th>
                        <th>name</th>
                        <th>price</th>
                        <th>change</th>
                        <th>ratio</th>
                      </tr>
                    </thead>
                    <tbody>
                      {{#each items}}
                      <tr class="{{#even @index}}even{{else}}odd{{/even}}">
                        <td>{{@index}}</td>
                        <td><a href="/stocks/{{symbol}}">{{symbol}}</a></td>
                        <td><a href="{{url}}">{{&name}}</a></td>
                        <td><strong>{{price}}</strong></td>
                        {{#lte change 0}}
                        <td class="minus">{{change}}</td>
                        <td class="minus">{{ratio}}</td>
                        {{else}}
                        <td>{{change}}</td>
                        <td>{{ratio}}</td>
                        {{/lte}}
                      </tr>
                      {{/each}}
                    </tbody>
                  </table>

                </body>
                </html>
                """)
                .withInput(new StocksModel(Stock.dummyItems()))
                .withHelpers(StockHelper.class)
                .withOption(CompilerOption.KNOWN_HELPERS_ONLY)
                .rendersTo("""
                        <!DOCTYPE html>
                        <html>
                        <head>
                        <title>Stock Prices</title>
                        <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
                        <meta http-equiv="Content-Style-Type" content="text/css" />
                        <meta http-equiv="Content-Script-Type" content="text/javascript" />
                        <link rel="shortcut icon" href="/images/favicon.ico" />
                        <link rel="stylesheet" type="text/css" href="/css/style.css" media="all" />a
                        <script type="text/javascript" src="/js/util.js"></script>
                        <style type="text/css">
                        /*<![CDATA[*/
                        body {
                          color: #333333;
                          line-height: 150%;
                        }

                        thead {
                          font-weight: bold;
                          background-color: #CCCCCC;
                        }

                        .odd {
                          background-color: #FFCCCC;
                        }

                        .even {
                          background-color: #CCCCFF;
                        }

                        .minus {
                          color: #FF0000;
                        }

                        /*]]>*/
                        </style>

                        </head>

                        <body>

                          <h1>Stock Prices</h1>

                          <table>
                            <thead>
                              <tr>
                                <th>#</th>
                                <th>symbol</th>
                                <th>name</th>
                                <th>price</th>
                                <th>change</th>
                                <th>ratio</th>
                              </tr>
                            </thead>
                            <tbody>
                              <tr class="odd">
                                <td>0</td>
                                <td><a href="/stocks/ADBE">ADBE</a></td>
                                <td><a href="http://www.adobe.com">Adobe Systems</a></td>
                                <td><strong>39.26</strong></td>
                                <td>0.13</td>
                                <td>0.33</td>
                              </tr>
                              <tr class="even">
                                <td>1</td>
                                <td><a href="/stocks/AMD">AMD</a></td>
                                <td><a href="http://www.amd.com">Advanced Micro Devices</a></td>
                                <td><strong>16.22</strong></td>
                                <td>0.17</td>
                                <td>1.06</td>
                              </tr>
                              <tr class="odd">
                                <td>2</td>
                                <td><a href="/stocks/AMZN">AMZN</a></td>
                                <td><a href="http://www.amazon.com">Amazon.com</a></td>
                                <td><strong>36.85</strong></td>
                                <td class="minus">-0.23</td>
                                <td class="minus">-0.62</td>
                              </tr>
                              <tr class="even">
                                <td>3</td>
                                <td><a href="/stocks/AAPL">AAPL</a></td>
                                <td><a href="http://www.apple.com">Apple</a></td>
                                <td><strong>85.38</strong></td>
                                <td class="minus">-0.87</td>
                                <td class="minus">-1.01</td>
                              </tr>
                              <tr class="odd">
                                <td>4</td>
                                <td><a href="/stocks/BEAS">BEAS</a></td>
                                <td><a href="http://www.bea.com">BEA Systems</a></td>
                                <td><strong>12.46</strong></td>
                                <td>0.09</td>
                                <td>0.73</td>
                              </tr>
                              <tr class="even">
                                <td>5</td>
                                <td><a href="/stocks/CA">CA</a></td>
                                <td><a href="http://www.ca.com">CA</a></td>
                                <td><strong>24.66</strong></td>
                                <td>0.38</td>
                                <td>1.57</td>
                              </tr>
                              <tr class="odd">
                                <td>6</td>
                                <td><a href="/stocks/CSCO">CSCO</a></td>
                                <td><a href="http://www.cisco.com">Cisco Systems</a></td>
                                <td><strong>26.35</strong></td>
                                <td>0.13</td>
                                <td>0.5</td>
                              </tr>
                              <tr class="even">
                                <td>7</td>
                                <td><a href="/stocks/DELL">DELL</a></td>
                                <td><a href="http://www.dell.com/">Dell</a></td>
                                <td><strong>23.73</strong></td>
                                <td class="minus">-0.42</td>
                                <td class="minus">-1.74</td>
                              </tr>
                              <tr class="odd">
                                <td>8</td>
                                <td><a href="/stocks/EBAY">EBAY</a></td>
                                <td><a href="http://www.ebay.com">eBay</a></td>
                                <td><strong>31.65</strong></td>
                                <td class="minus">-0.8</td>
                                <td class="minus">-2.47</td>
                              </tr>
                              <tr class="even">
                                <td>9</td>
                                <td><a href="/stocks/GOOG">GOOG</a></td>
                                <td><a href="http://www.google.com">Google</a></td>
                                <td><strong>495.84</strong></td>
                                <td>7.75</td>
                                <td>1.59</td>
                              </tr>
                              <tr class="odd">
                                <td>10</td>
                                <td><a href="/stocks/HPQ">HPQ</a></td>
                                <td><a href="http://www.hp.com">Hewlett-Packard</a></td>
                                <td><strong>41.69</strong></td>
                                <td class="minus">-0.02</td>
                                <td class="minus">-0.05</td>
                              </tr>
                              <tr class="even">
                                <td>11</td>
                                <td><a href="/stocks/IBM">IBM</a></td>
                                <td><a href="http://www.ibm.com">IBM</a></td>
                                <td><strong>97.45</strong></td>
                                <td class="minus">-0.06</td>
                                <td class="minus">-0.06</td>
                              </tr>
                              <tr class="odd">
                                <td>12</td>
                                <td><a href="/stocks/INTC">INTC</a></td>
                                <td><a href="http://www.intel.com">Intel</a></td>
                                <td><strong>20.53</strong></td>
                                <td class="minus">-0.07</td>
                                <td class="minus">-0.34</td>
                              </tr>
                              <tr class="even">
                                <td>13</td>
                                <td><a href="/stocks/JNPR">JNPR</a></td>
                                <td><a href="http://www.juniper.net/">Juniper Networks</a></td>
                                <td><strong>18.96</strong></td>
                                <td>0.5</td>
                                <td>2.71</td>
                              </tr>
                              <tr class="odd">
                                <td>14</td>
                                <td><a href="/stocks/MSFT">MSFT</a></td>
                                <td><a href="http://www.microsoft.com">Microsoft</a></td>
                                <td><strong>30.6</strong></td>
                                <td>0.15</td>
                                <td>0.49</td>
                              </tr>
                              <tr class="even">
                                <td>15</td>
                                <td><a href="/stocks/ORCL">ORCL</a></td>
                                <td><a href="http://www.oracle.com">Oracle</a></td>
                                <td><strong>17.15</strong></td>
                                <td>0.17</td>
                                <td>1.1</td>
                              </tr>
                              <tr class="odd">
                                <td>16</td>
                                <td><a href="/stocks/SAP">SAP</a></td>
                                <td><a href="http://www.sap.com">SAP</a></td>
                                <td><strong>46.2</strong></td>
                                <td class="minus">-0.16</td>
                                <td class="minus">-0.35</td>
                              </tr>
                              <tr class="even">
                                <td>17</td>
                                <td><a href="/stocks/STX">STX</a></td>
                                <td><a href="http://www.seagate.com/">Seagate Technology</a></td>
                                <td><strong>27.35</strong></td>
                                <td class="minus">-0.36</td>
                                <td class="minus">-1.3</td>
                              </tr>
                              <tr class="odd">
                                <td>18</td>
                                <td><a href="/stocks/SUNW">SUNW</a></td>
                                <td><a href="http://www.sun.com">Sun Microsystems</a></td>
                                <td><strong>6.33</strong></td>
                                <td class="minus">-0.01</td>
                                <td class="minus">-0.16</td>
                              </tr>
                              <tr class="even">
                                <td>19</td>
                                <td><a href="/stocks/YHOO">YHOO</a></td>
                                <td><a href="http://www.yahoo.com">Yahoo</a></td>
                                <td><strong>28.04</strong></td>
                                <td class="minus">-0.17</td>
                                <td class="minus">-0.6</td>
                              </tr>
                            </tbody>
                          </table>

                        </body>
                        </html>
                        """);
    }
}
