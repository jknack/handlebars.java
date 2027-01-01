---
title: Testing templates
weight: 5
---

The `handlebars-test-support` module gives you JUnit 5 annotations and a fluent assertion DSL so you can write each template test once and verify it against both the build-time and runtime engines automatically.

## Installation

Add `handlebars-test-support` as a test dependency alongside whichever engine modules you want to test (`handlebars-processor`, `handlebars-runtime`, or both):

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

## Writing your first template test

Annotate test methods with `@HandlebarsTest` and use `HandlebarsAssertions.expectTemplate(...)` to pass inputs and assert the rendered output:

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

### Loading templates from different sources

`expectTemplate(...)` detects how to load your template from its prefix:

- **Inline source (no prefix):** Treated directly as Handlebars template text (`expectTemplate("Hello {{name}}!")`).
- **Classpath resource (`classpath:`):** Loads a template from the test classpath (`expectTemplate("classpath:/templates/greeting.hbs")`).
- **Filesystem path (`file:`):** Loads a template directly from disk (`expectTemplate("file:src/test/resources/templates/greeting.hbs")`).

## Engine selection

Each `@HandlebarsTest` method runs once per active engine, making it easy to guarantee identical behavior between build-time compilation and runtime evaluation. Active engines are chosen in the following precedence order:

1. **Per-test annotation (highest precedence):** Pass an explicit engine to `@HandlebarsTest(HandlebarsTest.Engine.BUILD_TIME)` or `@HandlebarsTest(HandlebarsTest.Engine.RUNTIME)` to restrict a single test to one engine.
2. **Global test configuration:** Set `dev.handlebarsjava.test.engines` in `src/test/resources/junit-platform.properties`:
   ```properties
   dev.handlebarsjava.test.engines=BUILD_TIME,RUNTIME
   ```
   Valid values are `BUILD_TIME`, `RUNTIME`, or `BUILD_TIME,RUNTIME`.
3. **Classpath auto-detection (default):** When neither the annotation nor `junit-platform.properties` specifies an engine, the extension runs every engine found on the test classpath (`handlebars-processor` enables `BUILD_TIME`; `handlebars-runtime` enables `RUNTIME`).

During `BUILD_TIME` runs, the test harness generates Java code, compiles it in memory with the JDK compiler, and executes the compiled template. If compilation or rendering fails, the failure message automatically includes `javac` diagnostics alongside the generated Java source.

## Fluent assertion DSL

`expectTemplate(...)` lets you configure the full render environment before asserting—including partials, registries, helpers, decorators, global `@data` variables, property lookup strategies, locale/time zone/clock settings, escaping modes, fragments, and compiler options.

### Testing fragments

Use `withFragment(...)` to assert a single fragment or the combined output of multiple fragments in order, and `withFragmentSeparator(...)` to configure joining text (plus optional prefix and suffix) for the assertion:

```java
@HandlebarsTest
void multipleFragments() {
    expectTemplate("classpath:/templates/cart.hbs")
        .withInput(cartModel)
        .withFragment("cart-items", "cart-badge")
        .withFragmentSeparator("\n", "<section>\n", "\n</section>")
        .rendersTo(expectedHtml);
}
```

### Diagnostic and structural assertions

Beyond `rendersTo(...)`, the DSL includes assertions for compilation, source retention, code inspection, and AST checks:

- **`preparesSuccessfully()`:** Compiles or parses the template without rendering it—useful for validating syntax, helpers, and model paths.
- **`hasSource()`:** Enables `KEEP_SOURCE` and verifies that the compiled or parsed template retains its original template text.
- **`hasAst(Consumer<TemplateNode>)`:** Runs custom assertions against the parsed template AST (see [Template analysis]({{< ref "template-analysis" >}})).
- **`withPrintCode(true)`:** Prints the generated Java source code to standard output during `BUILD_TIME` runs to help debug codegen output.

{{< callout type="info" >}}
**Compiler flag `-parameters`:** Helper provider methods registered in tests bind hash arguments using Java parameter names. Configure your test compiler with `-parameters` (or annotate parameters explicitly with `@Helper.Hash("name")`).
{{< /callout >}}

## See also

- [Template analysis]({{< ref "template-analysis" >}}) — Inspect parsed templates with `GENERATE_AST` and `TemplateNode`
- [Rendering & output APIs]({{< ref "rendering" >}}) — Configure `Clock`, `Locale`, `ZoneId`, and `{{#fragment}}` blocks
