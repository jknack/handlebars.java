[![Documentation](https://img.shields.io/badge/docs-handlebarsjava.dev-blue)](https://handlebarsjava.dev)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://www.apache.org/licenses/LICENSE-2.0)
[![codecov](https://codecov.io/github/jknack/handlebars.java/graph/badge.svg?token=DPjucFhU8l)](https://codecov.io/github/jknack/handlebars.java)

# Handlebars templates for the JVM

> **Handlebars.js and Mustache v1.3 templating for Java 21+**, with your choice of **build-time compilation** or **runtime evaluation**.

[Documentation](https://handlebarsjava.dev/docs/) · [What's new in 5.0](https://handlebarsjava.dev/docs/features/) · [Playground]([https://handlebarsjava.dev/docs/features/](https://handlebarsjava.dev/playground/)) · [Migration from 4.x](https://handlebarsjava.dev/docs/getting-started/migration/) · [FAQ](https://handlebarsjava.dev/docs/faq/)

---

## Highlights

- **Two engines, one API:** Compile templates into Java classes at build time (`handlebars-processor`) or load and evaluate them dynamically (`handlebars-runtime`).
- **Handlebars.js & Mustache v1.3:** Strict current-scope resolution (no implicit parent lookups by default) and verbatim whitespace preservation.
- **Type-safe & modern:** `@ModelTemplate` bindings, named `{{#fragment "..."}}` rendering, and direct output to `String`, `byte[]`, `OutputStream`, `Writer`, or `ByteBuffer`.
- **Lean & safe:** Zero-dependency `handlebars-api` core, parse-time `TemplatePolicy` allowlists, AST inspection, and Maven/Gradle linting.

## Quick Start (runtime engine)

Add `handlebars-runtime`:

```xml
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-runtime</artifactId>
  <version>${handlebars.version}</version>
</dependency>
```

```java
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateLoader;
import java.util.Map;

var handlebars = RuntimeHandlebars.builder()
    .withLoader(TemplateLoader.classpath("templates", ".hbs"))
    .build();

// src/main/resources/templates/greeting.hbs -> Hello {{name}}!
String output = handlebars.render("greeting.hbs", Map.of("name", "World"));
```

Try it online [Playground](https://handlebarsjava.dev/playground/)

More details at **[handlebarsjava.dev](https://handlebarsjava.dev/docs/getting-started/)**.

## Previous Version

- **4.x:** [Source Code](https://github.com/jknack/handlebars.java/tree/4.x) and [Migration Guide](https://handlebarsjava.dev/docs/getting-started/migration/) (support ends January 1, 2028)

## Building from Source

Requires **Java 21+** and **Maven**:

```shell
mvn clean package
```

### Docs Site

The documentation site uses [Hugo](https://gohugo.io/) with the Hextra theme (included as a git submodule):

```shell
git submodule update --init
cd docs && hugo server
```

## License

Licensed under the [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0).

### Powered by

[![JetBrains logo](https://resources.jetbrains.com/storage/products/company/brand/logos/jetbrains.svg)](https://jb.gg/OpenSource)
