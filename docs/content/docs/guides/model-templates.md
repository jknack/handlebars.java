---
title: Model templates
weight: 1
---

A **model template** declares the expected Java type for its root context. Binding a template to an explicit model gives you type-safe rendering call sites, compile-time path validation in `STRICT` mode, and reflection-free execution with the build-time engine.

You can declare a model template in two ways:

1. **With the `{{@model ...}}` directive** inside any `.hbs` file or template string.
2. **With the `@ModelTemplate` annotation** on a Java class or record—which is syntactic sugar around `{{@model ...}}`.

## The `{{@model ...}}` directive

Add `{{@model ...}}` at the top of a template file (for example, `src/main/templates/user.hbs`) to bind it to a Java type without modifying or annotating the Java class:

```handlebars
{{@model com.example.User}}
Hello {{name}}, age {{age}}.
```

A few rules on how the directive behaves:

- **Position & whitespace:** `{{@model ...}}` must appear at the start of the template (any leading whitespace is ignored). The directive and the line break immediately after it are stripped from the compiled output, so it never introduces extra blank lines.
- **Build-time engine (`handlebars-processor`):** The generated `UserTemplate` implements `ExecutableTemplate<User>`, and the generated `Templates` registry exposes a typed accessor `Templates.user()`. Passing anything other than a `User` fails Java compilation, and enabling `-Ahandlebars.compilerOptions=STRICT` verifies every property path (`{{name}}`, `{{age}}`) against `User` at compile time.
- **Runtime engine (`handlebars-runtime`):** The parser recognizes and strips `{{@model ...}}` automatically, so the exact same `.hbs` file can be loaded and rendered dynamically at runtime as well.

### Supported types and shorthands

Because `{{@model ...}}` lives in the template itself, you can bind templates to parameterized collections, maps, optionals, arrays, or third-party types that you cannot annotate directly.

#### Beans, records, and nested types

Reference any `public` class, record, or interface by its fully qualified name. Nested public types work with either `.` or `$` (`com.example.Models.User` or `com.example.Models$User`), and `java.lang.*` types (`String`, `Object`, `Integer`) can be written without a package prefix:

```handlebars
{{@model com.example.MyBean}}
<h1>{{title}}</h1>
```

#### Lists, sets, and arrays

You can use full Java generic signatures or the built-in `listOf` and `setOf` shorthands:

```handlebars
{{@model java.util.List<com.example.MyBean>}}
<ul>
{{#each this}}
  <li>{{name}}</li>
{{/each}}
</ul>
```

With the `listOf` shorthand:

```handlebars
{{@model listOf<com.example.MyBean>}}
<ul>
{{#each this}}
  <li>{{name}}</li>
{{/each}}
</ul>
```

Inside `{{#each this}}`, the compiler knows each element is a `MyBean` and validates `{{name}}` at compile time. Arrays (`com.example.MyBean[]`) and sets (`setOf<com.example.MyBean>`) work the same way.

#### Maps

For map models, use `java.util.Map<K, V>` or the `mapOf` shorthand:

```handlebars
{{@model mapOf<String, Object>}}
Hello {{name}}!
```

When the value type is more specific (such as `mapOf<String, com.example.MyBean>`), iterating with `{{#each this}}` types each entry value as `MyBean` and exposes `{{@key}}` as `String`.

#### Optionals

Use `java.util.Optional<T>` or `optionalOf<T>` when the root model may be absent:

```handlebars
{{@model optionalOf<com.example.MyBean>}}
{{#if this}}{{name}}{{else}}No item{{/if}}
```

The build-time compiler automatically unwraps `Optional<T>` at the root—rendering properties directly when present and evaluating to empty when `Optional.empty()`.

#### Shorthand reference

| Shorthand | Expands to | Example |
|---|---|---|
| `listOf<T>` | `java.util.List<T>` | `{{@model listOf<com.example.MyBean>}}` |
| `setOf<T>` | `java.util.Set<T>` | `{{@model setOf<com.example.MyBean>}}` |
| `mapOf<K, V>` | `java.util.Map<K, V>` | `{{@model mapOf<String, Object>}}` |
| `optionalOf<T>` | `java.util.Optional<T>` | `{{@model optionalOf<com.example.MyBean>}}` |

{{< callout type="info" >}}
Root model types must be `public` reference or array types (including any enclosing classes for nested types). Primitive types such as `int` or `boolean` are not valid root models.
{{< /callout >}}

### Rendering a `{{@model ...}}` template in Java

When `src/main/templates/items.hbs` declares `{{@model listOf<com.example.MyBean>}}`, the generated `Templates.items()` accessor is typed to `ExecutableTemplate<List<MyBean>>`:

