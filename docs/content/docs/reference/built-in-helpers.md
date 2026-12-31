---
title: Built-in helpers
weight: 2
---

Handlebars.java registers core control-flow, iteration, and conditional helpers automatically on every engine, and ships optional helper providers for string, date, and number formatting (`StringHelpers`), collections and maps (`CollectionHelpers`), numeric predicates (`NumberHelpers`), and logging (`LogHelper`).

## Core helpers

All helpers in `dev.handlebarsjava.BuiltinHelper`—including control-flow, iteration, and conditional helpers—are registered automatically on both `Handlebars` and `RuntimeHandlebars` without extra configuration.

### Control flow and iteration

#### `if` and `unless`

`if` renders its main block when the condition is truthy, or `{{else}}` otherwise; `unless` renders its main block when the condition is falsy. Pass `includeZero=true` to treat `0` as truthy. If the argument is a `java.util.function.Predicate`, it is tested against the current context (`this`).

```handlebars
{{#if user.active}}
  <span>Active</span>
{{else}}
  <span>Inactive</span>
{{/if}}

{{#if count includeZero=true}}
  Count: {{count}}
{{/if}}

{{#unless user.suspended}}
  <button>Edit profile</button>
{{/unless}}
```

#### `with`

Shifts the current context (`this`) to the given value when truthy, or renders `{{else}}` when falsy. Supports block parameters (`as |u|`).

```handlebars
{{#with order.shippingAddress as |addr|}}
  {{addr.city}}, {{addr.country}}
{{else}}
  No shipping address on file.
{{/with}}
```

#### `each`

Iterates over collections, arrays, `Iterable`s, `Iterator`s, or `Map`s, exposing `@index`, `@key` (for map entries), `@first`, and `@last`, as well as block parameters (`as |item i|`). Renders `{{else}}` when empty.

```handlebars
{{#each items as |item i|}}
  <li class="{{#if @first}}first{{/if}} {{#if @last}}last{{/if}}">
    {{i}}: {{item.name}}
  </li>
{{else}}
  <li>No items found.</li>
{{/each}}
```

#### `lookup`

Dynamically resolves a property or index on a target object using the configured `PropertyLookup` (returns `null` when the target is `null`).

```handlebars
{{lookup labels currentKey}}
{{lookup matrix rowIndex}}
```

#### `blockHelperMissing`

Fallback invoked for mustache section blocks (`{{#section}}`) that do not match a registered helper: renders the body when the value is `true`, renders `{{else}}` when `false` or `null`, iterates over arrays and any `Iterable`, or shifts context to the object.

```handlebars
{{#featured}}
  <span class="badge">Featured</span>
{{else}}
  <span class="badge">Standard</span>
{{/featured}}
```

### Conditional helpers

All conditional helpers (`eq`, `neq`, `lt`, `lte`, `gt`, `gte`, `and`, `or`, `not`) are registered automatically and work **both** as inline subexpressions returning a `boolean` and directly as block helpers.

#### Comparison (`eq`, `neq`, `lt`, `lte`, `gt`, `gte`)

Compares two values using `Handlebars.Utils.compare(a, b)` (supporting JavaScript numeric parity such as `0 == 0.0`, `Enum` name matching against strings, and `Comparable` types):

```handlebars
{{! As subexpressions }}
{{#if (eq status "OPEN")}}Open{{/if}}
{{#if (gte total 100)}}Free shipping{{/if}}

{{! Directly as block helpers }}
{{#neq role "GUEST"}}
  <a href="/settings">Settings</a>
{{else}}
  <a href="/login">Sign in</a>
{{/neq}}
```

#### Logical (`and`, `or`, `not`)

`and` and `or` accept any number of arguments and evaluate their Handlebars truthiness; `not` negates a single value:

```handlebars
{{#if (and user.verified (not user.locked))}}
  Full access granted.
{{/if}}

{{#or isAdmin isModerator}}
  <button>Moderate</button>
{{/or}}
```

## StringHelpers

