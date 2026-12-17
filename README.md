[![Documentation](https://img.shields.io/badge/docs-handlebarsjava.dev-blue)](https://handlebarsjava.dev)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://www.apache.org/licenses/LICENSE-2.0)

# Handlebars templates for the JVM

> **Handlebars.js and Mustache v1.3 templating for Java 21+**, with your choice of **type-safe build-time compilation** or **dynamic runtime evaluation**.

[Quick Start](#quick-start) · [Choose an Engine](#choosing-an-engine) · [Documentation](#documentation) · [Modules](#modules) · [Migration from 4.x](docs/content/docs/getting-started/migration.md)

[Handlebars.java](https://handlebarsjava.dev) brings clean, logic-light [Handlebars](https://handlebarsjs.com/) templates to the JVM. Both engines share the same parser, syntax, helpers, and rendering API—so your templates behave the same whether you compile them into Java classes at build time or load them dynamically at runtime.

> **Coming from 4.x?** Read the [Migration from 4.x](docs/content/docs/getting-started/migration.md) guide. The [4.x branch](https://github.com/jknack/handlebars.java/tree/4.x) remains supported until January 1, 2028.

## Why Handlebars.java?

- **Two engines, one API:** Compile `.hbs` files into plain Java classes during `javac` for zero runtime parsing, or load and evaluate templates dynamically—or mix both in the same app.
- **Strict spec parity:** Full Handlebars.js semantics (no unexpected Mustache parent-scope lookups by default, built-in helpers, block parameters, subexpressions, partials, and inline partials) plus Mustache v1.3.0 support.
- **Predictable whitespace:** Template whitespace, indentation, and line breaks are preserved verbatim by default—no surprise stripping.
- **Type-safe `@ModelTemplate` bindings:** Colocate templates directly on Java `record`s or classes with compile-time path validation.
- **Tiny, zero-dependency core:** `handlebars-api` has no transitive dependencies, making it lightweight and GraalVM Native Image friendly.
- **Ready for modern web apps:** Render named `{{#fragment "..."}}` slices for HTMX or Turbo, write directly to `String`, `byte[]`, `OutputStream`, `Writer`, or `ByteBuffer`, and plug straight into Spring Boot 4 (WebMVC & WebFlux).
- **Safe and testable:** Restrict untrusted templates with `TemplatePolicy` allowlists, inspect ASTs with `handlebars-ast`, lint in Maven or Gradle with `handlebars-lint`, and test across both engines with `handlebars-test-support`.

---

## Choosing an Engine

| | Build-time (`handlebars-processor`) | Runtime (`handlebars-runtime`) |
|---|---|---|
| **Best for** | Production apps, APIs, GraalVM Native Image, Android | Dynamic or user-supplied templates, CMS content, prototyping |
| **When templates compile** | During `javac` annotation processing | On first lookup (or inline from strings) |
| **Runtime dependency** | `handlebars-api` only (no parser or ANTLR) | `handlebars-runtime` (includes `handlebars-parser`) |
| **Key benefit** | Typed Java codegen & compile-time model checks | Classpath/file loaders, caching, inline templates |

Not sure which fits best? Check out [Choose an engine](docs/content/docs/getting-started/choose-an-engine.md)—you can also register a precompiled `TemplateRegistry` inside `RuntimeHandlebars` to use both together.

---

## Quick Start

### 1. Create a template

Save `src/main/resources/templates/greeting.hbs`:

```handlebars
Hello {{name}}!
```

### 2. Add a dependency and render

Pick **Runtime** for the fastest setup, or **Build-time** for compile-time checks and no runtime parser. *(Tip: using multiple modules? Import `dev.handlebarsjava:handlebars-bom` to manage versions in one place.)*

#### Option A: Runtime Engine (fastest setup)

<details open>
<summary>Maven</summary>

```xml
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-runtime</artifactId>
  <version>5.0.0-SNAPSHOT</version>
</dependency>
```

</details>

<details>
<summary>Gradle</summary>

```groovy
dependencies {
  implementation 'dev.handlebarsjava:handlebars-runtime:5.0.0-SNAPSHOT'
}
```

</details>

```java
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateLoader;
import java.util.Map;

var handlebars = RuntimeHandlebars.builder()
    .withLoader(TemplateLoader.classpath("templates", ".hbs"))
    .build();

String output = handlebars.render("greeting", Map.of("name", "World"));
// -> Hello World!
```

#### Option B: Build-Time Engine (compile-time safety, no parser at runtime)

<details open>
<summary>Maven</summary>

```xml
<dependencies>
  <dependency>
    <groupId>dev.handlebarsjava</groupId>
    <artifactId>handlebars-api</artifactId>
    <version>5.0.0-SNAPSHOT</version>
  </dependency>
</dependencies>

<build>
  <plugins>
    <plugin>
      <groupId>org.apache.maven.plugins</groupId>
      <artifactId>maven-compiler-plugin</artifactId>
      <version>3.16.0</version>
      <configuration>
        <annotationProcessorPaths>
          <path>
            <groupId>dev.handlebarsjava</groupId>
            <artifactId>handlebars-processor</artifactId>
            <version>5.0.0-SNAPSHOT</version>
          </path>
        </annotationProcessorPaths>
        <compilerArgs>
          <arg>-Ahandlebars.inputDirectories=${project.basedir}/src/main/resources/templates</arg>
        </compilerArgs>
      </configuration>
    </plugin>
  </plugins>
</build>
```

</details>

<details>
<summary>Gradle</summary>

```groovy
dependencies {
  implementation 'dev.handlebarsjava:handlebars-api:5.0.0-SNAPSHOT'
  annotationProcessor 'dev.handlebarsjava:handlebars-processor:5.0.0-SNAPSHOT'
}

tasks.named('compileJava', JavaCompile) {
  def templates = file('src/main/resources/templates')
  inputs.dir(templates).withPathSensitivity(PathSensitivity.RELATIVE)
  options.compilerArgs += "-Ahandlebars.inputDirectories=${templates.absolutePath}"
}
```

</details>

Build your project (`mvn compile` or `./gradlew compileJava`), then render using the generated `Templates` registry:

```java
import dev.handlebarsjava.Handlebars;
import java.util.Map;
import templates.Templates;

var handlebars = Handlebars.builder()
    .withRegistry(new Templates())
    .build();

// Look up by template name:
String output = handlebars.render("greeting.hbs", Map.of("name", "World"));

// Or use the generated type-safe accessor:
String typedOutput = handlebars.render(Templates.greeting(), Map.of("name", "World"));
```

#### Bonus: Type-safe `@ModelTemplate`

Attach a template directly to a Java `record` or class—works with both engines:

```java
import dev.handlebarsjava.ModelTemplate;

@ModelTemplate("Hello {{name}}, age {{age}}.")
record User(String name, int age) {}

// With RuntimeHandlebars:
String output = runtimeHandlebars.renderModel(new User("Ada", 36));
// -> Hello Ada, age 36.
```

See [Model Templates](docs/content/docs/guides/model-templates.md) for compile-time validation with `handlebars-processor`.

---

## Documentation

Browse the full site at **[handlebarsjava.dev](https://handlebarsjava.dev)**, or read the guides directly in this repository:

| Section | Pages |
|---|---|
| **Getting Started** | [Quickstart](docs/content/docs/getting-started/quickstart.md) · [Choose an Engine](docs/content/docs/getting-started/choose-an-engine.md) · [Template Syntax](docs/content/docs/getting-started/template-syntax.md) · [Migration from 4.x](docs/content/docs/getting-started/migration.md) |
| **Engines** | [Build-time Engine](docs/content/docs/engines/build-time.md) · [Runtime Engine](docs/content/docs/engines/runtime.md) |
| **Guides** | [Model Templates](docs/content/docs/guides/model-templates.md) · [Fragment Rendering](docs/content/docs/guides/fragments.md) · [Rendering & Output](docs/content/docs/guides/rendering.md) · [Spring Boot & WebMVC](docs/content/docs/guides/spring.md) · [i18n](docs/content/docs/guides/i18n.md) · [JSON](docs/content/docs/guides/json.md) · [Template Policy](docs/content/docs/guides/template-policy.md) · [Template Analysis](docs/content/docs/guides/template-analysis.md) · [Testing](docs/content/docs/guides/testing.md) · [Precompile](docs/content/docs/guides/precompile.md) |
| **Helpers** | [Built-in Helpers](docs/content/docs/reference/built-in-helpers.md) · [Custom Helpers](docs/content/docs/helpers/custom-helpers.md) · [Helper Providers](docs/content/docs/helpers/providers.md) |
| **Reference** | [What's new in 5.0](docs/content/docs/features.md) · [Handlebars API](docs/content/docs/reference/handlebars-api.md) · [Processor Options](docs/content/docs/reference/processor-options.md) · [Linter](docs/content/docs/reference/linter.md) · [FAQ](docs/content/docs/faq.md) |

New to Handlebars itself? The upstream syntax guide at [handlebarsjs.com](https://handlebarsjs.com/guide/) is a great companion.

---

## Modules

| Category | Module | Description |
|---|---|---|
| **Core & Engines** | `handlebars-api` | Core rendering API, buffers, property lookup, and zero-dependency runtime contract |
| | `handlebars-runtime` | Dynamic template loading, caching, and runtime interpreter |
| | `handlebars-processor` | `javac` annotation processor and AOT Java code generator |
| | `handlebars-parser` | ANTLR grammar, instruction lowering, and whitespace handling |
| | `handlebars-ast` | Immutable syntax tree model and query API (zero engine dependencies) |
| | `handlebars-bom` | Bill of Materials to align versions across all `dev.handlebarsjava` modules |
| **Integrations** | `handlebars-spring-boot-starter` | Auto-configuration starter for Spring Boot 4 WebMVC |
| | `handlebars-spring-boot-starter-webflux` | Auto-configuration starter for Spring Boot 4 WebFlux |
| | `handlebars-spring-boot-autoconfigure` | Spring Boot auto-configuration classes |
| | `handlebars-spring-webmvc` | Spring WebMVC view resolver, fragment rendering, and `MessageSource` i18n |
| | `handlebars-spring-webflux` | Spring WebFlux view resolver with fragment rendering and optional render scheduler |
| | `handlebars-jackson` | `{{json}}` helper backed by Jackson 3 |
| | `handlebars-precompile` | `{{precompile}}` helper for Handlebars.js JavaScript output |
| **Tooling & Testing** | `handlebars-lint` | Static template linter built on `dev.handlebarsjava.ast` |
| | `handlebars-maven-plugin` | Maven plugin (`lint` goal) |
| | `handlebars-gradle-plugin` | Gradle plugin for linting templates |
| | `handlebars-test-support` | JUnit 5 `@HandlebarsTest` and fluent assertion DSL |

*Internal verification modules:* `handlebars-tests` (shared spec suite), `handlebars-test-coverage` (JaCoCo aggregation), and `handlebars-test-benchmarks` (JMH benchmarks).

---

## Contributing & Building from Source

You'll need **Java 21+** and **Maven**.

```shell
# Run the full build and test suite
mvn verify

# Run just the shared Handlebars & Mustache specification suite
mvn -pl handlebars-tests -am test
```

### Docs Site

The documentation site uses [Hugo](https://gohugo.io/) with the Hextra theme (included as a git submodule):

```shell
git submodule update --init
cd docs && hugo server
```

---

## License

Handlebars.java is released under the [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0).

### Powered by

[![JetBrains logo](https://resources.jetbrains.com/storage/products/company/brand/logos/jetbrains.svg)](https://jb.gg/OpenSource)