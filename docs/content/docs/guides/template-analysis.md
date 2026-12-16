---
title: Template analysis
weight: 5
---

The `dev.handlebarsjava.ast` package, gives you an immutable syntax model and query API for inspecting Handlebars templates.

Keep in mind that the AST works purely at the syntax level—it tells you how a template is written rather than predicting how expressions or helpers will resolve at render time.

## Build-time ASTs

To keep generated classes lean, AST retention is **disabled by default**. Turn it on during compilation with `-Ahandlebars.compilerOptions=GENERATE_AST` (you can combine multiple flags with commas, such as `GENERATE_AST,STRICT`):

```xml
<compilerArgs>
  <arg>-Ahandlebars.compilerOptions=GENERATE_AST</arg>
</compilerArgs>
```

When `GENERATE_AST` is enabled, every generated template exposes its syntax tree through `ExecutableTemplate#ast()`:

```java
var handlebars = Handlebars.builder()
        .withLoader(loader)
        .build();

// Shared Build/Runtime API
var template = handlebars.getTemplate("invoice.hbs");
var ast = template.ast();

// Or type-safe access:
var template = Templates.invoice();
var ast = template.ast();
```

- **Lazy initialization:** The tree is built the first time you call `ast()` and reused on every call after that.
- **Programmatic compilation:** If you invoke the parser and compiler directly in Java instead of through `javac`, pass `CompilerOption.GENERATE_AST` to both.

## Runtime ASTs

At runtime, enable `CompilerOption.GENERATE_AST` on `RuntimeHandlebars.builder()`. The same `ast()` accessor is available on templates resolved by the runtime:

```java
import dev.handlebarsjava.parser.CompilerOption;
import dev.handlebarsjava.runtime.RuntimeHandlebars;

var handlebars = RuntimeHandlebars.builder()
    .withOptions(CompilerOption.GENERATE_AST)
    .withLoader(loader)
    .build();

var template = handlebars.getTemplate("invoice.hbs");
var ast = template.ast();
```

### Caching behavior

- **One accessor everywhere:** `ast()` works the same for precompiled and runtime templates, including `getInlineTemplate(...)` and `getModelTemplate(...)`.
- **Joint invalidation:** Evicting a template from the cache removes both the executable template and its AST together.
- **No-op cache:** If you configure `TemplateCache.NOOP`, neither the executable template nor the AST is cached.
- **Option requirement:** `ast()` returns `null` unless `CompilerOption.GENERATE_AST` was enabled when the template was compiled or parsed.

### Standalone parsing without an engine

Just want to analyze a template string without setting up a build-time or runtime engine? Call `HandlebarsParser#analyze` directly (requires the parser module and ANTLR runtime):

```java
var ast = new HandlebarsParser().analyze("invoice.hbs", source);
```

## Querying nodes, references, and spans

Import `Node` and `Reference` from `dev.handlebarsjava.ast` to traverse structural blocks, variable references, and exact source locations:

```java
import dev.handlebarsjava.ast.Node;
import dev.handlebarsjava.ast.Reference;

// Find all block constructs ({{#if}}, {{#each}}, custom blocks, etc.)
var blocks = ast.nodes(Node.BlockNode.class).toList();

// Find all unescaped interpolations ({{{...}}} or {{& ...}})
var unescaped = ast.nodes(Node.OutputNode.class)
    .filter(output -> !output.escaped())
    .toList();

// Collect positional arguments and hash values in source order
var arguments = ast.references().stream()
    .filter(reference -> reference.kind() == Reference.Kind.ARGUMENT
                      || reference.kind() == Reference.Kind.HASH_VALUE)
    .toList();
```

- **Exact source order:** `ast.references()` returns references in the exact order they appear in the template, including duplicates.
- **Source locations (`SourceSpan`):** Every node and reference includes a `SourceSpan` with UTF-16 code unit offsets (inclusive start, exclusive end), 1-based line numbers, and 0-based column numbers—handy for highlighting diagnostics or slicing snippets directly out of `ast.source()`.

## Recipes

Because the AST captures pure syntax, a bare expression like `{{foo}}` could turn out to be a variable, a zero-argument helper, or a partial once rendered. The recipes below show how to gather syntactic candidates that you can cross-check against your registered helpers and partials.

### Collect helper candidates

