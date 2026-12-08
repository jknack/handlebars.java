---
title: Handlebars API
weight: 1
---

`dev.handlebarsjava.Handlebars` (in `handlebars-api`) is the core execution environment shared by both the build-time and runtime engines. `dev.handlebarsjava.runtime.RuntimeHandlebars` (in `handlebars-runtime`) extends `Handlebars` with dynamic template loading, parsing, caching, and runtime inspection.

Both classes are immutable and thread-safe after `build()` and should be reused across concurrent requests.

## `Handlebars`

Create a build-time-only engine with `Handlebars.builder()`:

```java
import dev.handlebarsjava.Handlebars;
import templates.Templates;

Handlebars handlebars = Handlebars.builder()
        .withRegistry(new Templates())
        .build();
```

### Template lookup and rendering

**Lookup & sessions**
- `getTemplate()` → `ExecutableTemplate<T>` — Resolves a compiled template from the configured `TemplateRegistry`. Throws `TemplateException.NotFound` if not found.
- `newSession*` → `RenderSession` — Opens a low-level render session, optionally backed by a custom `OutputBuffer` (close in `try`-with-resources to release pooled buffers).

**Rendering**
- `render*` → `String` — Renders a template by name or accessor to a `String` using character output.
- `renderBytes*` → `byte[]` — Renders a template by name or accessor to a caller-owned UTF-8 `byte[]`.
- `renderer*` → `Renderer<T>` — Creates an immutable [`Renderer`]({{< ref "/docs/guides/rendering" >}}) for per-render settings (`locale`, `timeZone`, `clock`, `data`, `fragment`) and output targets.

### `Handlebars.Builder`

**Templates & registries**
- `withRegistry*` — Registers one or more compiled registries; searched in registration order (first match wins).

**Helpers & decorators**
- `withHelper*` — Registers a single `Helper` by name, or `@Helper.Method` methods from a `@Helper.Provider` class or pre-built instance (core built-in helpers are pre-registered).
- `withHelpers*` — Registers `@Helper.Method` methods from a `@Helper.Provider` class or instance under a name prefix.
- `withHelperFactory()` — Factory used to instantiate provider classes with instance methods (defaults to `HelperFactory.DEFAULT`, which requires a public no-arg constructor).
- `withDecorator()` — Registers a named template decorator.

