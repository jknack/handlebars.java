/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.benchmarks;

import dev.handlebarsjava.ExecutableTemplate;
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.helper.NumberHelpers;
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateLoader;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.*;
import templates.Templates;

@Fork(2)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
@State(Scope.Benchmark)
@Threads(16)
public class StockBenchmark {
    @Param({"false", "true"})
    public boolean utf8;

    private StocksModel model;
    private Handlebars buildtime;
    private RuntimeHandlebars runtime;
    private ExecutableTemplate<StocksModel> buildtimeTemplate;
    private ExecutableTemplate<Object> runtimeTemplate;

    @Setup(Level.Trial)
    public void setup() throws IOException {
        model = StocksModel.create(utf8);
        buildtime = Handlebars.builder().withRegistry(new Templates()).build();
        buildtimeTemplate = Templates.stocks();
        runtime = RuntimeHandlebars.builder()
                .withHelper(NumberHelpers.class)
                .withLoader(TemplateLoader.filesystem(Paths.get("src/main/templates"), ""))
                .withOptions(Set.of(CompilerOption.KNOWN_HELPERS_ONLY))
                .build();
        runtimeTemplate = runtime.getTemplate("stocks.hbs");
        var expected = buildtime();
        if (!expected.equals(runtime())) {
            throw new IllegalStateException("Build-time and runtime stock template output differs");
        }
    }

    @Benchmark
    public String buildtime() {
        return buildtime.render(buildtimeTemplate, model);
    }

    @Benchmark
    public String runtime() {
        return runtime.render(runtimeTemplate, model);
    }

    @Benchmark
    public byte[] buildtimeBytes() {
        return buildtime.renderBytes(buildtimeTemplate, model);
    }

    @Benchmark
    public byte[] runtimeBytes() {
        return runtime.renderBytes(runtimeTemplate, model);
    }
}
