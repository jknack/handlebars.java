# Handlebars.java

> **100% Handlebars.js and Mustache v1.3 compatible templating for Java 21+**, with your choice of **type-safe build-time compilation** or **dynamic runtime evaluation**.

[![Documentation](https://img.shields.io/badge/docs-handlebarsjava.dev-blue)](https://handlebarsjava.dev)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://www.apache.org/licenses/LICENSE-2.0)

[Handlebars.java](https://handlebarsjava.dev) brings clean, logic-light [Handlebars](https://handlebarsjs.com/) templates to the JVM. Both engines share the exact same parser, template syntax, helpers, and rendering API—so you get identical output whether you precompile templates into Java classes or load them dynamically at runtime.

## Previous version

- v4.x: https://github.com/jknack/handlebars.java/tree/4.x (support ends January 1, 2028).

## Why Handlebars.java?

- **Two engines, one API:** Pick **Build-time** (`handlebars-processor`) to compile `.hbs` files into plain Java classes with compile-time type checks and zero runtime parsing overhead, or **Runtime** (`handlebars-runtime`) to load and evaluate templates dynamically—or combine both.
- **Full spec parity:** Complete support for Handlebars.js (built-in helpers, block parameters, subexpressions, partials, inline partials, whitespace control) and Mustache v1.3.0.
- **Type-safe `@ModelTemplate` bindings:** Colocate templates directly on Java `record` or class models with compile-time path validation.
- **Zero-dependency core:** `handlebars-api` has zero transitive dependencies, making it lightweight and GraalVM native-image friendly.
- **Built for modern web apps:** Render named `{{#fragment "..."}}` blocks for HTMX/Turbo, stream directly to `String`, `byte[]`, `OutputStream`, `Writer`, or `ByteBuffer`, and plug straight into Spring Boot 4 / WebMVC.
- **Safe & verifiable:** Lock down untrusted templates with `TemplatePolicy` allowlists, inspect ASTs via `handlebars-ast`, lint templates in Maven/Gradle with `handlebars-lint`, and test across both engines with `handlebars-test-support`.

---

## Choosing an Engine

| | Build-time (`handlebars-processor`) | Runtime (`handlebars-runtime`) |
|---|---|---|
| **Best for** | Production apps, APIs, GraalVM native images, Android | Dynamic or user-supplied templates, CMS content, fast prototyping |
| **When templates compile** | During `javac` annotation processing | On first lookup (or inline from strings) |
| **Runtime dependencies** | `handlebars-api` only (no parser or ANTLR) | `handlebars-runtime` (includes `handlebars-parser`) |
| **Highlights** | Statically typed codegen & compile-time `@model` checks | Classpath/filesystem loaders, hot reload, runtime `Lambda`s |

> Not sure which one to pick? Read [Choose an engine](docs/content/docs/getting-started/choose-an-engine.md) or register a precompiled `TemplateRegistry` inside `RuntimeHandlebars` to use both together.

---

## Quick Start

### 1. Create a template

Add `src/main/resources/templates/greeting.hbs`:

```handlebars
Hello {{name}}!
```

### 2. Render it

#### Option A: Runtime Engine (fastest setup)

Add `handlebars-runtime` to your build:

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

Load from the classpath and render:

```java
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateLoader;
import java.util.Map;

var handlebars = RuntimeHandlebars.builder()
    .withLoader(TemplateLoader.classpath("/templates", ".hbs"))
    .build();

String output = handlebars.render("greeting", Map.of("name", "World"));
// -> Hello World!
```

#### Option B: Build-Time Engine (compile-time safety & zero parser overhead)

Add `handlebars-api` as a dependency and `handlebars-processor` on your annotation processor path:

<details open>
<summary>Maven</summary>

```xml
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-api</artifactId>
  <version>5.0.0-SNAPSHOT</version>
</dependency>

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

Compile your project (`mvn compile` / `./gradlew compileJava`), then render using the generated `Templates` registry:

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

#### Bonus: Type-Safe `@ModelTemplate`

Attach templates directly to Java records or classes—works with both engines:

```java
import dev.handlebarsjava.ModelTemplate;

@ModelTemplate("""
    Hello {{name}}, age {{age}}.
    """)
record User(String name, int age) {}
```

---

## Documentation

Read the full documentation at **[handlebarsjava.dev](https://handlebarsjava.dev)** or browse the docs right in this repository:

- **Getting Started:** [Quickstart](docs/content/docs/getting-started/quickstart.md) · [Choose an Engine](docs/content/docs/getting-started/choose-an-engine.md) · [Template Syntax](docs/content/docs/getting-started/template-syntax.md) · [Migration from 4.x](docs/content/docs/getting-started/migration.md)
- **Engines:** [Build-time Engine](docs/content/docs/engines/build-time.md) · [Runtime Engine](docs/content/docs/engines/runtime.md)
- **Guides:** [Model Templates](docs/content/docs/guides/model-templates.md) · [Rendering & Output](docs/content/docs/guides/rendering.md) · [Spring Boot & WebMVC](docs/content/docs/guides/spring.md) · [i18n](docs/content/docs/guides/i18n.md) · [JSON](docs/content/docs/guides/json.md) · [Template Policy](docs/content/docs/guides/template-policy.md) · [Template Analysis](docs/content/docs/guides/template-analysis.md) · [Testing](docs/content/docs/guides/testing.md) · [Precompile](docs/content/docs/guides/precompile.md)
- **Helpers:** [Built-in Helpers](docs/content/docs/reference/built-in-helpers.md) · [Custom Helpers](docs/content/docs/helpers/custom-helpers.md) · [Helper Providers](docs/content/docs/helpers/providers.md)
- **Reference:** [What's new in 5.0](docs/content/docs/features.md) · [Handlebars API](docs/content/docs/reference/handlebars-api.md) · [Processor Options](docs/content/docs/reference/processor-options.md) · [Linter](docs/content/docs/reference/linter.md) · [FAQ](docs/content/docs/faq.md)

Upstream Handlebars template syntax is also documented at [handlebarsjs.com](https://handlebarsjs.com/guide/).

---

## Modules

| Category | Module | Description |
|---|---|---|
| **Core & Engines** | `handlebars-api` | Core rendering API, buffers, context resolution, and zero-dependency runtime contract |
| | `handlebars-runtime` | Dynamic template loading, caching, and runtime interpreter |
| | `handlebars-processor` | `javac` annotation processor and AOT Java code generator |
| | `handlebars-parser` | ANTLR grammar, instruction lowering, and whitespace optimization |
| | `handlebars-ast` | Immutable, parser-independent template AST |
| **Integrations** | `handlebars-spring-boot-starter` | Auto-configuration starter for Spring Boot 4 WebMVC |
| | `handlebars-spring-boot-starter-webflux` | Auto-configuration starter for Spring Boot 4 WebFlux |
| | `handlebars-spring-boot-autoconfigure` | Spring Boot auto-configuration classes |
| | `handlebars-spring-webmvc` | Spring WebMVC view resolver, fragment rendering, and `MessageSource` i18n |
| | `handlebars-spring-webflux` | Spring WebFlux view resolver with fragment rendering and optional render scheduler |
| | `handlebars-jackson` | `{{json}}` helper backed by Jackson 3 |
| | `handlebars-precompile` | `{{precompile}}` helper for Handlebars.js JavaScript output |
| **Tooling & Testing** | `handlebars-lint` | Static template linter built on `handlebars-ast` |
| | `handlebars-maven-plugin` | Maven plugin (`lint` goal) |
| | `handlebars-gradle-plugin` | Gradle plugin for linting templates |
| | `handlebars-test-support` | JUnit 5 `@HandlebarsTest` and fluent assertion DSL |

Internal verification modules: `handlebars-tests` (shared spec suite), `handlebars-test-coverage` (JaCoCo aggregation), and `handlebars-test-benchmarks` (JMH benchmarks).

---

## Contributing & Building from Source

Requirements: **Java 21+** and **Maven**.

```shell
# Full build and test suite
mvn verify

# Run the shared Handlebars & Mustache specification suite
mvn -pl handlebars-tests -am test
```

### Working on the Documentation

The documentation site is built with [Hugo](https://gohugo.io/) using the Hextra theme (included as a git submodule):

```shell
git submodule update --init
cd docs && hugo server
```

---

## License

Handlebars.java is licensed under the [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0).

### Powered by
[![JetBrains logo.](https://resources.jetbrains.com/storage/products/company/brand/logos/jetbrains.svg)](https://jb.gg/OpenSource)