`dev.handlebarsjava.helper.StringHelpers` is an optional `@Helper.Provider` that is **not registered by default**. Register it on your engine builder (optionally with a namespace prefix):

```java
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.helper.StringHelpers;

var handlebars = Handlebars.builder()
    .withHelpers(StringHelpers.class) // or "$str." to namespace as {{$str.upper x}}
    .build();
```

When using `KNOWN_HELPERS_ONLY` in the build-time engine, declare the provider class via `-Ahandlebars.knownHelpers=dev.handlebarsjava.helper.StringHelpers`.

- **Null handling:** Helpers taking a primary `value` return `null` (rendering empty) when `value` is `null`—except `cut` and `defaultIfEmpty`, which handle `null` explicitly.
- **Positional or named arguments:** Parameters can be passed positionally or by name where documented (for example, `{{ljust value 20}}` or `{{ljust value size=20}}`).

### Case, trimming, and slugs

- **`capitalizeFirst`:** Capitalizes the first character.
- **`capitalize`:** Title-cases every word (`fully=true` lowercases the rest of each word first).
- **`lower` / `upper`:** Converts case using `Locale.ROOT`.
- **`trim`:** Strips leading and trailing whitespace.
- **`slugify`:** Lowercases, drops characters other than letters, digits, and underscores, and collapses whitespace or hyphen runs into a single `-`.

```handlebars
{{capitalizeFirst "handlebars.java"}}   {{! Handlebars.java }}
{{capitalize "my FIRST post" fully=true}} {{! My First Post }}
{{upper code}}
{{trim rawInput}}
{{slugify "Joel is a slug"}}            {{! joel-is-a-slug }}
```

### Padding, truncation, and wrapping

- **`center` / `ljust` / `rjust`:** Centers, left-aligns, or right-aligns `value` within a field of width `size`, cycling `pad` (defaults to `" "`).
- **`truncate`:** Shortens `value` to at most `length` characters (including `ellipsis`, defaulting to `"..."`), cutting at a word boundary when one exists.
- **`abbreviate`:** Hard-truncates to `width` ending with `"..."` (`width` must be at least `4`).
- **`wordWrap`:** Wraps lines at spaces using `\n` without breaking individual words longer than `length`.

```handlebars
{{center title 20 pad="-"}}
{{ljust label 16}}
{{rjust amount 10 pad="0"}}
{{truncate summary 80 ellipsis="..."}}
{{abbreviate description 24}}
{{wordWrap body 60}}
```

### Substrings, splitting, and replacement

- **`startsWith` / `endsWith`:** Returns a `boolean` (`false` when `value` is `null`), usable inside `{{#if (...)}}`.
- **`cut`:** Removes all literal occurrences of `strip` (defaults to `" "`).
- **`replace`:** Replaces every literal occurrence of `target` with `replacement`.
- **`substring`:** Extracts a substring from `start` (inclusive) to `end` (exclusive, or end of string).
- **`split`:** Splits on a literal delimiter (not a regex; defaults to `","`) into a `List<String>`, dropping trailing empty items.
- **`join`:** Joins an `Iterable`, `Iterator`, array, or positional arguments using the last argument as the separator (supports `prefix` and `suffix`).
- **`repeat`:** Repeats `value` `count` times, optionally separated by `separator`.

```handlebars
{{#if (startsWith path "/api/")}}API route{{/if}}
{{cut phone "-"}}
{{replace text "foo" "bar"}}
{{substring code 0 4}}
{{join tags ", " prefix="[" suffix="]"}}
{{repeat "-" 20}}

{{#each (split csvLine ",")}}
  <span>{{this}}</span>
{{/each}}
```

### Formatting, fallbacks, and escaping

