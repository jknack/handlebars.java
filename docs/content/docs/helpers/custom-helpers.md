---
title: Custom helpers
weight: 2
---

Register custom helpers on `Handlebars.builder()` (or `RuntimeHandlebars.builder()`) with `withHelper(...)`. Once registered, helpers work identically in both the build-time and runtime engines.

## The `Helper` contract

In Handlebars.java 5.x, `Helper` is a single-method functional interface taking only `Options`:

```java
@FunctionalInterface
public interface Helper {
    @Nullable Object apply(Options options) throws Exception;
}
```

Positional arguments and the current template context are strictly separated:

- **Positional arguments (`options.arguments`):** Match the template arguments **1-to-1**. In `{{greet "Hello" "World"}}`, `options.argument(0)` is `"Hello"` and `options.argument(1)` is `"World"`. If no arguments are passed (`{{greet}}`), `options.arguments` is empty.
- **Current context (`options.context`):** Always refers to the current template `this` object—matching Handlebars.js—regardless of how many positional arguments were passed.

```java
import dev.handlebarsjava.Handlebars;
import java.util.Arrays;
import java.util.stream.Collectors;

var handlebars = Handlebars.builder()
        .withHelper("shout", options -> {
            String text = options.argument(0, "");
            return text.toUpperCase() + "!";
        })
        .withHelper("greet", options -> {
            String prefix = options.argument(0, "Hello");
            User user = options.context(User.class);
            return prefix + ", " + user.name() + "!";
        })
        .withHelper("join", options -> {
            String sep = options.hash("sep", ", ");
            return Arrays.stream(options.arguments)
                    .map(String::valueOf)
                    .collect(Collectors.joining(sep));
        })
        .build();

// {{shout "hello"}}               -> HELLO!
// {{greet "Welcome"}}             -> Welcome, Ada!
// {{join "a" "b" "c" sep=" - "}}  -> a - b - c
```

> **Upgrading from 4.x?** In 4.x, `Helper<T>.apply(T context, Options)` passed the first positional argument as `context` (or fell back to `this` when no arguments were given), while `options.params` started at the second argument. In 5.x, use `options.argument(0)` for the first positional argument and `options.context` for `this`.

## HTML escaping

By default, returning a `String` or regular `CharSequence` from a helper is HTML-escaped when rendered inside a standard `{{...}}` expression. You can bypass escaping either in the template or from the helper itself:

- **Escaped (`{{...}}`):** Standard mustache expressions escape HTML characters (`&`, `<`, `>`, `"`, `'`, `` ` ``, `=`) on regular return values.
- **Unescaped triple-mustache (`{{{...}}}`):** Emits the helper's return value without HTML escaping.
- **Unescaped ampersand (`{{& ...}}`):** Equivalent to `{{{...}}}`—emits raw output without HTML escaping.
- **`Handlebars.SafeString`:** Returning `new Handlebars.SafeString(html)` marks the result as already safe so it is emitted verbatim even when invoked with standard `{{...}}` tags. (Returning a `RenderSequence` also writes verbatim without escaping.)

```java
import dev.handlebarsjava.Handlebars;

var handlebars = Handlebars.builder()
    .withHelper("boldEscaped", options -> "<b>" + options.argument(0, "") + "</b>")
    .withHelper("boldRaw", options -> new Handlebars.SafeString("<b>" + options.argument(0, "") + "</b>"))
    .build();

// {{boldEscaped "Ada"}}   -> &lt;b&gt;Ada&lt;/b&gt;
// {{{boldEscaped "Ada"}}} -> <b>Ada</b>
// {{& boldEscaped "Ada"}} -> <b>Ada</b>
// {{boldRaw "Ada"}}       -> <b>Ada</b>
```

## Reading `Options`

`Options` exposes positional arguments, hash arguments, render services, and template blocks:

- **Positional arguments:** `options.arguments`, `options.argument(index)`, and `options.argument(index, defaultValue)`
- **Hash arguments:** `options.hash`, `options.hash("key")`, and `options.hash("key", defaultValue)`
- **Context & property lookup:** `options.context`, `options.context(User.class)`, and `options.lookupProperty(target, "field")`
- **Data variables (`@data`):** `options.data()`, `options.data("index")`, `options.data("index", 0)`, and `options.setData("key", value)`
- **Render environment:** `options.name` (helper name), `options.isBlockHelper`, `options.locale()`, `options.locale(arg)`, `options.timeZone()`, `options.clock()`, and `options.messages()`

## Block helpers and `RenderSequence`

Block helpers wrap a template section (`{{#repeat 3}}...{{/repeat}}`). Inside the helper, `options.fn()` evaluates the main block and `options.inverse()` evaluates the `{{else}}` branch.

Both methods return a `RenderSequence`—a sealed `CharSequence` implementation that composes static text and nested blocks so the engine can stream them directly to the output buffer without allocating intermediate strings:

```java
import dev.handlebarsjava.Options;
import dev.handlebarsjava.RenderSequence;

public static RenderSequence repeat(Options options) {
    int count = options.argument(0, 0);
    if (count <= 0) {
        return RenderSequence.empty();
    }
    var output = RenderSequence.builder().append("<ul>");
    for (int i = 0; i < count; i++) {
        output.append("<li>").append(options.fn()).append("</li>");
    }
    return output.append("</ul>").build();
}
```

### Passing context and `BlockScope`

By default, `options.fn()` and `options.inverse()` inherit `options.context`. Pass a custom context object or a `BlockScope` (for `@data` variables and `as |param|` block parameters) when evaluating nested blocks:

```java
// Evaluate the block against a different context object:
output.append(options.fn(item));

// Evaluate with both a custom context and a BlockScope:
output.append(options.fn(item, blockScope));
```

### How `RenderSequence` works

- **Lazy composition & snapshotting:** `RenderSequence.builder()` retains nested `RenderSequence` pieces lazily without materializing them, while other `CharSequence` and `Object` values are snapshotted via `String.valueOf(value)` (`null` becomes `"null"`). `build()` returns an immutable sequence (or `RenderSequence.empty()` when empty).
- **Verbatim output:** Appended text is written verbatim like static template text—it is **not** HTML-escaped. Escape untrusted values before calling `append(...)`.
- **Streaming vs. materialization:** The engine streams pieces directly to the underlying `OutputBuffer` without intermediate strings. Calling `toString()`, `length()`, `charAt()`, or `subSequence()` materializes and caches the rendered string; once materialized, subsequent writes emit the cached string directly.
- **Block capture & re-execution:** Sequences containing blocks capture only their explicit `context` and `BlockScope` (not the frame stack or indentation) and are scoped to the active synchronous render. Streaming an unmaterialized sequence more than once re-executes its blocks—call `toString()` within the active render scope if you need a stable, reusable string, and never retain unmaterialized sequences across renders or threads.

## See also

- [Helper providers]({{< ref "providers" >}}) — Expose plain Java methods and enums as helpers with `@Helper.Provider`
- [Build-time engine]({{< ref "/docs/engines/build-time" >}}) — Validate helper calls at compile time with `KNOWN_HELPERS_ONLY`