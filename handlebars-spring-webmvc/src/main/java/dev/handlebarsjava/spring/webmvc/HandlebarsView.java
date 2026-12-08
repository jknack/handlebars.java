/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.webmvc;

import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.TemplateException;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateCache;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.web.servlet.support.RequestContextUtils;
import org.springframework.web.servlet.view.AbstractTemplateView;

/**
 * Renders a Handlebars template, or one of its {@code {{#fragment "name"}}} blocks, with the Spring model as
 * context and the request locale as render locale.
 */
public class HandlebarsView extends AbstractTemplateView {
    private @Nullable Handlebars handlebars;
    private @Nullable String fragment;

    private boolean devMode;

    /** Creates a new Handlebars view. */
    public HandlebarsView() {}

    /**
     * Sets the Handlebars engine used to resolve and render the template.
     *
     * @param handlebars Handlebars engine instance
     */
    public void setHandlebars(Handlebars handlebars) {
        this.handlebars = handlebars;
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
    public boolean checkResource(Locale locale) {
        try {
            engine().getTemplate(getUrl());
            return true;
        } catch (TemplateException.NotFound | IllegalArgumentException e) {
            return false;
        }
    }

    @Override
    protected void renderMergedTemplateModel(
            Map<String, Object> model, HttpServletRequest request, HttpServletResponse response) throws Exception {
        var renderer = engine().<Object>renderer(getUrl()).locale(RequestContextUtils.getLocale(request));
        if (fragment != null) {
            renderer = renderer.fragment(fragment);
        }
        renderer.to(model, response.getWriter());
    }

    private Handlebars engine() {
        if (handlebars == null) {
            throw new IllegalStateException("No Handlebars engine set on view '" + getBeanName() + "'");
        }
        if (devMode
                && handlebars instanceof RuntimeHandlebars runtime
                && runtime.cache() instanceof TemplateCache.Evictable cache) {
            cache.clear();
        }
        return handlebars;
    }
}