**Context, locale & formatting**
- `withData*` — Sets a global `@variable` or a map of globals shared across renders (`Renderer#data` overrides per render without mutating globals).
- `withLocale()` — Default locale for `{{i18n}}` and locale-aware formatting helpers (defaults to `Locale.getDefault()`).
- `withTimeZone()` — Default time zone for `dateFormat` and `now` (defaults to the clock's zone).
- `withClock()` — Time source read by `now` (defaults to the system clock).
- `withMessages()` — Message source used by `{{i18n}}`.

**Lookup, escaping & output**
- `withPropertyLookup()` — Prepends a custom `PropertyLookup` ahead of `DefaultPropertyLookup` (multiple calls chain in order).
- `withFormatter()` — Formats non-string values before escaping (defaults to `ValueFormatter.DEFAULT`).
- `withEscapingStrategy()` — Controls HTML/output escaping for `{{...}}` (defaults to `StandardEscapingStrategy.HTML`).
- `withBufferFactory()` — Buffer pool used when rendering to bytes, streams, channels, or `ByteBuffer`s (defaults to `OutputBufferFactory.byteArray().build()`).
- `build()` — Finalizes configuration and returns a thread-safe `Handlebars` instance.

### Nested types and utilities

#### `Handlebars.SafeString`

A `record SafeString(CharSequence content) implements CharSequence` whose content is emitted verbatim without escaping by `EscapingStrategy`. Rejects `null` content and overrides `toString()` to return `content.toString()`.

#### `Handlebars.Utils`

Static helper utilities available to custom helpers and generated templates:

- **`isTruthy()`:** Evaluates Handlebars truthiness (`null`, `false`, empty `CharSequence`, empty `Collection`/`Map`/`Iterable`, numeric `0`/`0.0`, and zero-length arrays are falsy; everything else is truthy).
- **`compare()`:** Compares values using JavaScript numeric parity (`0 == 0.0`), `Enum` to `CharSequence` name matching, and `Comparable` ordering.
- **`asIterator()` / `eachIterator()`:** Normalizes `Iterable`, `Iterator`, `Map` (entry set), primitive/object arrays, and public Java bean properties into iterators.
- **`escapeExpression()`:** Escapes a character sequence using `StandardEscapingStrategy.HTML`.
- **`mapOf*`:** Null-safe map factories (0 to 6 key-value pairs or varargs) that preserve insertion order and allow `null` values.
- **`sneakyThrow()`:** Rethrows a checked exception without declaring it.

## `RuntimeHandlebars`

`RuntimeHandlebars` extends `Handlebars` to load, parse, and cache templates on demand. When both a `TemplateRegistry` and a `TemplateLoader` are configured, precompiled registry entries take precedence and the loader resolves any remaining template names.

```java
import dev.handlebarsjava.CompilerOption;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateLoader;

RuntimeHandlebars handlebars = RuntimeHandlebars.builder()
        .withLoader(TemplateLoader.classpath("templates", ".hbs"))
        .withOptions(CompilerOption.STRICT)
        .build();
```

### Runtime lookup, rendering, and inspection

**Cache & inline templates**
- `cache()` → `TemplateCache` — Returns the cache storing parsed named and `@ModelTemplate` templates.
- `getInlineTemplate*` → `ExecutableTemplate<Object>` — Parses inline template source directly (with an optional diagnostic name) without caching or registering it as a partial.

**Model templates**
- `getModelTemplate()` → `ExecutableTemplate<T>` — Resolves and caches the template declared via `@ModelTemplate` on a model class (checking precompiled registries first).
- `renderModel()` → `String` — Resolves `getModelTemplate()` for the model's runtime class and renders it.

**AST inspection (requires `CompilerOption.GENERATE_AST`)**
- `inspect()` → `InspectedTemplate<Object>` — Resolves a named template and returns both its executable and parsed `TemplateNode` AST.
- `inspectInline()` → `InspectedTemplate<Object>` — Parses inline source and returns its `InspectedTemplate` without caching.
- `inspectModel()` → `InspectedTemplate<T>` — Resolves a `@ModelTemplate` and returns its `InspectedTemplate`.

> **Precompiled templates and `inspect()`:** Precompiled registry entries do not carry runtime AST metadata. Inspect them using the `<name>Tree()` accessor generated on your `TemplateRegistry` when `-Ahandlebars.compilerOptions=GENERATE_AST` is enabled.

### `RuntimeHandlebars.Builder`

`RuntimeHandlebars.Builder` inherits every `with*` method from `Handlebars.Builder` (covariant to return `RuntimeHandlebars.Builder`) and adds runtime-specific options:

**Loading & caching**
- `withLoader*` — Configures one or more template loaders; multiple loaders are queried in order via `TemplateLoader.composite()`.
- `withCache()` — Sets an exclusive `TemplateCache` for named and `@ModelTemplate` templates (defaults to `TemplateCache.concurrentMap()`).

**Parsing & security**
- `withOptions*` — Enables [`CompilerOption`]({{< ref "processor-options#compiler-options" >}}) flags for runtime parsing (defaults to an empty set).
- `withPolicy()` — Restricts allowed syntax, helpers, and partials at parse time (defaults to `TemplatePolicy.trusted()`; see [Template policy]({{< ref "/docs/guides/template-policy" >}})).
- `withDelimiters()` — Sets initial tag delimiters (defaults to `"{{"` and `"}}"`; neither delimiter may be empty).
- `build()` — Finalizes configuration and returns a thread-safe `RuntimeHandlebars` instance.

## `ValueFormatter`

`dev.handlebarsjava.ValueFormatter` is a `@FunctionalInterface` that converts expression values into a `CharSequence` before `EscapingStrategy` runs:

```java
@FunctionalInterface
public interface ValueFormatter {
    @Nullable CharSequence format(@Nullable Object value);
}
```

- **`ValueFormatter.DEFAULT`:** Returns `null` when `value` is `null` (rendering empty output), returns `CharSequence` instances directly without allocation, formats primitive and object arrays via `Arrays.toString(...)`, and calls `value.toString()` for all other objects.
- **Skipping escaping:** If a custom `ValueFormatter` returns a `Handlebars.SafeString`, the engine emits it verbatim without passing it through `EscapingStrategy`.

```java
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.ValueFormatter;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

var handlebars = Handlebars.builder()
        .withFormatter(value -> value instanceof LocalDate date
                ? DateTimeFormatter.ISO_LOCAL_DATE.format(date)
                : ValueFormatter.DEFAULT.format(value))
        .build();
```

## `EscapingStrategy`

`dev.handlebarsjava.EscapingStrategy` escapes `CharSequence` values produced by standard `{{...}}` expressions (triple-stash `{{{...}}}`, `{{&...}}`, and `Handlebars.SafeString` bypass escaping):

```java
@FunctionalInterface
public interface EscapingStrategy {
    @Nullable CharSequence escape(@Nullable CharSequence value);
}
```

### `StandardEscapingStrategy`

`dev.handlebarsjava.StandardEscapingStrategy` provides six built-in implementations:

- **`HTML` (default):** Escapes `&` (`&`), `<` (`<`), `>` (`>`), `"` (`"`), `'` (`'`), `` ` `` (```), and `=` (`=`).
- **`JAVA`:** Escapes Java string/character control characters (`\b`, `\n`, `\t`, `\f`, `\r`, `\u00XX` below `0x20`), `\`, `"`, and `'`.
- **`JSON`:** Escapes JSON string characters (`"`, `\`, `/`, `\b`, `\n`, `\t`, `\f`, `\r`, and `\u00XX` below `0x20`).
- **`JS`:** Escapes values for JavaScript strings or template literals—including inside inline `<script>` blocks and quoted HTML attributes—escaping control characters (`\b`, `\n`, `\t`, `\f`, `\r`, `\u00XX`), `\`, `/`, and `\uXXXX` hex escapes for `"`, `'`, `` ` ``, `$`, `<`, `>`, `&`, `U+2028`, and `U+2029`.
- **`CSV`:** Escapes CSV fields per RFC 4180 by wrapping values containing `,`, `"`, `\n`, or `\r` in double quotes and doubling inner `"` characters; leaves other values unchanged.
- **`NONE`:** Returns the input unchanged without escaping.

```java
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.StandardEscapingStrategy;

var csvEngine = Handlebars.builder()
        .withEscapingStrategy(StandardEscapingStrategy.CSV)
        .build();
```

## `Decorator`

`dev.handlebarsjava.Decorator` is a `@FunctionalInterface` that modifies or wraps a compiled Handlebars block prior to execution (invoked in templates via `{{*name}}` or `{{#*name}}...{{/name}}`), rather than directly producing output:

```java
@FunctionalInterface
public interface Decorator {
    void accept(Options options) throws Exception;
}
```

Register decorators on the engine builder via `withDecorator()`. For example, a `let` decorator can bind hash arguments as `@data` variables for the enclosing block:

```java
import dev.handlebarsjava.Handlebars;

var handlebars = Handlebars.builder()
        .withDecorator("let", options -> options.hash.forEach(options::data))
        .build();
```

```handlebars
{{*let foo="bar"}}
<p>{{@foo}}</p>
```

## `PropertyLookup`

`dev.handlebarsjava.lookup.PropertyLookup` resolves path segments on context objects during rendering. `DefaultPropertyLookup` handles records, JavaBeans, public fields, `Map`s, lists, and arrays automatically; register custom lookups with `Handlebars.Builder#withPropertyLookup()` to prepend them ahead of `DefaultPropertyLookup` (useful for domain adapters or reflection-free GraalVM Native Image builds).

```java
public interface PropertyLookup {
    boolean supports(@Nullable Object scope);
    @Nullable Object lookup(@Nullable Object scope, @Nullable String path, FallbackMode mode);
}
```

**Core methods & combinators**
- `supports()` → `boolean` — Reports whether this lookup handles the given non-null `scope` type.
- `lookup()` → `@Nullable Object` — Resolves `path` against `scope`, delegating missing properties to `mode`.
- `PropertyLookup.chain*` — Combines two lookups (`chain(head, tail)`) or a `List<PropertyLookup>` into a single ordered lookup chain.

**`PropertyLookup.FallbackMode`**
- `resolve()` → `@Nullable Object` — Invoked when a property cannot be resolved on a supported scope.
- `PropertyLookup.DEFAULT` — Returns `null` when a property is undefined.
- `PropertyLookup.STRICT` — Throws `IllegalArgumentException("'<key>' not defined", cause)` (used under `CompilerOption.STRICT`).

```java
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.lookup.PropertyLookup;
import org.jspecify.annotations.Nullable;

record User(String name, String email) {}

PropertyLookup userLookup = new PropertyLookup() {
    @Override
    public boolean supports(@Nullable Object scope) {
        return scope instanceof User;
    }

    @Override
    public @Nullable Object lookup(@Nullable Object scope, @Nullable String path, FallbackMode mode) {
        var user = (User) scope;
        return switch (path) {
            case "name" -> user.name();
            case "email" -> user.email();
            default -> mode.resolve(scope, path, null);
        };
    }
};

var handlebars = Handlebars.builder()
        .withPropertyLookup(userLookup)
        .build();
```

## `OutputBuffer` and `OutputBufferFactory`

`dev.handlebarsjava.buffer.OutputBufferFactory` and `dev.handlebarsjava.buffer.OutputBuffer` manage UTF-8 byte buffering and thread-local buffer pooling for `renderBytes*`, `newSession*`, and `Renderer` byte/stream/channel targets.

### `OutputBufferFactory`

**Factory builders**
- `OutputBufferFactory.byteArray()` → `ByteArrayBuilder` — Creates heap `byte[]`-backed output buffers (the engine default).
- `OutputBufferFactory.nio()` → `NioBuilder` — Creates NIO `ByteBuffer`-backed output buffers (call `.direct(true)` on `NioBuilder` for off-heap direct buffers).

**Builder options (`initialCapacity`, `maxRetainedCapacity`, `maxPooled`, `build`)**
- `initialCapacity()` — Initial buffer size in bytes (defaults to `DEFAULT_INITIAL_CAPACITY` = `4096`).
- `maxRetainedCapacity()` — Maximum size in bytes retained when returning a buffer to the pool; larger buffers are discarded (defaults to `DEFAULT_MAX_CAPACITY` = `65536`).
- `maxPooled()` — Maximum idle buffers retained per platform thread; set to `0` to disable pooling (defaults to `DEFAULT_MAX_POOLED` = `16`).
- `build()` — Validates capacities and returns an `OutputBufferFactory`.

**Acquiring and clearing buffers**
- `acquire()` → `OutputBuffer` — Acquires a standard contiguous output buffer.
- `acquireComposite()` → `OutputBuffer` — Acquires a buffer that grows by chaining pooled chunks without copying.
- `clearPool()` — Drops idle buffers pooled for the current thread (call before returning threads to a container pool or on undeploy).

```java
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.buffer.OutputBufferFactory;

var bufferFactory = OutputBufferFactory.nio()
        .direct(true)
        .initialCapacity(8192)
        .maxRetainedCapacity(131072)
        .maxPooled(32)
        .build();

var handlebars = Handlebars.builder()
        .withBufferFactory(bufferFactory)
        .build();
```

### `OutputBuffer`

`OutputBuffer` extends `AutoCloseable` and represents a single-threaded UTF-8 byte writer. Closing a buffer (`close()`) is idempotent and returns it to its factory pool.

**Writing**
- `write*` — Appends UTF-8 `byte[]` slices, `CharSequence` values, or shared `StaticText` chunks.
- `writeStatic()` — Writes `StaticText` while applying inherited partial indentation.
- `isCharacterOutput()` → `boolean` — Reports whether character sequences are written directly as characters rather than UTF-8 bytes.

**Reading and flushing**
- `writeTo*` — Writes the buffer's contents into a parent `OutputBuffer`, `OutputStream`, `WritableByteChannel`, or `ByteBuffer`.
- `toByteBuffer()` → `List<ByteBuffer>` — Returns read-only views sharing memory with the buffer (valid until the buffer is modified or closed).
- `toByteArray()` → `byte[]` — Copies the buffer's contents into an independent `byte[]`.
- `toUtf8String()` → `String` — Decodes the current contents as a UTF-8 `String`.
- `close()` — Closes the buffer and returns it to its pool if eligible.

## See also

- [Rendering & output APIs]({{< ref "/docs/guides/rendering" >}}) — Fluent `Renderer`, fragments, and output targets
- [Build-time engine]({{< ref "/docs/engines/build-time" >}}) — Compile templates to a `TemplateRegistry` with `javac`
- [Runtime engine]({{< ref "/docs/engines/runtime" >}}) — Configure `TemplateLoader` and `TemplateCache`
- [Processor options]({{< ref "processor-options" >}}) — Full list of `CompilerOption` flags