---
title: Handlebars.java
layout: hextra-home
---

{{< hextra/hero-headline logo="true" >}}
Handlebars templates for the JVM
{{< /hextra/hero-headline >}}

{{< hextra/hero-subtitle >}}
100% Handlebars.js compatible templating for Java 21+ with your choice of type-safe build-time compilation or dynamic runtime evaluation.
{{< /hextra/hero-subtitle >}}

{{< hextra/hero-button text="Documentation" link="docs" style="margin-top: 1.5rem;" >}}
{{< hextra/hero-button text="Get Started" link="docs/getting-started/quickstart" style="margin-top: 1.5rem; margin-left: 0.75rem;" >}}
{{< hextra/hero-button text="What's new in 5.0" link="docs/features" style="margin-top: 1.5rem; margin-left: 0.75rem;" >}}

{{< hextra/feature-grid cols="2" style="margin-top: 2.5rem;" >}}
{{< hextra/feature-card
icon="code"
title="100% Handlebars.js compatible"
link="docs/getting-started/template-syntax"
subtitle=`Clean, logic-light templates with full parity with the JavaScript reference.

- Full support for built-in helpers, block parameters, and subexpressions
- Fine-grained whitespace control and raw blocks
- Partials, partial blocks, and inline partials`
>}}
{{< hextra/feature-card
icon="template"
title="Mustache v1.3 compatible"
link="docs/getting-started/template-syntax"
subtitle=`Drop-in support for logicless Mustache templates.

- Passes the full Mustache v1.3.0 specification, including whitespace rules
- Template inheritance via partial blocks
- Dynamic lambdas supported on the runtime engine`
>}}
{{< hextra/feature-card
icon="cube"
title="Build-time engine"
link="docs/engines/build-time"
subtitle=`Compile templates into type-safe Java code during your build.

- Static checks catch invalid property bindings at compile time
- Direct access to records, JavaBeans, fields, and maps
- Fast execution and GraalVM-ready with zero runtime dependencies`
>}}
{{< hextra/feature-card
icon="lightning-bolt"
title="Runtime engine"
link="docs/engines/runtime"
subtitle=`Load, parse, and evaluate templates dynamically on the fly.

- Full feature parity with the build-time engine
- Load from the classpath, filesystem, inline strings, or custom loaders
- Built-in caching and seamless fallback with precompiled templates`
>}}
{{< /hextra/feature-grid >}}