---
title: Fragment rendering
weight: 2
---

Fragment rendering lets you mark named slices inside a regular Handlebars template using `{{#fragment "name"}}...{{/fragment}}`, then render either the whole page or just the slice you need from Java. Instead of breaking every interactive widget into tiny separate partial files, you can keep full-page markup and partial updates together in one place—an ideal fit for HTMX, Turbo, or targeted UI updates.

Fragment blocks behave the same way in both the [build-time]({{< ref "/docs/engines/build-time" >}}) and [runtime]({{< ref "/docs/engines/runtime" >}}) engines.

## Defining fragments in a template

Wrap any section of your template in `{{#fragment "name"}}...{{/fragment}}`:

```handlebars
{{! templates/contacts/detail.hbs }}
<article class="contact-card">
  <h1>{{contact.name}}</h1>
  <p>{{contact.email}}</p>

  {{#fragment "archive-actions"}}
    <div id="archive-actions">
      {{#if contact.archived}}
        <button hx-post="/contacts/{{contact.id}}/unarchive"
                hx-target="#archive-actions"
                hx-swap="outerHTML">
          Unarchive
        </button>
      {{else}}
        <button hx-post="/contacts/{{contact.id}}/archive"
                hx-target="#archive-actions"
                hx-swap="outerHTML">
          Archive
        </button>
      {{/if}}
    </div>
  {{/fragment}}
</article>
```

- **Full-template rendering:** When you render the template normally (`handlebars.render("contacts/detail.hbs", model)`), `{{#fragment "archive-actions"}}` renders inline just like any other markup on the page.
- **Targeted fragment rendering:** When you select `"archive-actions"` on `Renderer`, Handlebars evaluates and emits **only** the body inside that fragment block.

## Rendering a fragment

Call `Renderer#fragment(String)` or `Renderer#fragment(TemplateFragment)` to render a named fragment to any supported output target (`String`, `byte[]`, `OutputStream`, `Writer`, `WritableByteChannel`, or `ByteBuffer`):

{{< tabs >}}

{{< tab name="Build-time" >}}
```java
import dev.handlebarsjava.Handlebars;
import templates.Templates;

var handlebars = Handlebars.builder()
        .withRegistry(new Templates())
        .build();

// Renders the full page
String fullPage = handlebars.render(Templates.contactsDetail(), model);

// Renders only {{#fragment "archive-actions"}}
String fragmentHtml = handlebars.renderer(Templates.contactsDetail())
        .fragment(Templates.ContactsDetail.ARCHIVE_ACTIONS)
        .render(model);
```

For every template that defines fragments, the generated registry includes a nested enum with `UPPER_SNAKE_CASE` constants for each fragment name:

- **No string typos:** Passing `Templates.ContactsDetail.ARCHIVE_ACTIONS` checks the fragment name at compile time.
- **Template matching:** The enum identifies the fragment name, but Java does not verify at compile time that the constant belongs to the selected template.
- **Name collisions:** If two fragments in the same template normalize to the same enum constant (such as `archive-actions` and `archive_actions`), compilation fails so you can rename one.
  {{< /tab >}}

{{< tab name="Runtime" >}}
```java
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.TemplateLoader;

var handlebars = RuntimeHandlebars.builder()
        .withLoader(TemplateLoader.classpath("templates", ".hbs"))
        .build();

// Renders the full page
String fullPage = handlebars.render("contacts/detail.hbs", model);

// Renders only {{#fragment "archive-actions"}}
String fragmentHtml = handlebars.renderer("contacts/detail.hbs")
        .fragment("archive-actions")
        .render(model);
```
{{< /tab >}}

{{< /tabs >}}

### Serving full pages and HTMX requests from one route

A single HTTP handler can check the `HX-Request` header and return either the full document or just the updated fragment—using the exact same template and model:

```java
String renderContact(Handlebars handlebars, ContactDetailPage model, boolean htmxRequest) {
    if (htmxRequest) {
        return handlebars.renderer("contacts/detail.hbs")
                .fragment("archive-actions")
                .render(model);
    }
    return handlebars.render("contacts/detail.hbs", model);
}
```

## Rendering multiple fragments (out-of-band swaps)

A template can contain as many named fragments as you need. When a user action updates more than one part of the page at once—such as refreshing a cart list while updating a header badge with HTMX `hx-swap-oob="true"`—define both fragments in the same template and pass them together to `fragment(...)`:

```handlebars
{{! templates/cart.hbs }}
<header>
  {{#fragment "cart-badge"}}
    <span id="cart-badge" hx-swap-oob="true">{{items.size}}</span>
  {{/fragment}}
</header>

<main>
  {{#fragment "cart-items"}}
    <ul id="cart-items">
      {{#each items}}
        <li>{{name}} — {{price}}</li>
      {{/each}}
    </ul>
  {{/fragment}}
</main>
```

```java
// With string names (runtime or build-time)
byte[] responseBytes = handlebars.renderer("cart.hbs")
        .fragment("cart-items", "cart-badge")
        .toBytes(model);

// Or with generated fragment enum constants (build-time)
byte[] typedBytes = handlebars.renderer(Templates.cart())
        .fragment(Templates.Cart.CART_ITEMS, Templates.Cart.CART_BADGE)
        .toBytes(model);
```

- **Order:** Fragments render in the exact order you pass them.
- **Replaces previous selection:** Calling `.fragment(...)` again on the same `Renderer` chain replaces the earlier selection. Passing an empty array is rejected.

### Adding a separator, prefix, or suffix

By default, selected fragments are concatenated back-to-back with no separator. When you want delimiters or wrapping around the rendered selection (for example, newlines between text snippets or an outer wrapper element), use `.fragmentSeparator(...)`:

```java
// Join selected fragments with a newline
String lines = handlebars.renderer("cart.hbs")
        .fragment("cart-items", "cart-badge")
        .fragmentSeparator("\n")
        .render(model);

// Join fragments and wrap the entire selection in a prefix and suffix
String wrapped = handlebars.renderer("cart.hbs")
        .fragment("cart-items", "cart-badge")
        .fragmentSeparator("\n", "<section>\n", "\n</section>")
        .render(model);
```

The prefix and suffix wrap the entire selection—even when only a single fragment is selected—and have no effect on full-template renders.

## Scoping, nesting, and rules

- **Context and inline partials:** Fragments run against the model passed to `render(...)` and see all `@data` variables, helpers, and `{{#*inline}}` partials declared in the template's outer scope.
- **Nested fragments:** Fragments can be nested inside one another. Rendering an outer fragment includes its inner fragments normally, while targeting an inner fragment renders only that inner block.
- **Unique names:** Every fragment name must be unique within a template.
- **Unknown fragments:** Requesting a fragment name that doesn't exist in the template throws a `TemplateException.FragmentNotFound`.
- **Template policies:** Under a restricted [`TemplatePolicy`]({{< ref "/docs/guides/template-policy" >}}), fragment blocks follow the policy's block and section permissions.

## See also

- [Rendering & output APIs]({{< ref "/docs/guides/rendering" >}}) — Full `Renderer` options (`locale`, `timeZone`, `clock`, `data`) and output targets
- [Template syntax]({{< ref "/docs/getting-started/template-syntax" >}}) — Partials, partial blocks, and inline partials
- [Build-time engine]({{< ref "/docs/engines/build-time" >}}) — Precompile templates with `handlebars-processor`
- [Runtime engine]({{< ref "/docs/engines/runtime" >}}) — Load and cache templates dynamically