- **`defaultIfEmpty`:** Renders `fallback` (or `""`) when `value` is falsy.
- **`yesno`:** Maps `true`, `false`, and `null` to custom labels (defaults to `"yes"`, `"no"`, `"maybe"`).
- **`stringFormat`:** Formats arguments with `String.format(...)`.
- **`stripTags`:** Removes all HTML/XML tags.
- **`urlEncode`:** Encodes `value` as UTF-8 for a URL query component (`URLEncoder`).
- **`escapeJs` / `escapeCsv`:** Escapes `value` for JavaScript string literals or CSV fields and returns a `SafeString` so the engine does not HTML-escape it again.

```handlebars
{{defaultIfEmpty nickname "Anonymous"}}
{{yesno active yes="Enabled" no="Disabled" maybe="Pending"}}
{{stringFormat "Hello %s (#%d)" user.name user.id}}
{{stripTags richText}}
<a href="/search?q={{urlEncode query}}">Search</a>
<script>const msg = "{{escapeJs message}}";</script>
```

### Dates and numbers

#### `dateFormat` and `now`

`dateFormat` formats `TemporalAccessor`, `Date`, or `Calendar` values; `now` formats the current instant from `Options#clock()`. Both accept a named style (`full`, `long`, `medium` default, `short`) or a `DateTimeFormatter` pattern, an optional `locale`, `time` style, and `tz` zone override (unzoned values default to `@timeZone`):

```handlebars
{{dateFormat createdAt}}
{{dateFormat createdAt "short" time="short"}}
{{dateFormat eventDate "yyyy-MM-dd" "es" tz="America/Argentina/Buenos_Aires"}}
{{now "long" time="medium"}}
```

#### `numberFormat`

Formats a `Number` using `"integer"`, `"percent"`, `"currency"`, a `DecimalFormat` pattern, or the locale's default `NumberFormat`. Supports `groupingUsed`, `maximumFractionDigits`, `maximumIntegerDigits`, `minimumFractionDigits`, `minimumIntegerDigits`, `parseIntegerOnly`, and `roundingMode` (`"HALF_UP"`, etc.):

```handlebars
{{numberFormat price "currency" "en-US"}}
{{numberFormat ratio "percent" maximumFractionDigits=1}}
{{numberFormat total "#,##0.00" roundingMode="HALF_UP"}}
```

## CollectionHelpers

`dev.handlebarsjava.helper.CollectionHelpers` is an optional `@Helper.Provider` that is **not registered by default**. Register it explicitly:

```java
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.helper.CollectionHelpers;

var handlebars = Handlebars.builder()
    .withHelpers(CollectionHelpers.class)
    .build();
```

For build-time templates using `KNOWN_HELPERS_ONLY`, declare it with `-Ahandlebars.knownHelpers=dev.handlebarsjava.helper.CollectionHelpers`.

- **`first` / `last`:** Return the first or last item in an `Iterable`, or the first or last character of a `CharSequence` (`null` when the input is `null` or empty).
- **`contains`:** Checks an `Iterable` for an item, a `Map` for a key, or a `CharSequence` for a substring (`false` when the container is `null`). Works **both** as an inline expression returning a `boolean` and directly as a block helper (`{{#contains ...}}...{{else}}...{{/contains}}`).
- **`keys` / `values` / `entries`:** Return immutable snapshot lists of a `Map`'s keys, values, or entries in iteration order (or an empty list when `null`). `entries` pairs cleanly with `{{#each}}` to expose each entry's value and key.

```handlebars
{{first products}} — {{last products}}

{{! As a subexpression }}
{{#if (contains products selectedProduct)}}Selected{{/if}}

{{! Directly as a block helper }}
{{#contains permissions "ADMIN"}}
  <a href="/admin">Admin console</a>
{{else}}
  <span>Standard user</span>
{{/contains}}

{{#each (entries settings) as |value key|}}
  {{key}}: {{value}}
{{/each}}
```

## NumberHelpers

`dev.handlebarsjava.helper.NumberHelpers` is an optional `@Helper.Provider` that is **not registered by default**. Register it explicitly:

```java
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.helper.NumberHelpers;

var handlebars = Handlebars.builder()
    .withHelpers(NumberHelpers.class)
    .build();
```

