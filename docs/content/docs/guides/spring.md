---
title: Spring Boot, WebMVC, and WebFlux
weight: 10
---

Handlebars.java integrates with both Spring WebMVC and Spring WebFlux, with zero-config auto-configuration for Spring Boot 4. It works with runtime templates (`RuntimeHandlebars`) and precompiled build-time templates (`TemplateRegistry`).

| Stack | Spring Boot starter | Standalone module |
|---|---|---|
| Spring WebMVC (Servlet) | `handlebars-spring-boot-starter` | `handlebars-spring-webmvc` |
| Spring WebFlux (Reactive) | `handlebars-spring-boot-starter-webflux` | `handlebars-spring-webflux` |

> **Automatic stack detection:** Spring Boot auto-configuration selects the Servlet or Reactive view resolver based on your application type. Everything in [Spring Boot starter](#spring-boot-starter) applies to both stacks unless noted otherwise.

## Spring Boot starter

For Spring Boot 4 WebMVC applications, add `handlebars-spring-boot-starter`. It pulls in `spring-boot-starter-webmvc`, `handlebars-runtime`, and `handlebars-spring-webmvc` (for WebFlux, use `handlebars-spring-boot-starter-webflux` as shown in [Spring WebFlux](#spring-webflux)):

{{< tabs >}}

{{< tab name="Maven" >}}
```xml
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-spring-boot-starter</artifactId>
  <version>%VERSION%</version>
</dependency>
```
{{< /tab >}}

{{< tab name="Gradle" >}}
```groovy
dependencies {
    implementation 'dev.handlebarsjava:handlebars-spring-boot-starter:%VERSION%'
}
```
{{< /tab >}}

{{< /tabs >}}

Out of the box, the starter configures both the `Handlebars` engine and the matching `HandlebarsViewResolver`:

- **Template loading:** Resolves templates from `classpath:/templates/*.hbs`.
- **Localization:** Connects `{{i18n}}` to Spring's `MessageSource` using the incoming request's `Locale`.
- **Helper and decorator beans:** Registers every `Helper` and `Decorator` Spring bean under its bean name.
- **Constructor-injected providers:** Instantiates helper provider classes through `SpringHelperFactory`, so constructor injection works out of the box.
- **Custom cache and policy:** Picks up a single `TemplateCache` or `TemplatePolicy` bean if present in your context.
- **Jackson 3 integration:** When `handlebars-jackson` is on the classpath alongside a Jackson 3 `ObjectMapper` bean, JSON helpers use that mapper automatically.

### Customizing the engine

To tweak the auto-configured `Handlebars` instance without replacing it, register one or more `HandlebarsBuilderCustomizer` beans (runtime engine only) or `HandlebarsEngineCustomizer` beans (any engine). They are applied last, in `@Order` sequence.

If you need full control, define your own `Handlebars` or `handlebarsViewResolver` bean to replace the auto-configured defaults completely.

### Precompiled (build-time) templates

Spring doesn't auto-discover generated `TemplateRegistry` classes, so register each one as a `@Bean`:

```java
import dev.handlebarsjava.TemplateRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import templates.Templates;

@Configuration
public class HandlebarsConfig {

    @Bean
    TemplateRegistry templates() {
        return new Templates();
    }
}
```

`TemplateRegistry` beans are added to the auto-configured engine in bean order:

- **Hybrid (with `handlebars-runtime`):** Combines precompiled registries with classpath templates—precompiled templates take precedence when names match.
- **Build-time only (without `handlebars-runtime`):** Builds a lightweight `Handlebars` engine from your registries alone, keeping the same `MessageSource`, `SpringHelperFactory`, and `Helper`/`Decorator` beans.

For a build-time-only application, add `handlebars-spring-boot-autoconfigure` and either `handlebars-spring-webmvc` or `handlebars-spring-webflux` instead of the starter, since `handlebars-runtime` is an optional dependency of the auto-configuration. Runtime-only properties (`path`, `suffix`, and `dev-mode` template reloading) do not apply to precompiled templates.

### Configuration properties

| Property | Default | Description |
|---|---|---|
| `spring.handlebars.enabled` | `true` | Enables or disables Handlebars auto-configuration |
| `spring.handlebars.path` | `templates` | Classpath directory containing templates |
| `spring.handlebars.suffix` | `.hbs` | File extension appended to view names |
| `spring.handlebars.cache` | `true` | Caches compiled templates in the engine; `false` compiles on every lookup. Spring's own view cache is always disabled |
| `spring.handlebars.dev-mode` | `false` (`true` with DevTools) | Reloads template edits without a restart and disables view caching. An explicit value always wins; set `spring.devtools.add-properties=false` to disable the DevTools default |
| `spring.handlebars.content-type` | `text/html;charset=UTF-8` | HTTP response `Content-Type` header |
| `spring.handlebars.expose-request-attributes` | `false` | **(WebMVC only)** Exposes request attributes in the template model |
| `spring.handlebars.expose-session-attributes` | `false` | **(WebMVC only)** Exposes session attributes in the template model |
| `spring.handlebars.expose-spring-macro-helpers` | `true` | **(WebMVC only)** Exposes Spring's `RequestContext` helper model |
| `spring.handlebars.view-names` | All views | Restricts which view names this resolver handles |
| `spring.handlebars.order` | `LOWEST_PRECEDENCE - 5` | Position of the resolver in Spring's view resolver chain |
| `spring.handlebars.webflux.scheduler` | `none` | **(WebFlux only)** Default scheduler for rendering (`none`, `bounded-elastic`, `parallel`, or a `Scheduler` bean name) |
| `spring.handlebars.webflux.scheduler-rules` | None | **(WebFlux only)** Ordered map of Ant-style view-name patterns to schedulers; first match wins |

## Rendering views and fragments

`HandlebarsViewResolver` maps Spring MVC view names (combined with the configured `path` and `suffix`) to Handlebars templates, using the MVC model as the template context and the request `Locale` as the render locale:

```java
@Controller
public class UserController {

    @GetMapping("/users")
    public String listUsers(Model model) {
        model.addAttribute("users", userService.findAll());
        return "users"; // renders templates/users.hbs
    }

    @GetMapping("/users/list")
    public String userListFragment(Model model) {
        model.addAttribute("users", userService.findAll());
        return "users :: list"; // renders only {{#fragment "list"}} in users.hbs
    }
}
```

- **Fragment syntax (`view :: fragment`):** Returning `"users :: list"` renders only the `{{#fragment "list"}}` block inside `users.hbs`—ideal for HTMX partial swaps.
- **View resolver chaining:** Unknown template names resolve to `null`, allowing subsequent view resolvers in the chain to handle them.

## Standalone Spring WebMVC

If you're using Spring WebMVC without Spring Boot, add `handlebars-spring-webmvc` directly (`spring-webmvc` and the Servlet API are `provided` dependencies):

{{< tabs >}}

{{< tab name="Maven" >}}
```xml
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-spring-webmvc</artifactId>
  <version>%VERSION%</version>
</dependency>
```
{{< /tab >}}

{{< tab name="Gradle" >}}
```groovy
dependencies {
    implementation 'dev.handlebarsjava:handlebars-spring-webmvc:%VERSION%'
}
```
{{< /tab >}}

{{< /tabs >}}

Configure `Handlebars` and `HandlebarsViewResolver` as Spring beans:

```java
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateLoader;
import dev.handlebarsjava.spring.HandlebarsViewResolver;
import dev.handlebarsjava.spring.SpringHelperFactory;
import dev.handlebarsjava.spring.SpringMessages;
import org.springframework.context.ApplicationContext;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class WebMvcConfig {

    @Bean
    Handlebars handlebars(MessageSource messages, ApplicationContext context) {
        return RuntimeHandlebars.builder()
                .withLoader(TemplateLoader.classpath("templates", ".hbs"))
                .withMessages(SpringMessages.of(messages)) // Spring messages for {{i18n}}
                .withHelperFactory(new SpringHelperFactory(context.getAutowireCapableBeanFactory()))
                .build();
    }

    @Bean
    HandlebarsViewResolver viewResolver(Handlebars handlebars) {
        return new HandlebarsViewResolver(handlebars);
    }
}
```

To use precompiled templates instead, replace the runtime builder with `Handlebars.builder().withRegistry(new Templates())`—`HandlebarsViewResolver` works with any `Handlebars` instance.

A few options to keep in mind when configuring `HandlebarsViewResolver` manually:

- **Content type:** Views default to `text/html;charset=UTF-8`; override with `resolver.setContentType(...)`.
- **Development mode:** Call `resolver.setDevMode(true)` during development to pick up template edits without restarting (runtime engine only; precompiled templates are not reloaded).
- **Spring MVC options:** Standard `AbstractTemplateViewResolver` settings such as `exposeRequestAttributes` and `exposeSessionAttributes` are available on the resolver.
- **Dependency injection:** Without `SpringHelperFactory`, helper provider classes registered by `Class<?>` require a public no-argument constructor.

## Spring WebFlux

`handlebars-spring-webflux` provides a reactive `HandlebarsViewResolver` and `HandlebarsView`. Views are returned and rendered the usual WebFlux way, including fragments and reactive model attributes:

```java
@Controller
public class UserController {

    @GetMapping("/users")
    public String listUsers(Model model) {
        model.addAttribute("users", userService.findAll()); // Flux<User> resolved before rendering
        return "users"; // or "users :: list" for a fragment
    }
}
```

Templates are rendered completely before writing the response, so a rendering error still produces an error response instead of a truncated page. The render locale comes from the `ServerWebExchange`, and `Mono`/`Flux` model attributes are resolved automatically before rendering.

For Spring Boot 4, add `handlebars-spring-boot-starter-webflux`. It pulls in `spring-boot-starter-webflux`, `handlebars-runtime`, and `handlebars-spring-webflux`, and uses the same auto-configuration described above:

{{< tabs >}}

{{< tab name="Maven" >}}
```xml
<dependency>
  <groupId>dev.handlebarsjava</groupId>
  <artifactId>handlebars-spring-boot-starter-webflux</artifactId>
  <version>%VERSION%</version>
</dependency>
```
{{< /tab >}}

{{< tab name="Gradle" >}}
```groovy
dependencies {
  implementation 'dev.handlebarsjava:handlebars-spring-boot-starter-webflux:%VERSION%'
}
```
{{< /tab >}}

{{< /tabs >}}

For a build-time-only WebFlux application, add `handlebars-spring-boot-autoconfigure` and `handlebars-spring-webflux` instead of the starter, and register your `TemplateRegistry` beans as shown above.

If you're using Spring WebFlux without Spring Boot, add `handlebars-spring-webflux` directly (`spring-webflux` is a `provided` dependency) and register the resolver with `WebFluxConfigurer`:

```java
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.spring.webflux.HandlebarsViewResolver;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.config.ViewResolverRegistry;
import org.springframework.web.reactive.config.WebFluxConfigurer;

@Configuration
public class WebFluxConfig implements WebFluxConfigurer {

    private final Handlebars handlebars;

    public WebFluxConfig(Handlebars handlebars) {
        this.handlebars = handlebars;
    }

    @Override
    public void configureViewResolvers(ViewResolverRegistry registry) {
        registry.viewResolver(new HandlebarsViewResolver(handlebars));
    }
}
```

### Choosing a scheduler

Rendering is CPU-bound and runs on the subscribing thread (an event-loop thread) by default, much like Jackson encoding. Offload rendering to another scheduler when helpers or model objects perform blocking work:

```java
import dev.handlebarsjava.spring.webflux.HandlebarsViewResolver;
import reactor.core.scheduler.Schedulers;

var resolver = new HandlebarsViewResolver(handlebars);
resolver.setScheduler(Schedulers.boundedElastic());                  // every view
resolver.addSchedulerRule("reports/**", Schedulers.boundedElastic()); // matching view names, first match wins
```

A controller can also return a `HandlebarsView` with its own scheduler, bypassing the resolver rules:

```java
import dev.handlebarsjava.spring.webflux.HandlebarsView;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

return Mono.just(new HandlebarsView("reports/monthly", Schedulers.boundedElastic()));
```

With Spring Boot, configure schedulers via properties (`none` by default, `bounded-elastic`, `parallel`, or the name of a `Scheduler` bean), or define a `Scheduler` bean named `handlebarsScheduler`. Keys under `scheduler-rules` are Ant-style view-name patterns evaluated in order (wrap patterns containing `/` or `*` in brackets so Spring Boot preserves the key verbatim):

```yaml
spring:
  handlebars:
    webflux:
      scheduler: none
      scheduler-rules:
        "[reports/**]": bounded-elastic
```

## See also

- [Rendering & output APIs]({{< ref "rendering" >}}) — Use `Renderer` and `{{#fragment}}` directly in Java
- [Internationalization (i18n)]({{< ref "i18n" >}}) — Configure `MessageSource` and locale-aware formatting
- [JSON support]({{< ref "json" >}}) — Use Jackson 3 models and JSON helpers
- [Helper providers]({{< ref "/docs/helpers/providers" >}}) — Register `@Helper.Provider` classes and `HelperFactory`