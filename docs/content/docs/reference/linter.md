---
title: Template linter
weight: 4
---

`handlebars-lint` parses templates into the AST and reports static diagnostics without rendering. Because it has no build-tool dependency, you can run it programmatically from Java or integrate it into your build via the Maven or Gradle plugins.

## Lint rules

| Rule | Default severity | Description |
|---|---|---|
| `syntax` | `error` | Template parse and syntax errors |
| `policy` | `error` | Language constructs, helpers, or partials rejected by the configured `TemplatePolicy` |
| `unknown-helper` | `error` | Helper calls to names that are not built in or listed in `knownHelpers` (active only when `knownHelpers` is set) |
| `duplicate-inline-partial` | `warning` | Duplicate `{{#*inline "x"}}` declarations within the same scope |
| `unused-block-param` | `warning` | Block parameters (`as \|item index\|`) declared on a block that are never read inside its body |

## Java API

Add `handlebars-lint` to run the linter directly from Java code or custom tooling:

{{< tabs >}}

{{< tab name="Maven" >}}
```xml
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-lint</artifactId>
  <version>%VERSION%</version>
</dependency>
```
{{< /tab >}}

{{< tab name="Gradle" >}}
```groovy
dependencies {
  implementation 'dev.handlebarsjava:handlebars-lint:%VERSION%'
}
```
{{< /tab >}}

{{< /tabs >}}

Configure rules with `LintConfig.builder()`, scan directories or files with `Linter`, and format findings using `Reports.text(...)` or `Reports.json(...)`:

```java
import dev.handlebarsjava.TemplatePolicy;
import dev.handlebarsjava.lint.Diagnostic;
import dev.handlebarsjava.lint.LintConfig;
import dev.handlebarsjava.lint.Linter;
import dev.handlebarsjava.lint.Reports;
import dev.handlebarsjava.lint.Severity;
import dev.handlebarsjava.lint.TemplateExtensions;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

var config = LintConfig.builder()
    .knownHelpers(Set.of("shout"))
    .policy(TemplatePolicy.builtinsOnly())
    .extensions(TemplateExtensions.of(".hbs", ".mustache")) // default: .hbs and .hbs.html
    .disable("duplicate-inline-partial")
    .severity("unused-block-param", Severity.ERROR)
    .build();

List<Diagnostic> findings = new Linter(config).lintDirectory(Path.of("src/main/resources/templates"));
System.out.print(Reports.text(findings)); // or Reports.json(findings)
```

## Maven plugin

Configure the `lint` goal of `handlebars-maven-plugin` to validate templates during the build:

```xml
<plugin>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-maven-plugin</artifactId>
  <version>${handlebars.version}</version>
  <configuration>
    <knownHelpers>
      <helper>shout</helper>
    </knownHelpers>
    <policy>builtins</policy>
    <failOnWarning>false</failOnWarning>
  </configuration>
  <executions>
    <execution>
      <goals>
        <goal>lint</goal>
      </goals>
    </execution>
  </executions>
</plugin>
```

### Maven configuration options

- **Lifecycle binding:** Binds to `process-resources` by default.
- **`templateDirectories`:** Directories to scan (defaults to `src/main/resources/templates`).
- **`templateExtensions`:** File extensions to lint (defaults to `.hbs` and `.hbs.html`; override with `<templateExtensions><extension>.mustache</extension></templateExtensions>`).
- **`knownHelpers` & `policy`:** Configures allowed helper names and the `TemplatePolicy` preset (`trusted`, `placeholders`, `mustache`, or `builtins`).
- **`disabledRules` & `severities`:** Disables specific rules or overrides rule severities (`ERROR`, `WARNING`, `INFO`).
- **`failOnWarning`:** Fails the build when warnings are reported (defaults to `false`).
- **`startDelimiter` & `endDelimiter`:** Custom tag delimiters when templates do not use `{{` and `}}`.
- **`jsonReport`:** Optional output file path for writing a JSON diagnostic report.

## Gradle plugin

Apply the `dev.handlebarsjava.lint` plugin and configure the `handlebarsLint` extension:

```kotlin
plugins {
    id("dev.handlebarsjava.lint")
}

handlebarsLint {
    knownHelpers.add("shout")
    policy = "builtins"
    failOnWarning = false
}
```

### Gradle task behavior

- **Lifecycle & caching:** The `handlebarsLint` task runs automatically before `processResources` (covering `classes`, `test`, `check`, and `build`) and is skipped when templates and options are unchanged.
- **Configuration options:** Accepts the same options as the Maven goal, including `templateDirectories`, `templateExtensions` (for example, `templateExtensions.add(".mustache")`), `disabledRules`, `severities`, `startDelimiter`/`endDelimiter`, and `jsonReport`.

> **Building from source:** `handlebars-gradle-plugin` is a standalone Gradle build with its own wrapper outside the default Maven reactor. Run `mvn verify -PgradlePlugin` to build and test it via `./gradlew`, or run `mvn install` followed by `./gradlew publishToMavenLocal` inside `handlebars-gradle-plugin` to publish locally.

## See also

- [Template policy]({{< ref "/docs/guides/template-policy" >}}) — Configure `TemplatePolicy` presets and language feature restrictions
- [Template analysis]({{< ref "/docs/guides/template-analysis" >}}) — Inspect the parsed AST directly with the `dev.handlebarsjava.ast` package