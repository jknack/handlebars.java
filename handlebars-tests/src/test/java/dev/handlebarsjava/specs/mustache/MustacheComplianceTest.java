/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.specs.mustache;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;

import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.parser.TemplatePolicy;
import dev.handlebarsjava.runtime.Lambda;
import dev.handlebarsjava.test.HandlebarsTest.Engine;
import dev.handlebarsjava.test.HandlebarsTestFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import tools.jackson.databind.ObjectMapper;

@DisplayName("mustache compliance")
class MustacheComplianceTest {
    private static final ObjectMapper mapper = new ObjectMapper();

    @DisplayName("෴ spec")
    @HandlebarsTestFactory
    List<DynamicContainer> mustacheSpec() throws Exception {
        Path specsDir = Path.of("src/test/resources/specs/mustache");

        // Scan the directory for all .json files
        try (var files = Files.list(specsDir)) {
            return files.filter(path -> path.toString().endsWith(".json"))
                    .filter(path -> !path.getFileName().toString().equals("~lambdas.json"))
                    .map(file -> spec(file, false))
                    .toList();
        }
    }

    @DisplayName("lambda spec")
    @HandlebarsTestFactory(Engine.RUNTIME)
    DynamicContainer lambdaSpec() {
        return spec(Path.of("src/test/resources/specs/mustache/~lambdas.json"), true);
    }

    private DynamicContainer spec(Path file, boolean lambdas) {
        var fileName = file.getFileName().toString().replace(".json", "");
        var specFile = mapper.readValue(file.toFile(), MustacheSpecFile.class);
        var nodes = specFile.tests().stream()
                .map(testCase -> DynamicTest.dynamicTest(testCase.name() + ": " + testCase.desc(), () -> {
                    var hbsAssert = expectTemplate(testCase.template())
                            // just to check policy enforcement works as expected
                            .withPolicy(TemplatePolicy.mustache())
                            .withHelper("partialMissing", options -> null)
                            .withOption(CompilerOption.COMPAT_MODE)
                            .withInput(lambdas ? lambdaData(testCase) : testCase.data());
                    if (testCase.partials() != null) {
                        testCase.partials().forEach(hbsAssert::withPartial);
                    }
                    hbsAssert.rendersTo(testCase.expected());
                }))
                .toList();
        return DynamicContainer.dynamicContainer(fileName + "[" + nodes.size() + "]", nodes);
    }

    private Map<String, Object> lambdaData(MustacheTestCase test) {
        if (!(test.data() instanceof Map<?, ?> source)) {
            throw new AssertionError("Lambda fixture requires a model map: " + test.name());
        }
        var data = new LinkedHashMap<String, Object>();
        source.forEach((key, value) -> data.put(key.toString(), value));
        var calls = new AtomicInteger();
        // Java equivalents of the executable examples in the language-neutral Mustache fixture.
        Lambda lambda = switch (test.name()) {
            case "Interpolation" -> () -> "world";
            case "Interpolation - Expansion" -> () -> "{{planet}}";
            case "Interpolation - Alternate Delimiters" -> () -> "|planet| => {{planet}}";
            case "Interpolation - Multiple Calls" -> calls::incrementAndGet;
            case "Escaping" -> () -> ">";
            case "Section" -> (Lambda.Section) text -> text.equals("{{x}}") ? "yes" : "no";
            case "Section - Expansion" -> (Lambda.Section) text -> text + "{{planet}}" + text;
            case "Section - Alternate Delimiters" -> (Lambda.Section) text -> text + "{{planet}} => |planet|" + text;
            case "Section - Multiple Calls" -> (Lambda.Section) text -> "__" + text + "__";
            case "Inverted Section" -> (Lambda.Section) text -> false;
            default -> throw new AssertionError("Missing Java lambda fixture: " + test.name());
        };
        data.put("lambda", lambda);
        return data;
    }
}