For build-time templates using `KNOWN_HELPERS_ONLY`, declare it with `-Ahandlebars.knownHelpers=dev.handlebarsjava.helper.NumberHelpers`.

All helpers in `NumberHelpers` work **both** as inline subexpressions returning `true`/`false` and directly as block helpers (rendering the main block when the condition holds, or `{{else}}` otherwise). `null` and `NaN` always evaluate to `false`:

- **`even` / `odd`:** Tests whether an integral `Number` (`Integer`, `Long`, `BigInteger`, or a whole-number `BigDecimal`) is even or odd. Throws `IllegalArgumentException` if given a non-integral value such as `1.5`.
- **`positive`:** Tests whether a `Number` is strictly greater than `0`.
- **`negative`:** Tests whether a `Number` is strictly less than `0`.
- **`zero`:** Tests whether a `Number` is equal to `0`.

```handlebars
{{! As subexpressions }}
{{#if (even @index)}}even-row{{/if}}
{{#if (zero items.size)}}Cart is empty{{/if}}

{{! Directly as block helpers }}
{{#positive balance}}
  <span class="credit">+{{balance}}</span>
{{else}}
  {{#negative balance}}
    <span class="debit">{{balance}}</span>
  {{else}}
    <span class="neutral">0.00</span>
  {{/negative}}
{{/positive}}
```

## LogHelper

`dev.handlebarsjava.helper.LogHelper` is an optional helper provider that must be registered explicitly:

```java
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.helper.LogHelper;

var handlebars = Handlebars.builder()
        .withHelper("log", new LogHelper())
        .build();
```

### Usage

```handlebars
{{log "Rendering order" order.id "for" user.name}}
{{log "Missing optional profile" level="warn" logger="templates.profile"}}
```

- **Output:** Joins all positional arguments with a single space and renders nothing (`""`) into the template output.
- **`level`:** `"trace"`, `"debug"`, `"info"` (default), `"warn"`, or `"error"` (case-insensitive).
- **`logger`:** Logger category name (defaults to `"handlebars"`).
- **SLF4J detection:** `LogHelper` has no hard dependency on SLF4J. If `org.slf4j.LoggerFactory` is available on the classloader, messages are dispatched to SLF4J; otherwise, they are printed to `System.out` as `[LEVEL] message`.

### Custom sink

Register `new LogHelper(sink)` with `withHelper` to bypass SLF4J detection and reflective dispatch entirely.
`LogHelper.Sink` receives `(logger, level, message)`, with the normalized level and joined message;
formatting and validation remain the same.

The `create(BiConsumer<String, String>)` overload receives only `(level, message)` and ignores the
`logger` hash parameter, letting the destination choose its own logger.
For example, bridge directly to SLF4J (with Logback or another binding):

```java
import java.util.Locale;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

var handlebars = Handlebars.builder()
        .withHelper("log", new LogHelper((level, message) -> {
            var log = LoggerFactory.getLogger("templates");
            log.atLevel(Level.valueOf(level.toUpperCase(Locale.ROOT)))
                    .log(message);
        }))
        .build();
```

Each helper retains its own sink, so separate engines can use different destinations.
The default sink is resolved lazily only when the default helper logs a message;
`withHelper("log", new LogHelper())` continues to work unchanged.

## See also

- [Custom helpers]({{< ref "/docs/helpers/custom-helpers" >}}) — Write custom inline and block helpers with `Options` and `RenderSequence`
- [Helper providers]({{< ref "/docs/helpers/providers" >}}) — Register `@Helper.Provider` classes, prefixes, and `HelperFactory`
- [Internationalization (i18n)]({{< ref "/docs/guides/i18n" >}}) — Configure `MessageSource`, `Locale`, `ZoneId`, and `Clock`
- [Processor options]({{< ref "processor-options" >}}) — Configure `-Ahandlebars.knownHelpers` for build-time compilation
- [Processor options]({{< ref "processor-options" >}}) — Configure `-Ahandlebars.knownHelpers` for build-time compilation