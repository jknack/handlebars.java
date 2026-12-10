/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.benchmarks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StockBenchmarkTest {
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rendersStockFixtureWithBothEngines(boolean utf8) throws IOException {
        var benchmark = new StockBenchmark();
        benchmark.utf8 = utf8;
        benchmark.setup();

        var output = benchmark.buildtime();
        assertEquals(output, benchmark.runtime());
        assertEquals(output, new String(benchmark.buildtimeBytes(), StandardCharsets.UTF_8));
        assertEquals(output, new String(benchmark.runtimeBytes(), StandardCharsets.UTF_8));
        var model = StocksModel.create(utf8);
        assertEquals(utf8 ? 22 : 20, model.items().size());
        assertEquals(
                model.items().size(),
                output.lines().filter(line -> line.contains("<tr class=")).count());
        for (int index = 0; index < model.items().size(); index++) {
            var stock = model.items().get(index);
            var rowClass = (index + 1) % 2 == 0 ? "even" : "odd";
            var cellClass = stock.getChange() <= 0 ? " class=\"minus\"" : "";
            assertTrue(output.contains("""
                          <tr class="%s">
                            <td>%d</td>
                            <td><a href="/stocks/%s">%s</a></td>
                            <td><a href="%s">%s</a></td>
                            <td><strong>%s</strong></td>
                            <td%s>%s</td>
                            <td%s>%s</td>
                          </tr>
                    """.formatted(
                            rowClass,
                            index + 1,
                            stock.getSymbol(),
                            stock.getSymbol(),
                            stock.getUrl(),
                            stock.getName(),
                            stock.getPrice(),
                            cellClass,
                            stock.getChange(),
                            cellClass,
                            stock.getRatio())));
        }
    }
}
