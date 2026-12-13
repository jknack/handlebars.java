---
title: Helper providers
weight: 3
---

Instead of implementing `Helper` manually for every function, you can group helpers into regular Java classes or enums and register them as **helper providers**. Provider classes, annotations, and parameter-binding rules work identically in both the [build-time]({{< ref "/docs/engines/build-time" >}}) and [runtime]({{< ref "/docs/engines/runtime" >}}) engines.

## Registering Java classes and instances

Register a provider class (for `static` methods or classes with instance methods) or a pre-built instance on your engine builder:

```java
import dev.handlebarsjava.Handlebars;

var handlebars = Handlebars.builder()
    .withHelpers(StringHelpers.class)
    .withHelpers(new FormattingHelpers(locale))
    .withHelpers("$math.", MathHelpers.class)
    .build();
```

### Helper namespaces (prefixes)

Passing a prefix to `withHelpers("$math.", MathHelpers.class)` (or setting `@Helper.Provider(prefix = "$math.")`) namespaces every helper in that provider. An explicit prefix passed to `withHelpers(...)` overrides `@Helper.Provider(prefix = ...)`.

Templates invoke namespaced helpers using standard space-separated Handlebars arguments:

```handlebars
{{$math.sin radians}}
{{$math.max a b}}
```

{{< callout type="info" >}}
**Handlebars.java extension:** Helper prefixing is specific to Handlebars.java and is not supported by Handlebars.js. Always pass arguments separated by spaces (`{{$math.max a b}}`), not parentheses (`{{$math.max(a b)}}`).
{{< /callout >}}

## Parameter binding and annotations

Java method parameters map automatically to template arguments, context values, hash entries, and block bodies without boilerplate:

```java
import dev.handlebarsjava.Helper;
import dev.handlebarsjava.Options;
import dev.handlebarsjava.TemplateBlock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Helper.Provider
public class TemplateHelpers {

    // {{greeting "Welcome"}}
    //   @Helper.Context -> injects `this` (options.context)
    //   prefix          -> positional argument 0 ("Welcome")
    public static String greeting(@Helper.Context User user, String prefix) {
        return prefix + ", " + user.name() + "!";
    }

    // {{formatDate createdAt pattern="yyyy-MM-dd"}}
    //   date    -> positional argument 0 (also accepts `date=...` hash arg)
    //   pattern -> hash-only argument "pattern"
    public static String formatDate(
            LocalDate date,
            @Helper.Hash("pattern") String pattern,
            Options options) {
        return date.format(DateTimeFormatter.ofPattern(pattern, options.locale()));
    }

    // {{#wrap "div" class="card"}}Body{{else}}Empty{{/wrap}}
    //   tag, cssClass -> positional 0, hash "class"
    //   fn, inverse   -> main block and {{else}} block
    public static void wrap(
            String tag,
            @Helper.Hash("class") String cssClass,
            TemplateBlock fn,
            TemplateBlock inverse,
            Options options) {
        if (options.isTruthy(options.context)) {
            options.append("<").append(tag).append(" class=\"").append(cssClass).append("\">");
            fn.accept(options.context);
            options.append("</").append(tag).append(">");
        } else {
            inverse.accept(options.context);
        }
    }

    // {{joinWith "-" "a" "b" "c"}}
    //   delimiter -> positional argument 0
    //   items     -> remaining positional arguments collected into String[]
    public static String joinWith(String delimiter, String... items) {
        return String.join(delimiter, items);
    }
}
```

### Method discovery rules

- **Public methods by default:** All `public` methods (`static` or instance, excluding `Object` methods) on the provider class are registered under their Java method name.
- **Opt-in with `@Helper.Method`:** If *any* public method on the class is annotated with `@Helper.Method`, **only** annotated methods are registered. Use `@Helper.Method("customName")` to override the template helper name.

### Parameter roles and annotations

Parameters can appear in any order in the Java method signature:

- **Positional parameters (unannotated):** Bind `1-to-1` to positional template arguments (`0, 1, 2, ...`) in declaration order. When compiled with `-parameters`, positional parameters can also be passed by name as hash arguments (for example, `{{truncate text 20}}` or `{{truncate text length=20}}`), with an explicit hash value taking precedence.
- **`@Helper.Context`:** Injects `options.context` (`this`) directly without consuming a positional argument slot.
- **`@Helper.Hash` / `@Helper.Hash("name")`:** Binds exclusively from named hash arguments (`key=value`) without consuming a positional slot. Uses the annotation's value if non-empty, or falls back to the Java parameter name (`-parameters`).
- **`TemplateBlock` (`fn` and `inverse`):** Up to two `TemplateBlock` parameters bind the main block body (`options.fn`) first and the `{{else}}` block (`options.inverse`) second, without consuming positional slots.
- **`Options`:** Injects the full `Options` instance anywhere in the parameter list without consuming a positional slot.
- **Varargs and trailing arrays:** A trailing array or varargs parameter (`String...`, `Object[]`) collects all remaining positional arguments from that index onward into a typed array.

### Omitted arguments and defaults

