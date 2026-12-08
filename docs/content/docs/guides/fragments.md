---
title: Fragment rendering
weight: 2
---

Fragment rendering lets you define named slices inside a standard Handlebars template with `{{#fragment "name"}}...{{/fragment}}` and render either the entire template or an individual fragment from Java. Keeping full-page markup and partial update blocks in a single file avoids splitting every interactive component into separate partial templates—ideal for HTMX, Turbo, or partial page updates.

Fragment blocks work identically in both the [build-time]({{< ref "/docs/engines/build-time" >}}) and [runtime]({{< ref "/docs/engines/runtime" >}}) engines.

## Defining fragments in a template

Wrap any section of a template with `{{#fragment "name"}}...{{/fragment}}`:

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

- **Full-template rendering:** When you render the template normally (`handlebars.render("contacts/detail", model)`), `{{#fragment "archive-actions"}}` renders its body inline as part of the full HTML document.
- **Targeted fragment rendering:** When you select `"archive-actions"` on `Renderer`, Handlebars evaluates and emits **only** the body inside `{{#fragment "archive-actions"}}`.

## Rendering fragments in Java

Use `Renderer#fragment(String)` to render a single named fragment to a `String`, `byte[]`, `OutputStream`, `Writer`, `WritableByteChannel`, or `ByteBuffer`:

{{< tabs >}}

{{< tab name="Runtime" >}}
```java
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateLoader;

var handlebars = RuntimeHandlebars.builder()
        .withLoader(TemplateLoader.classpath("templates", ".hbs"))
        .build();

// Renders the entire template
String fullPage = handlebars.render("contacts/detail", model);

// Renders only {{#fragment "archive-actions"}}
String fragmentHtml = handlebars.renderer("contacts/detail")
        .fragment("archive-actions")
        .render(model);
```
{{< /tab >}}

{{< tab name="Build-time" >}}
```java
import dev.handlebarsjava.Handlebars;
import templates.Templates;

var handlebars = Handlebars.builder()
        .withRegistry(new Templates())
        .build();

// Renders the entire compiled template
String fullPage = handlebars.render(Templates.contactsDetail(), model);

// Renders only {{#fragment "archive-actions"}}
String fragmentHtml = handlebars.renderer(Templates.contactsDetail())
        .fragment("archive-actions")
        .render(model);
```
{{< /tab >}}

{{< tab name="@ModelTemplate" >}}
```java
import dev.handlebarsjava.ModelTemplate;

@ModelTemplate("contacts/detail")
public record ContactDetailPage(Contact contact) {}

// RuntimeHandlebars (or build-time Handlebars with Templates registry)
String fragmentHtml = handlebars.renderer(ContactDetailPage.class)
        .fragment("archive-actions")
        .render(new ContactDetailPage(contact));
```
{{< /tab >}}

{{< /tabs >}}

### Serving full pages and HTMX partial requests from one route

A single HTTP handler can inspect the `HX-Request` header and choose between the full page and the targeted fragment using the exact same template and model:

```java
String renderContact(Handlebars handlebars, ContactDetailPage model, boolean htmxRequest) {
    if (htmxRequest) {
        return handlebars.renderer("contacts/detail")
                .fragment("archive-actions")
                .render(model);
    }
    return handlebars.render("contacts/detail", model);
}
```

## Multiple fragments and out-of-band swaps

A template can declare multiple named fragments. When an action updates two parts of a page at once—such as appending an item to a list and updating a header badge via HTMX `hx-swap-oob="true"`—define both fragments in the same template and render them into the same output stream or buffer:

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
try (var session = handlebars.newSession()) {
    handlebars.renderer("cart").fragment("cart-items").writeTo(session.buffer(), model);
    handlebars.renderer("cart").fragment("cart-badge").writeTo(session.buffer(), model);
    byte[] responseBytes = session.buffer().toByteArray();
}
```

## Scoping, nesting, and rules

- **Context and inline partials:** Fragments execute against the model passed to `render(...)` and inherit `@data` variables, helpers, and `{{#*inline}}` partials declared in the template's outer scope.
- **Nested fragments:** Fragments can be nested. Rendering an outer fragment includes its inner fragments normally; targeting an inner fragment name renders only that inner block.
- **Duplicate fragment names:** Fragment names must be unique within a template.
- **Unknown fragment names:** Requesting a fragment name that is not defined in the template throws an `TemplateException.FragmentNotFound`.
- **Template policies:** Under a restricted [`TemplatePolicy`]({{< ref "/docs/guides/template-policy" >}}), fragment blocks follow the policy's block/section permissions.

## See also

- [Rendering & output APIs]({{< ref "/docs/guides/rendering" >}}) — Full `Renderer` options (`locale`, `timeZone`, `clock`, `data`) and output targets
- [Template syntax]({{< ref "/docs/getting-started/template-syntax" >}}) — Partials, partial blocks, and inline partials
- [Build-time engine]({{< ref "/docs/engines/build-time" >}}) — Precompile templates with `handlebars-processor`
- [Runtime engine]({{< ref "/docs/engines/runtime" >}}) — Load and cache templates dynamically