Any path in a head position (`SECTION_HEAD`, `SUBEXPRESSION_HEAD`, `DECORATOR_HEAD`) is guaranteed to be a call. A plain `OUTPUT` expression is definitely a helper call when it passes arguments or hash pairs; otherwise, it may simply be a variable lookup:

```java
import java.util.EnumSet;
import java.util.Set;
import java.util.TreeSet;

var heads = EnumSet.of(
    Reference.Kind.SECTION_HEAD,
    Reference.Kind.SUBEXPRESSION_HEAD,
    Reference.Kind.DECORATOR_HEAD);

// Definite calls: {{#each items}}, {{#if (eq a b)}}
Set<String> calls = new TreeSet<>();
ast.references().stream()
    .filter(reference -> heads.contains(reference.kind()))
    .forEach(reference -> calls.add(reference.path()));

// Output tags with arguments, e.g. {{upper name}} or {{link href=url}}
ast.nodes(Node.OutputNode.class)
    .map(Node.OutputNode::call)
    .filter(call -> !call.arguments().isEmpty() || !call.hash().isEmpty())
    .filter(call -> call.target() instanceof Expression.PathNode)
    .forEach(call -> calls.add(((Expression.PathNode) call.target()).path()));
```

Filter out the built-in helpers (`if`, `each`, `with`, `unless`, `lookup`, `log`) and your own registered helpers to spot unknown helper calls. Treat a bare `{{name}}` without arguments as a candidate rather than a confirmed helper call.

### Collect partial references

`PartialNode` covers inline (`{{> p}}`), block (`{{#> p}}`), and inheritance (`{{</* p */>}}`) partials. Static targets use paths or literals, while dynamic targets like `{{> (lookup . "x")}}` are resolved at render time:

```java
import dev.handlebarsjava.ast.Expression;

var partials = ast.nodes(Node.PartialNode.class).toList();

// Statically resolvable partial names
var names = partials.stream()
    .filter(partial -> !partial.dynamic())
    .map(partial -> partial.name() instanceof Expression.PathNode path
        ? path.path()
        : partial.name().toString())
    .distinct()
    .toList();

// Partials whose target is computed at render time
var dynamic = partials.stream().filter(Node.PartialNode::dynamic).toList();

// Partials called with an explicit context or hash arguments
var withData = partials.stream()
    .filter(partial -> partial.context() != null || !partial.hash().isEmpty())
    .toList();
```

### Collect block helpers and their usage

```java
// Names of all {{#name}} sections (excluding inverted {{^name}} and decorators)
var sections = ast.nodes(Node.BlockNode.class)
    .filter(block -> block.kind() == Node.BlockKind.SECTION)
    .map(block -> ((Expression.PathNode) block.head().target()).path())
    .distinct()
    .toList();

// Blocks that declare block params: {{#each items as |item i|}}
var withParams = ast.nodes(Node.BlockNode.class)
    .filter(block -> !block.blockParams().isEmpty())
    .toList();
```

### Collect data and context references

```java
// Everything read from the model, e.g. user.name (arguments, hash values, outputs)
var data = ast.references().stream()
    .filter(reference -> reference.kind() == Reference.Kind.OUTPUT
                      || reference.kind() == Reference.Kind.ARGUMENT
                      || reference.kind() == Reference.Kind.HASH_VALUE)
    .map(Reference::path)
    .distinct()
    .toList();

// Parent-scope and @data lookups
var parentScope = ast.references().stream()
    .filter(reference -> reference.path().startsWith("../"))
    .toList();
var dataVars = ast.references().stream()
    .filter(reference -> reference.path().startsWith("@"))
    .toList();
```

### Report locations

Pair any query result with `SourceSpan` to point directly at the matching snippet in the template source:

```java
for (var reference : ast.references()) {
   var span = reference.span();
    System.out.printf("%s at line %d: %s%n",
                      reference.path(), span.startLine(), ast.source().substring(span.startOffset(), span.endOffset()));
}
```

## See also

- [Testing templates]({{< ref "testing" >}}) — Assert AST structure in JUnit 5 tests with `hasAst(Consumer<TemplateNode>)`
- [Build-time engine]({{< ref "/docs/engines/build-time" >}}) — Configure annotation processor compiler options
- [Runtime engine]({{< ref "/docs/engines/runtime" >}}) — Configure `TemplateCache` and `RuntimeHandlebars` options
- [Template linter]({{< ref "/docs/reference/linter" >}}) — Run static checks built on the parsed AST