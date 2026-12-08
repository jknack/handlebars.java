---
title: Quickstart
weight: 1
---

Get up and running with Handlebars.java in a couple of minutes. Both engines render the exact same templates and share the same core API—pick **Runtime** if you want dynamic loading with zero build configuration, or **Build-time** if you want templates compiled into Java classes during your build.

## Create a template

Add a template file at `src/main/resources/templates/greeting.hbs`:

```handlebars
Hello {{name}}!
```

## Render it

### Option A: Runtime engine

Load and parse templates on demand from the classpath or filesystem.

{{< tabs >}}

{{< tab name="Maven" >}}
```xml
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-runtime</artifactId>
  <version>%VERSION%</version>
</dependency>
```
{{< /tab >}}

{{< tab name="Gradle" >}}
```groovy
dependencies {
  implementation 'dev.handlebarsjava:handlebars-runtime:%VERSION%'
}
```
{{< /tab >}}

{{< /tabs >}}

Point `RuntimeHandlebars` at your `/templates` folder and render:

```java
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateLoader;
import java.util.Map;

var handlebars = RuntimeHandlebars.builder()
    .withLoader(TemplateLoader.classpath("/templates", ".hbs"))
    .build();

String output = handlebars.render("greeting.hbs", Map.of("name", "Handlebars.java"));
// -> Hello Handlebars.java!
```

See the [Runtime engine]({{< ref "/docs/engines/runtime" >}}) guide for filesystem loaders, caching, and runtime lambdas.

---

### Option B: Build-time engine

Compile your `.hbs` files into Java classes during compilation for maximum throughput and zero runtime parsing overhead.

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
  <version>${maven-compiler-plugin.version}</version>
  <configuration>
    <annotationProcessorPaths>
      <path>
        <groupId>dev.handlebarsjava</groupId>
        <artifactId>handlebars-processor</artifactId>
        <version>%VERSION%</version>
      </path>
    </annotationProcessorPaths>
    <compilerArgs>
      <arg>-Ahandlebars.inputDirectories=${project.basedir}/src/main/resources/templates</arg>
    </compilerArgs>
  </configuration>
</plugin>
```
{{< /tab >}}

{{< tab name="Gradle" >}}
```groovy
dependencies {
  implementation 'dev.handlebarsjava:handlebars-api:%VERSION%'
  annotationProcessor 'dev.handlebarsjava:handlebars-processor:%VERSION%'
}

tasks.named('compileJava', JavaCompile) {
  def templates = file('src/main/resources/templates')
  inputs.dir(templates).withPathSensitivity(PathSensitivity.RELATIVE)
  options.compilerArgs += "-Ahandlebars.inputDirectories=${templates.absolutePath}"
}
```
{{< /tab >}}

{{< /tabs >}}

When you compile your project, the processor generates a `templates.Templates` registry (named after your `templates` folder) along with a typed accessor for every template:

```java
import dev.handlebarsjava.Handlebars;
import java.util.Map;
import templates.Templates;

var handlebars = Handlebars.builder()
    .withRegistry(new Templates())
    .build();

// Look up by template name:
String output = handlebars.render("greeting.hbs", Map.of("name", "Handlebars.java"));

// Or use the generated type-safe accessor:
String typedOutput = handlebars.render(Templates.greeting(), Map.of("name", "Handlebars.java"));
```

> **Note:** Because Java's compiler only triggers annotation processors when `.java` sources change, run `mvn clean compile` (or `./gradlew clean compileJava`) after template-only edits to regenerate the Java sources. See [Build-time engine]({{< ref "/docs/engines/build-time" >}}) for naming rules, compiler options, and helper discovery.

## Next steps

- [Choose an engine]({{< ref "choose-an-engine" >}}) — Compare build-time vs. runtime trade-offs
- [Template syntax]({{< ref "template-syntax" >}}) — Learn variables, blocks, partials, and helpers
- [Custom helpers]({{< ref "/docs/helpers/custom-helpers" >}}) — Extend Handlebars with your own Java helpers
- [Spring Boot]({{< ref "/docs/guides/spring" >}}) — Wire Handlebars into a Spring web app
- [Migration guide]({{< ref "migration" >}}) — Upgrading an existing 4.x project
