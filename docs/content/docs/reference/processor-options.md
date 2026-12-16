---
title: Processor options
weight: 3
---

Configure the `handlebars-processor` annotation processor by passing `-A<name>=<value>` compiler arguments to `javac`.

## Annotation processor arguments

**Template discovery & syntax**
- `-Ahandlebars.inputDirectories` — Absolute template root directories separated by the platform path separator (`:` on Unix, `;` on Windows). File-template generation only runs when this option is set.
- `-Ahandlebars.extensions` — Comma-separated template file extensions, with or without a leading dot (such as `.hbs,.html`); defaults to `.hbs,.hbs.html`. Files with other extensions are ignored.
- `-Ahandlebars.delimiters` — Initial tag delimiters formatted as `<start> <end>`, such as `<% %>`; defaults to `{{ }}`.

**Helpers & security**
- `-Ahandlebars.knownHelpers` — Comma-separated helper provider classes, qualified Java methods, provider aliases, or runtime helper names (for example, `@json,@string,com.example.MyHelpers,com.example.OtherHelpers.uppercase,markdown`).
- `-Ahandlebars.policy` — Template policy preset: `trusted` (default), `placeholders`, `mustache`, or `builtins`. See [Template policy]({{< ref "/docs/guides/template-policy" >}}).

**Compilation & diagnostics**
- `-Ahandlebars.compilerOptions` — Comma-separated `CompilerOption` names, such as `STRICT,IGNORE_STAND_ALONE`.
- `-Ahandlebars.debug` — Prints processor state (rounds, discovered templates, helper classes, and registered helpers) as compiler notes when enabled.

### Helper provider aliases

Aliases expand to provider classes and expose all their helper methods through javac type inspection, without loading the classes. The provider's module must be a normal compile dependency; it does not need to be on the annotation processor path.

| Alias | Provider class | Module |
|---|---|---|
| `@json` | `dev.handlebarsjava.jackson.JsonHelpers` | `handlebars-jackson` |
| `@string` | `dev.handlebarsjava.helper.StringHelpers` | `handlebars-api` |
| `@collection` | `dev.handlebarsjava.helper.CollectionHelpers` | `handlebars-api` |
| `@number` | `dev.handlebarsjava.helper.NumberHelpers` | `handlebars-api` |
| `@log` | `dev.handlebarsjava.helper.LogHelper` | `handlebars-api` |
| `@i18n` | `dev.handlebarsjava.helper.i18n.I18nHelpers` | `handlebars-api` |
| `@embedded` | `dev.handlebarsjava.helper.EmbeddedHelper` | `handlebars-api` |
| `@precompile` | `dev.handlebarsjava.precompile.PrecompileHelper` | `handlebars-precompile` |

Use `-Ahandlebars.knownHelpers=@json` to declare all Jackson helpers. Bare `json` still declares only a runtime helper named `json`. Aliases are case-sensitive; unknown aliases and missing provider dependencies fail compilation. Fully qualified classes and individual methods remain supported. Aliases only affect the compiler, not runtime helper registration.

### Build tool configuration

{{< tabs >}}

{{< tab name="Maven" >}}
```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-compiler-plugin</artifactId>
  <configuration>
    <compilerArgs>
      <arg>-Ahandlebars.inputDirectories=${project.basedir}/src/main/resources/templates</arg>
      <arg>-Ahandlebars.compilerOptions=STRICT,KNOWN_HELPERS_ONLY</arg>
      <arg>-Ahandlebars.knownHelpers=com.example.MyHelpers</arg>
    </compilerArgs>
  </configuration>
</plugin>
```
{{< /tab >}}

{{< tab name="Gradle" >}}
```groovy
tasks.withType(JavaCompile).configureEach {
  options.compilerArgs += [
    "-Ahandlebars.inputDirectories=${projectDir}/src/main/resources/templates",
    '-Ahandlebars.compilerOptions=STRICT,KNOWN_HELPERS_ONLY',
    '-Ahandlebars.knownHelpers=com.example.MyHelpers'
  ]
}
```
{{< /tab >}}

{{< /tabs >}}

### Processor behavior notes

- **File vs. model generation:** File-template generation only runs when `-Ahandlebars.inputDirectories` is set. Classes annotated with `@ModelTemplate` are always processed, even without `inputDirectories`.
- **Compilation scope:** Compiler options apply during both template parsing and Java source generation.
- **Manifest output:** The processor writes a sorted list of generated Java source paths to `META-INF/handlebars/generated-files.txt` in the class output directory.

