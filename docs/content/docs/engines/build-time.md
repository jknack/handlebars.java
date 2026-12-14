---
title: Build-time engine
weight: 1
---

`handlebars-processor` compiles your `.hbs` templates into plain Java classes during `javac` annotation processing. Your deployed application only needs `handlebars-api` at runtime—no parser, ANTLR runtime, or dynamic code generation.

Because the processor inspects Java source types directly rather than loading compiled `.class` files, your `{{@model ...}}` classes and custom helper classes can live in the **exact same module** as the templates and code referencing the generated registry.

## Setup

Add `handlebars-api` as a normal dependency and configure `handlebars-processor` on your compiler's annotation processor path:

{{< tabs >}}

{{< tab name="Maven" >}}
```xml
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-api</artifactId>
  <version>%VERSION%</version>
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
        <version>%VERSION%</version>
      </path>
    </annotationProcessorPaths>
    <annotationProcessors>
      <annotationProcessor>dev.handlebarsjava.processor.HandlebarsProcessor</annotationProcessor>
    </annotationProcessors>
    <compilerArgs>
      <arg>-Ahandlebars.inputDirectories=${project.basedir}/src/main/templates</arg>
      <arg>-Ahandlebars.knownHelpers=com.example.MyHelpers</arg>
    </compilerArgs>
  </configuration>
</plugin>
```
{{< /tab >}}

{{< tab name="Gradle" >}}
```groovy
plugins { id 'java' }

repositories { mavenCentral() }

dependencies {
  implementation 'dev.handlebarsjava:handlebars-api:%VERSION%'
  annotationProcessor 'dev.handlebarsjava:handlebars-processor:%VERSION%'
}

tasks.named('compileJava', JavaCompile) {
  def templates = file('src/main/templates')
  inputs.dir(templates).withPathSensitivity(PathSensitivity.RELATIVE)
  options.compilerArgs += [
    "-Ahandlebars.inputDirectories=${templates.absolutePath}",
    '-Ahandlebars.knownHelpers=com.example.MyHelpers'
  ]
}
```
{{< /tab >}}

{{< /tabs >}}

{{< callout type="warning" >}}
The processor only runs when the compiler's output directory ends in `target/classes` (Maven) or `build/classes/java/main` (Gradle)—test compilation output directories are skipped automatically. Pass `-Ahandlebars.debug` to log the detected output path and see whether processing ran or was skipped.
{{< /callout >}}

> **Tip for template-only edits:** Java's compiler only invokes annotation processors when `.java` files change. If you edit a `.hbs` file without touching any Java source, run `mvn clean compile` (or `./gradlew clean compileJava`) to regenerate the template classes.

## Template roots and naming

The processor recursively scans each directory configured in `-Ahandlebars.inputDirectories` for `.hbs` and `.hbs.html` files. To match different file extensions, set `-Ahandlebars.extensions` (for example, `-Ahandlebars.extensions=.mustache,.html`). File extensions are stripped from generated Java class names, so `page.mustache` becomes `PageTemplate`.

If you configure nested paths (such as both `src/main/templates` and `src/main/templates/admin`), only the outermost directory is scanned so templates are never processed twice.

Each root directory gets its own Java package and `TemplateRegistry` class derived from the directory name:

| Root / template path | Generated Java type |
|---|---|
| `web-templates` | Package `webtemplates`, registry `webtemplates.WebTemplates` |
| `email-templates` | Package `emailtemplates`, registry `emailtemplates.EmailTemplates` |
| `web-templates/main.hbs` | `webtemplates.MainTemplate` |
| `web-templates/user/user.hbs` | `webtemplates.user.UserTemplate` |

### Accessor and lookup naming

- **Typed accessors:** Nested paths are camel-cased on the registry—`main.hbs` generates `Templates.main()`, `user/user.hbs` generates `Templates.userUser()`, and `pages/home.hbs` generates `Templates.pagesHome()`. When a template declares `{{@model ...}}`, the generated accessor is typed to that model.
- **String keys & partials:** Lookup keys and `{{> partial}}` references use the root-relative path including the file extension (for example, `"main.hbs"` or `"user/user.hbs"`).
- **Multiple roots:** Separate template roots can safely contain templates with the same relative names—register their generated registries on separate `Handlebars` instances when needed.

## Using the registry

Pass an instance of your generated registry to `Handlebars.builder()`:

```java
import dev.handlebarsjava.Handlebars;
import templates.Templates;

var handlebars = Handlebars.builder()
    .withRegistry(new Templates())
    .build();

// Render with a generated accessor:
String html = handlebars.render(Templates.pagesHome(), homeModel);

// Or look up by template name:
String named = handlebars.render("pages/home.hbs", homeModel);
```

