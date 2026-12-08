---
title: Testing templates
weight: 7
---

The `handlebars-test-support` module provides JUnit 5 annotations and a fluent assertion DSL for verifying templates across both the build-time and runtime engines from a single test suite.

## Installation

Add `handlebars-test-support` as a test dependency alongside whichever engine modules (`handlebars-processor`, `handlebars-runtime`, or both) you want to test against:

{{< tabs >}}

{{< tab name="Maven" >}}
```xml
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-test-support</artifactId>
  <version>%VERSION%</version>
  <scope>test</scope>
</dependency>
```
{{< /tab >}}

{{< tab name="Gradle" >}}
```groovy
dependencies {
  testImplementation 'dev.handlebarsjava:handlebars-test-support:%VERSION%'
}
```
{{< /tab >}}

{{< /tabs >}}

## Writing template tests

Annotate test methods with `@HandlebarsTest` and use `HandlebarsAssertions.expectTemplate(...)` to configure inputs and assert output:

```java
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.Map;

class GreetingTemplateTest {

    @HandlebarsTest
    void greeting() {
        expectTemplate("Hello {{name}}!")
            .withInput(Map.of("name", "World"))
            .rendersTo("Hello World!");
    }
}
```

### Template sources

`expectTemplate(...)` resolves its template argument based on prefix:

- **Inline source (no prefix):** Treated directly as Handlebars template text (`expectTemplate("Hello {{name}}!")`).
- **Classpath resource (`classpath:`):** Loads a template from the test classpath (`expectTemplate("classpath:/templates/greeting.hbs")`).
- **Filesystem path (`file:`):** Loads a template from disk (`expectTemplate("file:src/test/resources/templates/greeting.hbs")`).

## Engine selection

Each `@HandlebarsTest` method executes once per active engine, making it easy to guarantee identical behavior between build-time compilation and runtime interpretation:

1. **Per-test annotation (highest precedence):** Pass an explicit engine to `@HandlebarsTest(HandlebarsTest.Engine.BUILD_TIME)` or `@HandlebarsTest(HandlebarsTest.Engine.RUNTIME)` to restrict a test to one engine.
2. **Global test configuration:** Set `dev.handlebarsjava.test.engines` in `src/test/resources/junit-platform.properties`:
   ```properties
   dev.handlebarsjava.test.engines=BUILD_TIME,RUNTIME
   ```
   Valid values are `BUILD_TIME`, `RUNTIME`, or `BUILD_TIME,RUNTIME`.
3. **Classpath auto-detection (default):** When neither the annotation nor `junit-platform.properties` specifies an engine, the extension runs every engine present on the test classpath (`handlebars-processor` enables `BUILD_TIME`; `handlebars-runtime` enables `RUNTIME`).

For `BUILD_TIME` runs, the test harness generates Java code, compiles it in memory using the JDK compiler, and executes the resulting template. Compilation or rendering failures automatically include `javac` diagnostics alongside the generated Java source.

## Fluent assertion DSL

`expectTemplate(...)` supports configuring partials, registries, helpers, decorators, global data, property lookup strategies, locale/time zone/clock settings, escaping modes, fragments, and compiler options.

In addition to `rendersTo(...)`, several diagnostic and structural assertions are available:

- **`preparesSuccessfully()`:** Compiles or parses the template without rendering it, verifying syntax and helper/type validation.
- **`hasSource()`:** Enables `KEEP_SOURCE` and verifies that the compiled or parsed template retains its original template text.
- **`withPrintCode(true)`:** Prints the generated Java source code to standard output during `BUILD_TIME` test runs.
- **`hasDocument(Consumer<TemplateNode>)`:** Asserts against the parsed template AST structure (see [Template analysis]({{< ref "template-analysis" >}})).

> **Compiler flag `-parameters`:** Helper provider methods registered in tests bind hash arguments to Java parameter names. Configure your test compiler with `-parameters` (or annotate parameters with `@Helper.Hash("name")`).

## See also

- [Template analysis]({{< ref "template-analysis" >}}) — Inspect parsed templates with `GENERATE_AST` and `TemplateNode`
- [Rendering & output APIs]({{< ref "rendering" >}}) — Configure `Clock`, `Locale`, `ZoneId`, and `{{#fragment}}` blocks