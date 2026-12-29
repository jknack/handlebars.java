---
title: Rendering & output APIs
weight: 6
---

Both the build-time and runtime engines share the same rendering API on `Handlebars`. Whether you pass a template name (`String`) or a type-safe `ExecutableTemplate<T>` from a generated registry, you can render directly to strings and byte arrays or use `Renderer<T>` for per-render settings, fragments, and zero-copy I/O.

## Basic rendering

When the engine's default settings are all you need, call `render` or `renderBytes` directly on `Handlebars`:

```java
import dev.handlebarsjava.Handlebars;
import java.util.Map;

// Render directly to a String (uses character output, bypassing byte buffering):
String html = handlebars.render("greeting.hbs", Map.of("name", "Ada"));

// Render to a caller-owned UTF-8 byte[]:
byte[] bytes = handlebars.renderBytes("greeting.hbs", Map.of("name", "Ada"));

// Render a type-safe build-time template accessor:
String typed = handlebars.render(Templates.greeting(), new Greeting("Ada"));
```

## Configuring renders with `Renderer`

Call `handlebars.renderer(...)` whenever you need to customize a render or write to a specific output target. `Renderer` is **immutable**—every configuration method returns a new `Renderer` instance without modifying the original, so you can create reusable base renderers (for example, per locale or tenant) and share them safely across threads:

```java
import java.time.ZoneId;
import java.util.Locale;

// Build a reusable base renderer once
var frenchRenderer = handlebars.renderer("page.hbs")
    .locale(Locale.FRENCH)
    .timeZone(ZoneId.of("Europe/Paris"));

// Derive request-specific renders without mutating frenchRenderer
byte[] bytes = frenchRenderer
    .data("requestId", requestId)
    .toBytes(model);
```

Any option left unset on `Renderer` inherits the default configured on `Handlebars.Builder`:

- **`.fragment(String... names)` / `.fragment(TemplateFragment... fragments)`:** Renders the selected `{{#fragment "name"}}` blocks in order instead of the full template. Generated registry fragment enums implement `TemplateFragment`.
- **`.fragmentSeperator(separator, prefix, suffix)`:** Joins selected fragment outputs, optionally using the one-argument form for a separator alone. Does not affect full-template rendering.
- **`.locale(Locale locale)`:** Overrides the `Locale` for `{{i18n}}` lookups and locale-aware helpers (`Options#locale()`).
- **`.timeZone(ZoneId timeZone)`:** Overrides the `ZoneId` used by date/time helpers such as `dateFormat` and `now` (`Options#timeZone()`).
- **`.clock(Clock clock)`:** Overrides the `Clock` read by `now` (`Options#clock()`), useful for deterministic testing.
- **`.data(String key, Object value)` / `.data(Map<String, Object> data)`:** Sets `@data` variables for this render only. Per-render data is layered on top of global data from `Handlebars.Builder#withData(...)` without mutating it. Calling `.data(...)` replaces any earlier per-render data on the same `Renderer` chain.

## Global and per-render data variables

Data variables (`@name`) hold cross-cutting metadata—such as application branding, feature flags, request IDs, or the authenticated user—without polluting your domain model. Unlike regular model properties (which resolve strictly against the current context frame), `@data` variables stay accessible inside nested `{{#each}}` and `{{#with}}` blocks without needing `../` parent paths.

Configure application-wide defaults on `Handlebars.builder()` with `withData(...)`, and attach or override request-scoped values on `Renderer#data(...)`:

```java
import dev.handlebarsjava.Handlebars;
import java.util.Map;

var handlebars = Handlebars.builder()
    .withData("appName", "Acme")
    .withData(Map.of(
        "supportEmail", "support@example.com",
        "theme", "light"))
    .build();

// Per-render data adds @user and overrides the global @theme for this request only
String html = handlebars.renderer("orders.hbs")
    .data(Map.of(
        "user", currentUser,
        "theme", "dark"))
    .render(new OrdersPage("ORD-1042", orders));
```