## Compiler options

Values accepted by `-Ahandlebars.compilerOptions`, sorted alphabetically. The same `CompilerOption` flags apply to the [runtime engine]({{< ref "/docs/engines/runtime" >}}) via `RuntimeHandlebars.builder().withOptions(...)`:

```java
import dev.handlebarsjava.CompilerOption;
import dev.handlebarsjava.runtime.RuntimeHandlebars;

var runtime = RuntimeHandlebars.builder()
    .withOptions(CompilerOption.STRICT, CompilerOption.KNOWN_HELPERS_ONLY)
    .build();
```

Each heading below lists the `CompilerOption` enum constant followed by its equivalent [Handlebars.js compile option](https://handlebarsjs.com/api-reference/compilation.html) in parentheses where one exists.

#### `COMPAT` (`compat`)

Enables recursive field lookup: a single-segment path not found in the current context is searched in parent contexts, innermost first.

```handlebars
{{! Resolves `company` from an enclosing context if `user` does not define it }}
{{#with user}}
  {{name}} ({{company}})
{{/with}}
```

#### `EXPLICIT_PARTIAL_CONTEXT` (`explicitPartialContext`)

Passes no context (`null`) to partials invoked without an explicit argument instead of inheriting the caller's context; pass `this` explicitly when needed.

```handlebars
{{> header}}       {{! Receives null context }}
{{> header this}}  {{! Explicitly receives the caller's context }}
```

#### `GENERATE_AST`

Retains the parsed `TemplateNode` (prior to opcode lowering and optimization) on `ParsedTemplate#ast()`. Disabled by default; required for runtime inspection and static linting.

```java
var runtime = RuntimeHandlebars.builder()
    .withOptions(CompilerOption.GENERATE_AST)
    .withLoader(loader)
    .build();

var ast = runtime.getTemplate("invoice.hbs").ast();
```

#### `IGNORE_STAND_ALONE` (`ignoreStandalone`)

Disables standalone line trimming so whitespace and line breaks around standalone block, comment, or partial tags are preserved in the output.

```handlebars
{{! Surrounding newlines on standalone block lines are preserved }}
{{#if active}}
  Active
{{/if}}
```

#### `KEEP_SOURCE`

Retains the original template text (excluding the `@model` directive) so `getSource()` on templates returns it (otherwise `null`) and `toString()` on blocks returns the source. `toString()` on templates always returns the template name.

```java
var template = Templates.invoice();
String source = template.getSource();
```

#### `KEEP_BLOCK_SOURCE`

Retains the block source only: `toString()` on blocks returns the source, while the executable template still returns its name. Implied by `KEEP_SOURCE`.

#### `KNOWN_HELPERS_ONLY` (`knownHelpersOnly`)

Rejects calls to unknown helpers instead of falling back to `helperMissing`; `{{foo}}` is treated strictly as a property lookup. Any non-`trusted` template policy enables this automatically.

```handlebars
{{! Always evaluated as a property lookup for `foo`, never as an unknown helper }}
{{foo}}
```

#### `PREVENT_INDENT` (`preventIndent`)

Prevents multi-line partials from being auto-indented to match the indentation level of a standalone partial call.

```handlebars
<pre>
  {{> codeSnippet}} {{! Inner lines of codeSnippet keep their original indentation }}
</pre>
```

#### `STRICT` (`strict`)

Fails with template name, tag, line, and column when a path cannot be resolved. On build-time templates with an `@model` type, paths missing from the model fail compilation; `Object`, `Map`, `List`, array contexts, block parameters, and `@data` variables are checked at render time.

```handlebars
{{! Fails compilation (with @model) or throws TemplateException if `user.email` is missing }}
{{user.email}}
```

## See also

- [Build-time engine]({{< ref "/docs/engines/build-time" >}}) — Set up `handlebars-processor` and generated template registries
- [Model templates]({{< ref "/docs/guides/model-templates" >}}) — Compile typed `@ModelTemplate` records and classes
- [Template policy]({{< ref "/docs/guides/template-policy" >}}) — Restrict allowed helpers, partials, and language features
- [Template analysis]({{< ref "/docs/guides/template-analysis" >}}) — Inspect AST trees generated with `GENERATE_AST`