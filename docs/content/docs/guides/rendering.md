---
title: Rendering & output APIs
weight: 3
---

Both the build-time and runtime engines share the same rendering API on `Handlebars`. Whether you pass a template name (`String`) or a type-safe `ExecutableTemplate<T>` from a generated registry, you can render directly to strings and byte arrays or use `Renderer<T>` for per-render settings, fragments, and zero-copy I/O.

## Basic rendering

For standard rendering using the engine's default settings, call `render` or `renderBytes` directly on `Handlebars`:

```java
import dev.handlebarsjava.Handlebars;
import java.util.Map;

// Render to a String:
String html = handlebars.render("greeting.hbs", Map.of("name", "Ada"));

// Render to a caller-owned UTF-8 byte[]:
byte[] utf8 = handlebars.renderBytes("greeting.hbs", Map.of("name", "Ada"));

// With a type-safe build-time accessor:
String typed = handlebars.render(Templates.greeting(), new Greeting("Ada"));
```

## Configuring renders with `Renderer`

Call `handlebars.renderer(...)` to obtain a `Renderer<T>` for a single template. `Renderer` is **immutable**—every configuration method returns a new `Renderer` instance, so you can configure a base renderer once and safely share it across threads:

```java
import java.time.Clock;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;

var frenchPage = handlebars.renderer("page.hbs")
    .locale(Locale.FRENCH)
    .timeZone(ZoneId.of("Europe/Paris"));

byte[] bytes = frenchPage.toBytes(model);
```

Any setting not configured on `Renderer` inherits the default from the `Handlebars` instance:

- **`.fragment(String name)`:** Renders only the named `{{#fragment "name"}}` block instead of the full template.
- **`.locale(Locale locale)`:** Sets the `Locale` for `MessageSource` lookups and locale-aware helpers (`Options#locale()`).
- **`.timeZone(ZoneId timeZone)`:** Sets the `ZoneId` used by date/time helpers such as `dateFormat` and `now` (`Options#timeZone()`).
- **`.clock(Clock clock)`:** Overrides the `Clock` used by `now` (`Options#clock()`), useful for deterministic testing.
- **`.data(Map<String, Object> data)`:** Supplies `@data` variables for this render only. Per-render data is applied *after*—and takes precedence over—global data registered via `Handlebars.Builder#withData(...)` without mutating it. Calling `.data(...)` replaces any earlier per-render data on the chain.

## Output targets

`Renderer` supports both buffered (atomic) and direct streaming outputs.

### Buffered outputs (`render`, `toBytes`, `to`)

All `render`, `toBytes`, and `to(...)` methods render the entire template in memory before writing to the destination. If an error occurs midway through rendering, nothing partial is written to your stream, writer, or buffer:

```java
var renderer = handlebars.renderer("invoice.hbs");

// 1. String (character output, independent of OutputBufferFactory)
String text = renderer.render(invoice);

// 2. Caller-owned UTF-8 byte[] (releases pooled buffer automatically)
byte[] bytes = renderer.toBytes(invoice);

// 3. OutputStream or Writer (never flushed or closed by Handlebars)
renderer.to(invoice, outputStream);
renderer.to(invoice, writer);

// 4. WritableByteChannel (never closed by Handlebars)
renderer.to(invoice, channel);

// 5. Existing ByteBuffer (returns bytes written; leaves buffer unchanged on overflow)
int written = renderer.to(invoice, byteBuffer);

// 6. Zero-copy pooled ByteBuffer views
renderer.to(invoice, buffers -> {
    for (ByteBuffer slice : buffers) {
        socketChannel.write(slice);
    }
});
```

A few important I/O details:
- **Streams and writers are left open:** Handlebars never flushes or closes any `OutputStream`, `Writer`, or `WritableByteChannel` you pass in.
- **`ByteBuffer` bounds:** `to(model, ByteBuffer)` throws `BufferOverflowException` without modifying the buffer if remaining space is too small, or `ReadOnlyBufferException` if the buffer is read-only.
- **Non-blocking channels:** `to(model, WritableByteChannel)` throws an `IOException` if a channel makes no progress. For non-blocking I/O, use the `Consumer<List<ByteBuffer>>` callback instead.

{{< callout type="warning" >}}
**Borrowed `ByteBuffer` views:** The `List<ByteBuffer>` passed to `to(model, Consumer<List<ByteBuffer>>)` contains read-only views backed by pooled memory. Consume or copy their contents synchronously inside the callback—never retain them for asynchronous I/O after the callback returns.
{{< /callout >}}

### Direct streaming (`streamTo`)

When rendering very large responses where you want bytes or characters written incrementally without buffering the whole output first, use `streamTo`:

```java
handlebars.renderer("large-report.hbs").streamTo(report, writer);
handlebars.renderer("large-report.hbs").streamTo(report, outputStream);
```

Unlike `to(...)`, `streamTo(...)` writes directly as template chunks execute—so a failure midway through rendering can leave partial output in the `Writer` or `OutputStream`. Like `to(...)`, Handlebars neither flushes nor closes the target.

## Rendering fragments

To render an isolated section of a larger template—useful for HTMX, Turbo Frames, or partial page updates—wrap that section in a `{{#fragment "name"}}...{{/fragment}}` block:

```handlebars
<div class="layout">
  <main>{{> content}}</main>
  {{#fragment "sidebar"}}
    <aside id="sidebar">
      <h3>Notifications ({{unreadCount}})</h3>
    </aside>
  {{/fragment}}
</div>
```

Rendering `"page"` normally outputs the entire template including the sidebar; calling `.fragment("sidebar")` renders only the inner block:

```java
// Full page:
String fullPage = handlebars.render("page.hbs", model);

// Only the sidebar fragment:
handlebars.renderer("page.hbs")
    .fragment("sidebar")
    .to(model, writer);
```

## Thread safety and `RenderSession`

`Handlebars`, `ExecutableTemplate`, and `Renderer` instances are all thread-safe and designed to be reused across concurrent requests. Each render internally opens an isolated `RenderSession` and acquires a buffer from the configured `OutputBufferFactory`.

If you drive an `ExecutableTemplate` directly at a lower level, open a `RenderSession` with `renderer.session()` inside a `try`-with-resources block so its pooled buffer is always released:

```java
var renderer = handlebars.renderer("page.hbs").locale(Locale.ENGLISH);

try (var session = renderer.session()) {
    template.render(session, model);
    byte[] utf8 = session.buffer().toByteArray();
}
```

## See also

- [Build-time engine]({{< ref "/docs/engines/build-time" >}}) — Precompile templates and typed registries during `javac`
- [Runtime engine]({{< ref "/docs/engines/runtime" >}}) — Load and cache templates dynamically at runtime
- [Internationalization (i18n)]({{< ref "i18n" >}}) — Configure `MessageSource` and locale-aware formatting