A few rules to keep in mind when working with registries:
- **Explicit registration:** Registries are never discovered via classpath scanning. Chain multiple `.withRegistry(...)` calls if you have several registries; earlier registries take precedence.
- **Strict uniqueness:** Duplicate template names or colliding accessor names within the same registry fail compilation.
- **Missing lookups:** Looking up an unknown template name returns `null`.
- **Mixing with runtime templates:** You can pass a build-time `TemplateRegistry` into `RuntimeHandlebars.builder().withRegistry(...)`. Precompiled templates are resolved first, and the runtime loader handles everything else.

## 100% type-safe templates with `@model` and `STRICT`

By default, Handlebars resolves missing properties to empty values and accepts any object as the template context. Combining the `{{@model ...}}` directive with the `STRICT` compiler option makes your templates end-to-end type-safe—both the Java call site and every property path inside the `.hbs` file are verified during compilation.

**1. Define a Java model** (a record, POJO, or interface):

```java
package com.example;

public record UserCard(String name, String role, boolean active) {}
```

**2. Declare the model at the top of your template** (`src/main/templates/user-card.hbs`):

```handlebars
{{@model com.example.UserCard}}
<div class="card">
  <h2>{{name}}</h2>
  <span>{{role}}</span>
  {{#if active}}<span class="badge">Active</span>{{/if}}
</div>
```

**3. Enable `STRICT` mode** in your compiler arguments:

{{< tabs >}}

{{< tab name="Maven" >}}
```xml
<compilerArgs>
  <arg>-Ahandlebars.inputDirectories=${project.basedir}/src/main/templates</arg>
  <arg>-Ahandlebars.compilerOptions=STRICT</arg>
</compilerArgs>
```
{{< /tab >}}

{{< tab name="Gradle" >}}
```groovy
options.compilerArgs += [
  "-Ahandlebars.inputDirectories=${templates.absolutePath}",
  '-Ahandlebars.compilerOptions=STRICT'
]
```
{{< /tab >}}

{{< /tabs >}}

**4. Render with the typed accessor:**

```java
var handlebars = Handlebars.builder()
    .withRegistry(new Templates())
    .build();

// Compile-time checked: Templates.userCard() only accepts a UserCard
String html = handlebars.render(
    Templates.userCard(),
    new UserCard("Ada Lovelace", "Admin", true)
);
```

With this setup:
- **Typos fail the build:** Writing `{{emial}}` or `{{user.missingField}}` in `user-card.hbs` produces a `javac` compiler error pointing to the exact template file, line, and column.
- **Wrong model types fail the build:** Passing anything other than a `UserCard` to `handlebars.render(Templates.userCard(), ...)` is rejected by the Java compiler.
- **Helper validation:** Pair `STRICT` with `KNOWN_HELPERS_ONLY` to catch misspelled helper names at compile time as well (see [Helper discovery](#helper-discovery) below).

## Helper discovery

To validate helper calls during compilation (especially when `KNOWN_HELPERS_ONLY` is enabled), the processor uses two sources:

1. **In the current module:** Any class annotated with `@Helper.Provider` or method/enum constant annotated with `@Helper.Method` in the same compilation unit is detected automatically. Use `@Helper.Provider(prefix = "$math.")` to assign a namespace.
2. **In external dependencies:** The processor does not scan dependency JARs. Declare helpers from external libraries with `-Ahandlebars.knownHelpers` using any of these formats:
   - A qualified provider class: `com.example.MyHelpers`
   - A single qualified method: `com.example.MyHelpers.uppercase`
   - A shipped provider alias: `@json` or `@string`
   - A runtime helper name: `markdown`

For example, to use all Jackson helpers, add `handlebars-jackson` as a normal dependency and pass `-Ahandlebars.knownHelpers=@json` (equivalent to `dev.handlebarsjava.jackson.JsonHelpers`). For multiple providers or runtime helper names, separate entries with commas, such as `@json,@string,helper`. Bare `json` remains a runtime helper name. See [provider aliases]({{< ref "/docs/reference/processor-options#helper-provider-aliases" >}}) for the complete list.

> **Important:** Helper discovery and `-Ahandlebars.knownHelpers` only inform the compiler that those helpers exist at build time—you still need to register the helper instances on `Handlebars.builder()` before rendering.

## See also

- [Model templates]({{< ref "model-templates" >}}) — Declare templates directly on Java types with `@ModelTemplate`
- [Runtime engine]({{< ref "runtime" >}}) — Load and evaluate templates dynamically at runtime
- [Custom helpers]({{< ref "/docs/helpers/custom-helpers" >}}) — Write and register your own Java helpers
- [Processor options]({{< ref "/docs/reference/processor-options" >}}) — Complete list of `-A` compiler flags