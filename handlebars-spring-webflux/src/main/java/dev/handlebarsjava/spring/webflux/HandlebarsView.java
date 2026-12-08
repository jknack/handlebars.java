/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.webflux;

import static java.util.Objects.requireNonNull;

import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateCache;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.result.view.AbstractUrlBasedView;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

/**
 * Renders a Handlebars template, or one of its {@code {{#fragment "name"}}} blocks, with the Spring model as
 * context and the exchange locale as render locale.
 *
 * <p>The body is rendered completely before anything is written, so a rendering failure still produces an error
 * response. Rendering runs on the subscribing thread unless a {@link Scheduler} is set with {@link
 * #setScheduler(Scheduler)}; set one when helpers or model objects block.
 */
public class HandlebarsView extends AbstractUrlBasedView {
    private @Nullable Handlebars handlebars;
    private @Nullable String fragment;
    private Scheduler scheduler = Schedulers.immediate();
    private boolean devMode;

    /** Creates a new Handlebars view; set the engine and the template name before rendering. */
    public HandlebarsView() {}

    /**
     * Creates a view for a template, for returning it directly from a controller.
     *
     * @param handlebars Handlebars engine used to load and render the template
     * @param template template name
     * @param scheduler scheduler rendering runs on
     */
    public HandlebarsView(Handlebars handlebars, String template, Scheduler scheduler) {
        this.handlebars = requireNonNull(handlebars, "The Handlebars engine is required.");
        this.scheduler = requireNonNull(scheduler, "The scheduler is required.");
        setUrl(template);
    }

    /**
     * Creates a view for a template, for returning it directly from a controller. The {@link Handlebars} engine is
     * taken from the application context of the exchange being rendered.
     *
     * @param template template name
     * @param scheduler scheduler rendering runs on
     */
    public HandlebarsView(String template, Scheduler scheduler) {
        this.scheduler = requireNonNull(scheduler, "The scheduler is required.");
        setUrl(template);
    }

    /**
     * Sets the Handlebars engine used to resolve and render the template.
     *
     * @param handlebars Handlebars engine instance
     */
    public void setHandlebars(Handlebars handlebars) {
        this.handlebars = handlebars;
    }

    /**
     * Sets the scheduler rendering runs on. Defaults to {@link Schedulers#immediate()}, which renders on the
     * subscribing thread.
     *
     * @param scheduler scheduler to render on
     */
    public void setScheduler(Scheduler scheduler) {
        this.scheduler = requireNonNull(scheduler, "The scheduler is required.");
    }

    /**
     * Returns the scheduler rendering runs on.
     *
     * @return render scheduler
     */
    public Scheduler getScheduler() {
        return scheduler;
    }

    /**
     * Enables or disables development mode, which clears evictable template caches before every lookup. See
     * {@link HandlebarsViewResolver#setDevMode(boolean)}.
     *
     * @param devMode {@code true} to reload template sources on every render
     */
    public void setDevMode(boolean devMode) {
        this.devMode = devMode;
    }

    /**
     * Restricts rendering to the named {@code {{#fragment}}} block, or renders the whole template when {@code null}.
     *
     * @param fragment fragment name, or {@code null} to render the entire template
     */
    public void setFragment(@Nullable String fragment) {
        this.fragment = fragment;
    }

    /**
     * Returns the fragment name configured on this view, if any.
     *
     * @return fragment name, or {@code null} when rendering the whole template
     */
    public @Nullable String getFragment() {
        return fragment;
    }

    @Override
    public boolean checkResourceExists(Locale locale) {
        try {
            engine().getTemplate(getUrl());
            return true;
        } catch (TemplateException.NotFound e) {
            return false;
        }
    }

    @Override
    protected Mono<Void> renderInternal(
            Map<String, Object> model, @Nullable MediaType contentType, ServerWebExchange exchange) {
        var charset = contentType != null && contentType.getCharset() != null
                ? contentType.getCharset()
                : getDefaultCharset();
        var locale = exchange.getLocaleContext().getLocale();
        var response = exchange.getResponse();
        return Mono.fromCallable(() -> {
                    var renderer = engine(exchange).<Object>renderer(getUrl());
                    if (locale != null) {
                        renderer = renderer.locale(locale);
                    }
                    if (fragment != null) {
                        renderer = renderer.fragment(fragment);
                    }
                    return renderer.render(model).getBytes(charset);
                })
                .subscribeOn(scheduler)
                .flatMap(bytes -> {
                    response.getHeaders().setContentLength(bytes.length);
                    return response.writeWith(Mono.just(response.bufferFactory().wrap(bytes)));
                });
    }

    private Handlebars engine() {
        return engine(null);
    }

    private Handlebars engine(@Nullable ServerWebExchange exchange) {
        if (handlebars == null) {
            var context = exchange == null ? null : exchange.getApplicationContext();
            if (context == null) {
                throw new IllegalStateException("No Handlebars engine set on view '" + getBeanName() + "'");
            }
            handlebars = context.getBean(Handlebars.class);
        }
        if (devMode
                && handlebars instanceof RuntimeHandlebars runtime
                && runtime.cache() instanceof TemplateCache.Evictable cache) {
            cache.clear();
        }
        return handlebars;
    }
}
