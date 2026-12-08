/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.webmvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.handlebarsjava.helper.I18nHelpers;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateLoader;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.View;

class HandlebarsViewResolverTest {
    private static final StaticMessageSource SPRING_MESSAGES = new StaticMessageSource();

    static {
        SPRING_MESSAGES.addMessage("welcome", Locale.ROOT, "Welcome {0}");
        SPRING_MESSAGES.addMessage("welcome", Locale.of("es"), "Bienvenido {0}");
    }

    private static final StaticWebApplicationContext CONTEXT = new StaticWebApplicationContext();

    static {
        CONTEXT.setServletContext(new MockServletContext());
        CONTEXT.refresh();
    }

    private final HandlebarsViewResolver resolver = resolver();

    private static HandlebarsViewResolver resolver() {
        var engine = RuntimeHandlebars.builder()
                .withLoader(TemplateLoader.classpath("templates", ".hbs"))
                .withHelpers("", I18nHelpers.class)
                .withMessages(SpringMessages.of(SPRING_MESSAGES))
                .build();
        var resolver = new HandlebarsViewResolver(engine);
        resolver.setApplicationContext(CONTEXT);
        return resolver;
    }

    private MockHttpServletResponse render(String viewName, Locale locale, Map<String, ?> model) throws Exception {
        var view = resolver.resolveViewName(viewName, locale);
        assertThat(view).isNotNull();
        var request = new MockHttpServletRequest();
        request.addPreferredLocale(locale);
        request.setAttribute(DispatcherServlet.WEB_APPLICATION_CONTEXT_ATTRIBUTE, CONTEXT);
        var response = new MockHttpServletResponse();
        view.render(model, request, response);
        return response;
    }

    @Test
    void rendersTemplateWithModelAndSpringMessages() throws Exception {
        var response = render("hello", Locale.ROOT, Map.of("name", "Ada"));

        assertThat(response.getContentAsString()).isEqualTo("Hello Ada! Welcome Ada\n");
        assertThat(response.getContentType()).isEqualTo("text/html;charset=UTF-8");
    }

    @Test
    void usesTheRequestLocale() throws Exception {
        var response = render("hello", Locale.of("es"), Map.of("name", "Ada"));

        assertThat(response.getContentAsString()).isEqualTo("Hello Ada! Bienvenido Ada\n");
    }

    @Test
    void rendersFragments() throws Exception {
        var response = render("users :: list", Locale.ROOT, Map.of("users", List.of("ana", "bob")));

        assertThat(response.getContentAsString()).isEqualTo("<ul><li>ana</li><li>bob</li></ul>");
    }

    @Test
    void rendersWholeTemplateWithoutFragmentSelector() throws Exception {
        var response = render("users", Locale.ROOT, Map.of("users", List.of("ana")));

        assertThat(response.getContentAsString()).startsWith("<h1>Users</h1>");
    }

    @Test
    void writesUtf8() throws Exception {
        var response = render("hello", Locale.ROOT, Map.of("name", "Åda"));

        assertThat(response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                .startsWith("Hello Åda!");
    }

    @Test
    void returnsNullForUnknownTemplates() throws Exception {
        assertThat(resolver.resolveViewName("missing", Locale.ROOT)).isNull();
        assertThat(resolver.resolveViewName("../secret", Locale.ROOT)).isNull();
    }

    @Test
    void doesNotCacheViews() throws Exception {
        View first = resolver.resolveViewName("hello", Locale.ROOT);

        assertThat(resolver.isCache()).isFalse();
        assertThat(resolver.resolveViewName("hello", Locale.ROOT)).isNotSameAs(first);
    }

    @Test
    void devModePicksUpEditsAndNewTemplates() throws Exception {
        var sources = new java.util.concurrent.ConcurrentHashMap<String, String>();
        sources.put("page", "v1");
        var engine = RuntimeHandlebars.builder().withLoader(sources::get).build();
        var dev = new HandlebarsViewResolver(engine);
        dev.setApplicationContext(CONTEXT);
        dev.setDevMode(true);
        var prod = new HandlebarsViewResolver(engine);
        prod.setApplicationContext(CONTEXT);

        assertThat(dev.resolveViewName("later", Locale.ROOT)).isNull();
        assertThat(renderWith(dev, "page")).isEqualTo("v1");
        sources.put("page", "v2");
        sources.put("later", "new");

        assertThat(renderWith(dev, "page")).isEqualTo("v2");
        assertThat(renderWith(dev, "later")).isEqualTo("new");
        assertThat(prod.resolveViewName("later", Locale.ROOT)).isNotNull();
    }

    @Test
    void devModeLeavesNonEvictableCachesAlone() throws Exception {
        var loads = new java.util.concurrent.atomic.AtomicInteger();
        var shared = new java.util.concurrent.ConcurrentHashMap<
                dev.handlebarsjava.runtime.TemplateCache.Key, dev.handlebarsjava.ExecutableTemplate<?>>();
        var engine = RuntimeHandlebars.builder()
                .withCache(shared::computeIfAbsent)
                .withLoader(name -> "v" + loads.incrementAndGet())
                .build();
        var dev = new HandlebarsViewResolver(engine);
        dev.setApplicationContext(CONTEXT);
        dev.setDevMode(true);

        assertThat(renderWith(dev, "page")).isEqualTo("v1");
        assertThat(renderWith(dev, "page")).isEqualTo("v1");
    }

    private static String renderWith(HandlebarsViewResolver resolver, String name) throws Exception {
        var view = resolver.resolveViewName(name, Locale.ROOT);
        var request = new MockHttpServletRequest();
        request.setAttribute(DispatcherServlet.WEB_APPLICATION_CONTEXT_ATTRIBUTE, CONTEXT);
        var response = new MockHttpServletResponse();
        view.render(Map.of(), request, response);
        return response.getContentAsString();
    }

    @Test
    void unknownFragmentFails() {
        assertThatThrownBy(() -> render("users :: nope", Locale.ROOT, Map.of())).hasMessageContaining("nope");
    }

    @Test
    void springMessagesReturnsNullForUnknownKeys() {
        assertThat(SpringMessages.of(SPRING_MESSAGES).message("nope", Locale.ROOT))
                .isNull();
    }

    @Test
    void viewWithoutEngineFails() {
        var view = new HandlebarsView();
        view.setFragment("list");

        assertThat(view.getFragment()).isEqualTo("list");
        assertThatThrownBy(() -> view.checkResource(Locale.ROOT)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void devModeCanBeTurnedOffAndIgnoresNonRuntimeEngines() {
        var other = dev.handlebarsjava.Handlebars.builder().build();
        var view = new HandlebarsView();
        view.setHandlebars(other);
        view.setDevMode(true);
        resolver.setDevMode(true);
        resolver.setDevMode(false);

        assertThat(view.checkResource(Locale.ROOT)).isFalse();
    }
}
