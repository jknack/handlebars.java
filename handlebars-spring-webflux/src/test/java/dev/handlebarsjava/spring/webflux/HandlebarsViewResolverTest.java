/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.webflux;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.helper.I18nHelpers;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateLoader;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.scheduler.Schedulers;

class HandlebarsViewResolverTest {
    private final HandlebarsViewResolver resolver = new HandlebarsViewResolver(RuntimeHandlebars.builder()
            .withLoader(TemplateLoader.classpath("templates", ".hbs"))
            .withHelpers("", I18nHelpers.class)
            .withMessages((key, locale) -> locale.getLanguage().equals("es") ? "Bienvenido {0}" : "Welcome {0}")
            .build());

    private MockServerWebExchange render(String viewName, Locale locale, Map<String, ?> model) {
        var view = resolver.resolveViewName(viewName, locale).block();
        assertThat(view).isNotNull();
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/").acceptLanguageAsLocales(locale));
        view.render(model, MediaType.TEXT_HTML, exchange).block();
        return exchange;
    }

    private String body(MockServerWebExchange exchange) {
        return exchange.getResponse().getBodyAsString().block();
    }

    @Test
    void rendersTemplateWithModelAndLocale() {
        var exchange = render("hello", Locale.of("es"), Map.of("name", "Ana"));
        assertThat(body(exchange)).isEqualTo("Hello Ana! Bienvenido Ana\n");
        assertThat(exchange.getResponse().getHeaders().getContentType()).isEqualTo(MediaType.TEXT_HTML);
        assertThat(exchange.getResponse().getHeaders().getContentLength()).isEqualTo(26);
    }

    @Test
    void rendersFragment() {
        var exchange = render("users :: list", Locale.ROOT, Map.of("users", List.of("a", "b")));
        assertThat(body(exchange)).isEqualTo("<ul><li>a</li><li>b</li></ul>");
    }

    @Test
    void unknownTemplateResolvesToEmpty() {
        assertThat(resolver.resolveViewName("missing", Locale.ROOT).block()).isNull();
    }

    @Test
    void rendersOnTheDefaultSchedulerOnlyWhenConfigured() {
        var thread = new AtomicReference<String>();
        resolver.setScheduler(Schedulers.fromExecutor(task -> {
            thread.set("custom");
            task.run();
        }));
        render("hello", Locale.ROOT, Map.of("name", "x"));
        assertThat(thread.get()).isEqualTo("custom");
    }

    @Test
    void schedulerRulesOverrideTheDefaultInOrder() {
        var used = new AtomicReference<String>();
        resolver.setScheduler(Schedulers.immediate());
        resolver.addSchedulerRule("us*", Schedulers.fromExecutor(task -> {
            used.set("users");
            task.run();
        }));
        resolver.addSchedulerRule("**", Schedulers.fromExecutor(task -> {
            used.set("all");
            task.run();
        }));
        render("users :: list", Locale.ROOT, Map.of("users", List.of()));
        assertThat(used.get()).isEqualTo("users");
        render("hello", Locale.ROOT, Map.of("name", "x"));
        assertThat(used.get()).isEqualTo("all");
    }

    @Test
    void viewReturnedFromAControllerRendersWithoutTheResolver() {
        var engine = RuntimeHandlebars.builder()
                .withLoader(TemplateLoader.classpath("templates", ".hbs"))
                .withHelpers("", I18nHelpers.class)
                .withMessages((key, locale) -> "Hi {0}")
                .build();
        var view = new HandlebarsView(engine, "hello", Schedulers.boundedElastic());
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/"));
        view.render(Map.of("name", "Bob"), MediaType.TEXT_HTML, exchange).block();
        assertThat(body(exchange)).isEqualTo("Hello Bob! Hi Bob\n");
    }

    @Test
    void viewWithoutEngineUsesTheApplicationContextBean() {
        var engine = RuntimeHandlebars.builder()
                .withLoader(TemplateLoader.classpath("templates", ".hbs"))
                .withHelpers("", I18nHelpers.class)
                .withMessages((key, locale) -> "Hi {0}")
                .build();
        var context = new org.springframework.context.support.StaticApplicationContext();
        context.getBeanFactory().registerSingleton("handlebars", engine);
        var mock = MockServerWebExchange.from(MockServerHttpRequest.get("/"));
        var exchange = new org.springframework.web.server.ServerWebExchangeDecorator(mock) {
            @Override
            public org.springframework.context.ApplicationContext getApplicationContext() {
                return context;
            }
        };
        new HandlebarsView("hello", Schedulers.immediate())
                .render(Map.of("name", "Bob"), MediaType.TEXT_HTML, exchange)
                .block();
        assertThat(body(mock)).isEqualTo("Hello Bob! Hi Bob\n");
    }

    @Test
    void renderingFailureSurfacesBeforeTheBodyIsWritten() {
        var view = new HandlebarsView(
                RuntimeHandlebars.builder()
                        .withLoader(TemplateLoader.classpath("templates", ".hbs"))
                        .build(),
                "does-not-exist",
                Schedulers.immediate());
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/"));
        assertThatThrownBy(() ->
                        view.render(Map.of(), MediaType.TEXT_HTML, exchange).block())
                .isInstanceOf(RuntimeException.class);
        assertThat(exchange.getResponse().isCommitted()).isFalse();
    }
}
