/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.webmvc;

import static java.util.Objects.requireNonNull;

import dev.handlebarsjava.Handlebars;
import org.springframework.web.servlet.view.AbstractTemplateViewResolver;
import org.springframework.web.servlet.view.AbstractUrlBasedView;

/**
 * Resolves view names to Handlebars templates. The view name, with the optional prefix and suffix, is the
 * template name given to the engine, so the engine's template loader decides where templates live. The view
 * name {@code "page :: name"} renders only the {@code {{#fragment "name"}}} block of {@code page}.
 *
 * <pre>{@code
 * @Bean
 * HandlebarsViewResolver viewResolver(Handlebars handlebars) {
 *     return new HandlebarsViewResolver(handlebars);
 * }
 * }</pre>
 *
 * Views are rendered as {@code text/html;charset=UTF-8} unless {@link #setContentType(String)} says otherwise.
 */
public class HandlebarsViewResolver extends AbstractTemplateViewResolver {
    private static final String FRAGMENT_SEPARATOR = "::";

    private final Handlebars handlebars;
    private boolean devMode;

    /**
     * Creates a view resolver backed by the given Handlebars engine, with content type defaulted to
     * {@code text/html;charset=UTF-8}.
     *
     * @param handlebars Handlebars engine used to load and render views
     */
    public HandlebarsViewResolver(Handlebars handlebars) {
        this.handlebars = requireNonNull(handlebars, "The Handlebars engine is required.");
        setViewClass(requiredViewClass());
        setContentType("text/html;charset=UTF-8");
        // A cached view would hold an already resolved template and bypass the engine's TemplateCache.
        setCache(false);
    }

    /**
     * Picks up template edits and new templates without a restart: for a
     * {@link dev.handlebarsjava.runtime.RuntimeHandlebars} engine whose cache is {@link
     * dev.handlebarsjava.runtime.TemplateCache.Evictable}, clears it before every lookup. Not for production.
     *
     * @param devMode {@code true} to enable development mode
     */
    public void setDevMode(boolean devMode) {
        this.devMode = devMode;
    }

    @Override
    protected Class<?> requiredViewClass() {
        return HandlebarsView.class;
    }

    @Override
    protected AbstractUrlBasedView buildView(String viewName) throws Exception {
        var separator = viewName.indexOf(FRAGMENT_SEPARATOR);
        var template =
                separator < 0 ? viewName : viewName.substring(0, separator).trim();
        var view = (HandlebarsView) super.buildView(template);
        view.setHandlebars(handlebars);
        view.setDevMode(devMode);
        if (separator >= 0) {
            view.setFragment(
                    viewName.substring(separator + FRAGMENT_SEPARATOR.length()).trim());
        }
        return view;
    }
}
