---
title: JSON support
weight: 7
---

The `handlebars-jackson` module adds helpers for serializing Java objects to HTML-safe JSON, parsing JSON strings, and querying structures with JSON Pointer expressions.

## Installation

Add `handlebars-jackson` alongside Jackson 3 (`tools.jackson.core:jackson-databind`), which is declared as a `provided` dependency so your application controls the Jackson version:

{{< tabs >}}

{{< tab name="Maven" >}}
```xml
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-jackson</artifactId>
  <version>%VERSION%</version>
</dependency>
<dependency>
  <groupId>tools.jackson.core</groupId>
  <artifactId>jackson-databind</artifactId>
  <version>3.0.0</version>
</dependency>
```
{{< /tab >}}

{{< tab name="Gradle" >}}
```groovy
dependencies {
  implementation 'dev.handlebarsjava:handlebars-jackson:%VERSION%'
  implementation 'tools.jackson.core:jackson-databind:3.0.0'
}
```
{{< /tab >}}

{{< /tabs >}}

## Serializing with `{{json}}`

Use `{{json model}}` to serialize any value to JSON:

```handlebars
<script>
  window.__INITIAL_STATE__ = {{{json state}}};
</script>

<pre>{{json user pretty=true}}</pre>
```

### Supported hash options

| Option | Type | Description |
|---|---|---|
| `default` | `String` | Fallback JSON string rendered when the input value is `null` |
| `view` | `String` | Named Jackson `@JsonView` alias registered via `viewAlias(...)` |
| `htmlSafe` | `boolean` | Unicode-escapes `<`, `>`, `&`, and `'` inside JSON strings (`true` by default) |
| `pretty` | `boolean` | Formats the output with indentation and line breaks (`false` by default) |

### HTML safety

By default (`htmlSafe=true`), `<`, `>`, `&`, and `'` characters inside JSON strings are Unicode-escaped (for example, `\u003c` and `\u0026`) so serialized payloads cannot break out of inline `<script>` blocks or HTML attributes. Pass `htmlSafe=false` when generating non-HTML outputs such as JSON API payloads or configuration files:

```handlebars
{{{json payload htmlSafe=false pretty=true}}}
```

## Parsing and querying JSON

In addition to serialization, `handlebars-jackson` provides helpers for parsing JSON strings and navigating structures inside templates.

### `parseJson`

Parses a JSON string into Java `Map` and `List` structures for property navigation or `{{#each}}` iteration:

```handlebars
{{#with (parseJson rawConfig)}}
  {{host}}:{{port}}
{{/with}}
```

### `jsonPath`

Evaluates an RFC 6901 JSON Pointer expression against a model or JSON node, returning `null` when the path is missing:

```handlebars
{{jsonPath payload "/items/0/name"}}
```

### `jsonKeys`

Returns the property names of a JSON object or the indexes of an array:

```handlebars
{{#each (jsonKeys metadata)}}
  {{this}}: {{lookup ../metadata this}}
{{/each}}
```

## Custom `ObjectMapper` and Jackson views

`JsonHelpers` works out of the box with a default Jackson `ObjectMapper` (and is automatically discovered at build time). To share your application's configured `ObjectMapper` or expose Jackson `@JsonView` classes by name, register a configured `JsonHelpers` instance:

```java
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.jackson.JsonHelpers;
import tools.jackson.databind.ObjectMapper;

var jsonHelpers = new JsonHelpers(objectMapper)
    .viewAlias("public", Views.Public.class)
    .viewAlias("admin", Views.Admin.class);

var handlebars = Handlebars.builder()
    .withHelpers(jsonHelpers)
    .build();
```

Templates can then filter serialized fields using the registered view alias:

```handlebars
{{{json user view="public"}}}
```

> **Spring Boot:** When `handlebars-jackson` is on the classpath alongside a Jackson 3 `ObjectMapper` bean, `handlebars-spring-boot-starter` automatically registers `JsonHelpers` backed by that mapper.

## See also

- [Spring WebMVC and Boot]({{< ref "spring" >}}) — Automatic `ObjectMapper` integration in Spring Boot
- [Custom helpers]({{< ref "/docs/helpers/custom-helpers" >}}) — HTML escaping rules (`{{...}}`, `{{{...}}}`, and `SafeString`)