- **Context fallback on first positional parameter:** If positional argument `0` is omitted in the template call (such as `{{upper}}` with no arguments), Handlebars automatically supplies `options.context` (`this`) for that parameter.
- **Subsequent omitted arguments and hash parameters:** When positional arguments at index `1+` or `@Helper.Hash` parameters are omitted:
  - Reference types receive `null`.
  - Primitive types (`int`, `long`, `double`, `boolean`, etc.) receive their JVM zero/default value (`0`, `0L`, `0.0`, `false`) rather than failing on unboxing.

### Block helper return behavior

- **Methods with `Options` or `TemplateBlock`:** Control block execution directly and emit their return value (or return `null` when writing directly to `options`).
- **Methods without `Options` or `TemplateBlock`:** If invoked as a block helper (`{{#isEligible user}}...{{else}}...{{/isEligible}}`), Handlebars routes the method's return value through `blockHelperMissing`—so returning a `boolean` behaves like `{{#if}}`, returning a collection or array iterates like `{{#each}}`, and returning an object shifts context like `{{#with}}`.

## Dependency injection and `HelperFactory`

When you register a provider by `Class<?>` (`withHelpers(DIHelper.class)`) that defines instance methods, the engine uses a `HelperFactory` to obtain an instance at render time:

```java
@FunctionalInterface
public interface HelperFactory {
    <T> T create(Class<T> type);
}
```

By default (`HelperFactory.DEFAULT`), Handlebars invokes the class's public no-argument constructor (throwing an `IllegalArgumentException` if none exists). If your provider relies on constructor injection from a DI container—such as Spring, Guice, CDI, or Jooby—supply a custom `HelperFactory` on the builder:

```java
@Helper.Provider
public class DIHelper {
    private final TranslationService translations;

    public DIHelper(TranslationService translations) {
        this.translations = translations;
    }

    public String translate(String key, Options options) {
        return translations.get(key, options.locale());
    }
}

var handlebars = Handlebars.builder()
    .withHelperFactory(applicationContext::getBean)
    .withHelpers(DIHelper.class)
    .build();
```

- **At most once per render:** Handlebars requests each provider type from the `HelperFactory` at most once per render and reuses that instance across all helper calls within the same render.
- **Container-managed lifecycle:** Because `create(Class<T>)` delegates directly to your container, the container controls whether the provider is a singleton, request-scoped, or created fresh per render.
- **Static-only providers:** Providers containing only `static` helper methods are never instantiated by the `HelperFactory`.

## Method overloading

Multiple methods in the same provider can share a helper name. At runtime, Handlebars ranks matching overloads by:

1. Exact type matches first
2. Closest reference type distance (superclasses and interfaces) and primitive widening conversions (`byte` → `short`/`char` → `int` → `long` → `float` → `double`)
3. Exact parameter count over omitted/extra arguments, non-varargs over varargs, and block-handling parameters (`Options`, `TemplateBlock`) when invoked as a block helper

If two overloads match equally well, rendering fails with an `IllegalArgumentException` listing the ambiguous signatures.

## Enum helpers

An `enum` implementing `Helper` can be registered by class (`withHelpers(TextTransform.class)`) or by individual constant (`withHelpers(TextTransform.UPPER)`). Each constant registers under its lowercased constant name (`UPPER` → `{{upper}}`) unless overridden with `@Helper.Method("customName")`:

```java
import dev.handlebarsjava.Helper;
import dev.handlebarsjava.Options;

public enum TextTransform implements Helper {
    UPPER {
        @Override
        public Object apply(Options options) {
            return String.valueOf(options.argument(0, options.context)).toUpperCase();
        }
    },
    @Helper.Method("lowerCase")
    LOWER {
        @Override
        public Object apply(Options options) {
            return String.valueOf(options.argument(0, options.context)).toLowerCase();
        }
    }
}
```

## Build-time discovery

When using the [build-time engine]({{< ref "/docs/engines/build-time" >}})—especially with `KNOWN_HELPERS_ONLY` enabled—the annotation processor needs to know which helpers exist during compilation. It discovers helpers from three sources:

1. **Current compilation unit:** Annotate provider classes with `@Helper.Provider` (optionally specifying `@Helper.Provider(prefix = "$math.")`) or individual methods and enum constants with `@Helper.Method`.
2. **External dependencies (`-Ahandlebars.knownHelpers`):** The processor does not scan dependency JARs. Declare helpers from external libraries via compiler arguments using any of these formats:
   - A qualified provider class: `com.example.MyHelpers`
   - A single qualified method: `com.example.MyHelpers.uppercase`
   - A runtime helper name: `markdown`
3. **Library descriptors (`META-INF/handlebars/helpers`):** Libraries can bundle a `META-INF/handlebars/helpers` file containing comma- or newline-separated entries in the same formats (with `#` for comments). The processor merges every descriptor on the classpath unless `-Ahandlebars.discoverHelpers=false` is set.

{{< callout type="warning" >}}
Build-time discovery and `-Ahandlebars.knownHelpers` only inform `javac` that those helpers exist for compile-time validation—you still need to register the helper providers on `Handlebars.builder()` before rendering.
{{< /callout >}}

## See also

- [Custom helpers]({{< ref "custom-helpers" >}}) — Write inline and block helpers with `Options` and `RenderSequence`
- [Processor options]({{< ref "/docs/reference/processor-options" >}}) — Configure `-Ahandlebars.knownHelpers` and `-Ahandlebars.discoverHelpers`