```java
import com.example.MyBean;
import dev.handlebarsjava.Handlebars;
import java.util.List;
import templates.Templates;

var handlebars = Handlebars.builder()
    .withRegistry(new Templates())
    .build();

List<MyBean> items = List.of(new MyBean("Alpha"), new MyBean("Beta"));
String html = handlebars.render(Templates.items(), items);
```

## `@ModelTemplate` (inline syntactic sugar)

When a template belongs tightly to a single Java class or record—such as a self-contained UI card, email, or HTML fragment—you can skip the separate `.hbs` file and put the template directly on the type with `@ModelTemplate`:

```java
import dev.handlebarsjava.ModelTemplate;

@ModelTemplate("""
    Hello {{name}}, age {{age}}.
    """)
public record User(String name, int age) {}
```

Under the hood, `@ModelTemplate` is **syntactic sugar around `{{@model ...}}`**: the compiler simply prepends `{{@model com.example.User}}` to the annotation's template body and runs it through the exact same compilation pipeline (while keeping line and column numbers in error messages mapped to your `.java` source).

### With the build-time engine

When the [build-time engine]({{< ref "build-time" >}}) (`handlebars-processor`) is on your annotation processor path, every `@ModelTemplate` type is compiled during `javac`:

- **No input directory required:** `@ModelTemplate` classes are processed automatically even if `-Ahandlebars.inputDirectories` is not configured.
- **Generated template & registry:** For `app.model.User`, the processor generates `app.model.UserTemplate` and exposes a typed accessor on a package-level `app.model.ModelTemplates` registry.
- **Compile-time type checking:** Because `User` is bound as the template's `@model`, enabling `-Ahandlebars.compilerOptions=STRICT` validates every property path inside the annotation at compile time.

```java
import app.model.ModelTemplates;
import app.model.User;
import dev.handlebarsjava.Handlebars;

var handlebars = Handlebars.builder()
    .withRegistry(new ModelTemplates())
    .build();

// Render with the type-safe generated accessor:
String byTemplate = handlebars.render(ModelTemplates.user(), new User("Ada", 36));

// Or look up by template name:
String byName = handlebars.render("user.hbs", new User("Ada", 36));
```

A few conventions to keep in mind:
- **One registry per package:** All `@ModelTemplate` types in the same Java package share a single `ModelTemplates` class; types in different packages get their own `ModelTemplates` registry.
- **Suffix rules:** `Template` or `Templates` is only appended to generated class names when the base name does not already end with that suffix.
- **Explicit registration:** Register each `ModelTemplates` instance with `.withRegistry(...)`—registries are never discovered via classpath scanning.

### With the runtime engine

`RuntimeHandlebars` inspects `@ModelTemplate` annotations on demand, parses the template on first use, and stores it in its `TemplateCache`:

```java
import dev.handlebarsjava.runtime.RuntimeHandlebars;

var handlebars = RuntimeHandlebars.builder().build();
String html = handlebars.renderModel(new User("Ada", 36));
```

`renderModel(model)` and `getModelTemplate(Class<T>)` are convenience methods exclusive to `RuntimeHandlebars` because resolving the template from an object's `Class<?>` requires runtime reflection. The build-time engine avoids reflection completely (making it GraalVM native-image friendly), so plain `Handlebars` uses the generated registry accessor or template name instead.

### Naming, delimiters, and partials

By default, a `@ModelTemplate` template's lookup name is the **kebab-case** simple class name followed by `.hbs` (`Profile` becomes `profile.hbs`, `UserAccess` becomes `user-access.hbs`). You can override the name and initial delimiters on the annotation:

```java
@ModelTemplate(name = "account.hbs", value = "Welcome {{name}}")
public record Account(String name) {}
```

You can also pass `startDelimiter` and `endDelimiter` (for example, `startDelimiter = "<%", endDelimiter = "%>"`) when embedding templates whose syntax conflicts with `{{` and `}}`.

Because model templates are registered under their lookup name just like file-based templates, other templates can include them as partials (`{{> account.hbs}}` or `{{> user-access.hbs}}`).

## Choosing between `{{@model ...}}` and `@ModelTemplate`

| Use `{{@model ...}}` in `.hbs` files when... | Use `@ModelTemplate` on Java types when... |
|---|---|
| Templates are organized in directories (`src/main/templates`) or edited by front-end authors | The template is a small, self-contained component tied to one record or class |
| The root model is a collection, map, optional, or third-party type (`listOf<...>`, `mapOf<...>`) | You own the model type and want no separate `.hbs` file |
| You want templates hot-reloaded from disk at runtime | You want `RuntimeHandlebars.renderModel(model)` convenience |

## See also

- [Build-time engine]({{< ref "build-time" >}}) — Set up annotation processing and compile-time `STRICT` checks
- [Runtime engine]({{< ref "runtime" >}}) — Load and cache templates dynamically at runtime
- [Template syntax]({{< ref "/docs/getting-started/template-syntax" >}}) — Learn Handlebars tags, blocks, and partials