In `orders.hbs`, both global and per-render `@data` variables remain directly readable even inside loops where `this` changes to each order item:

```handlebars
<html data-theme="{{@theme}}">
  <header>
    <h1>{{@appName}} — Order {{orderId}}</h1>
    <span>Signed in as {{@user.name}}</span>
  </header>

  <ul>
    {{#each items}}
      <li>
        {{!-- `name` resolves on the current item; `@root.orderId` and `@supportEmail` resolve outer values --}}
        {{name}} (Order {{@root.orderId}} — help: {{@supportEmail}})
      </li>
    {{/each}}
  </ul>
</html>
```

### `@data` variables vs. `@root`

- **Global & per-render `@data` (`{{@appName}}`, `{{@user.name}}`, `{{@theme}}`):** Read from the merged global and per-render data map. When both define the same key (like `theme` above), the per-render value wins.
- **Root context (`{{@root}}`):** Refers to the top-level model object passed to `render(...)` (`OrdersPage` above), not the `@data` map. If you explicitly store a `"root"` entry in `@data` (for example, `.data("root", overrideModel)`), that entry takes precedence when resolving `{{@root}}`.

## Output targets

`Renderer` supports both atomic buffered outputs and incremental streaming.

### Buffered outputs (`render`, `toBytes`, `to`)

All `render`, `toBytes`, and `to(...)` methods complete rendering in memory before writing to the target. If an exception is thrown midway through the template, nothing partial is written to your stream, writer, or buffer:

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

Keep these I/O guarantees in mind when using `to(...)`:

- **Streams and writers remain open:** Handlebars never flushes or closes any `OutputStream`, `Writer`, or `WritableByteChannel` you supply.
- **Atomic `ByteBuffer` writes:** `to(model, ByteBuffer)` throws `BufferOverflowException` without modifying the buffer if remaining space is insufficient, or `ReadOnlyBufferException` if the destination is read-only.
- **Blocking vs. non-blocking channels:** `to(model, WritableByteChannel)` throws an `IOException` if a channel makes no progress on a write. For non-blocking I/O, use `to(model, Consumer<List<ByteBuffer>>)` instead.

{{< callout type="warning" >}}
**Borrowed `ByteBuffer` views:** The `List<ByteBuffer>` passed to `to(model, Consumer<List<ByteBuffer>>)` contains read-only views backed by pooled memory. Consume or copy their contents synchronously inside the callback—never retain them for asynchronous I/O after the callback returns.
{{< /callout >}}

### Direct streaming (`streamTo`)

When rendering very large payloads where you want output written incrementally rather than buffered in memory first, use `streamTo`:

```java
handlebars.renderer("large-report.hbs").streamTo(report, writer);
handlebars.renderer("large-report.hbs").streamTo(report, outputStream);
```

Unlike `to(...)`, `streamTo(...)` writes chunks as the template executes, so an error midway through rendering can leave partial output in the `Writer` or `OutputStream`. As with `to(...)`, Handlebars neither flushes nor closes the target.

## Rendering fragments

To render an isolated slice of a template—useful for HTMX, Turbo Frames, or partial page updates—wrap that section in a `{{#fragment "name"}}...{{/fragment}}` block:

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

Rendering `"page.hbs"` normally outputs the full document including the sidebar; calling `.fragment("sidebar")` renders only the inner block:

```java
// Full page:
String fullPage = handlebars.render("page.hbs", model);

// Only the sidebar fragment:
handlebars.renderer("page.hbs")
    .fragment("sidebar")
    .to(model, writer);
```

## Thread safety and `RenderSession`

`Handlebars`, `ExecutableTemplate`, and `Renderer` instances are all immutable and thread-safe—build them once and reuse them across concurrent requests. Each render opens an isolated `RenderSession` internally and acquires buffers from the configured `OutputBufferFactory`.

If you drive an `ExecutableTemplate` directly at a lower level, open a `RenderSession` via `renderer.session()` in a `try`-with-resources block so pooled buffers are always returned:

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