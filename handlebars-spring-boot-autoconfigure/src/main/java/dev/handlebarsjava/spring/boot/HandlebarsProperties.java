/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.boot;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.Ordered;

/** Configuration properties for the Handlebars engine and its Spring MVC or WebFlux view resolver. */
@ConfigurationProperties("spring.handlebars")
public class HandlebarsProperties {
    /** Whether to enable the Handlebars autoconfiguration. */
    private boolean enabled = true;

    /** Classpath directory the templates are loaded from. */
    private String path = "templates";

    /** Extension appended to template names. */
    private String suffix = ".hbs";

    /** Whether to cache resolved views. Templates themselves stay cached unless dev-mode is on. */
    private boolean cache = true;

    /** Whether to pick up template edits without a restart. Disables the view cache. Not for production. */
    private boolean devMode;

    /** Content-Type value written to the response. */
    private String contentType = "text/html;charset=UTF-8";

    /** Whether all request attributes are added to the model before rendering. */
    private boolean exposeRequestAttributes;

    /** Whether all HttpSession attributes are added to the model before rendering. */
    private boolean exposeSessionAttributes;

    /** Whether the Spring RequestContext is exposed to the model. */
    private boolean exposeSpringMacroHelpers = true;

    /** View names that can be resolved; all of them when empty. */
    private String[] viewNames;

    /** Order of the view resolver in the chain. */
    private int order = Ordered.LOWEST_PRECEDENCE - 5;

    /** Settings that only apply to Spring WebFlux applications. */
    private final Webflux webflux = new Webflux();

    /** Creates a properties instance initialized with default settings. */
    public HandlebarsProperties() {}

    /**
     * Returns whether Handlebars autoconfiguration is enabled.
     *
     * @return {@code true} when autoconfiguration is enabled
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Sets whether Handlebars autoconfiguration is enabled.
     *
     * @param enabled {@code true} to enable autoconfiguration
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * Returns the classpath directory templates are loaded from.
     *
     * @return classpath template directory
     */
    public String getPath() {
        return path;
    }

    /**
     * Sets the classpath directory templates are loaded from.
     *
     * @param path classpath template directory
     */
    public void setPath(String path) {
        this.path = path;
    }

    /**
     * Returns the extension appended to template names.
     *
     * @return template filename suffix
     */
    public String getSuffix() {
        return suffix;
    }

    /**
     * Sets the extension appended to template names.
     *
     * @param suffix template filename suffix
     */
    public void setSuffix(String suffix) {
        this.suffix = suffix;
    }

    /**
     * Returns whether compiled templates are cached by the engine.
     *
     * @return {@code true} to cache templates
     */
    public boolean isCache() {
        return cache;
    }

    /**
     * Sets whether compiled templates are cached by the engine.
     *
     * @param cache {@code true} to cache templates
     */
    public void setCache(boolean cache) {
        this.cache = cache;
    }

    /**
     * Returns whether development mode is enabled to reload templates without restarting.
     *
     * @return {@code true} if development mode is enabled
     */
    public boolean isDevMode() {
        return devMode;
    }

    /**
     * Sets whether development mode is enabled. Disables view caching; not for production.
     *
     * @param devMode {@code true} to enable development mode
     */
    public void setDevMode(boolean devMode) {
        this.devMode = devMode;
    }

    /**
     * Returns the {@code Content-Type} header value written to responses.
     *
     * @return response content type
     */
    public String getContentType() {
        return contentType;
    }

    /**
     * Sets the {@code Content-Type} header value written to responses.
     *
     * @param contentType response content type
     */
    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    /**
     * Returns whether all request attributes are added to the model before rendering.
     *
     * @return {@code true} if request attributes are exposed
     */
    public boolean isExposeRequestAttributes() {
        return exposeRequestAttributes;
    }

    /**
     * Sets whether all request attributes are added to the model before rendering.
     *
     * @param exposeRequestAttributes {@code true} to expose request attributes
     */
    public void setExposeRequestAttributes(boolean exposeRequestAttributes) {
        this.exposeRequestAttributes = exposeRequestAttributes;
    }

    /**
     * Returns whether all HTTP session attributes are added to the model before rendering.
     *
     * @return {@code true} if session attributes are exposed
     */
    public boolean isExposeSessionAttributes() {
        return exposeSessionAttributes;
    }

    /**
     * Sets whether all HTTP session attributes are added to the model before rendering.
     *
     * @param exposeSessionAttributes {@code true} to expose session attributes
     */
    public void setExposeSessionAttributes(boolean exposeSessionAttributes) {
        this.exposeSessionAttributes = exposeSessionAttributes;
    }

    /**
     * Returns whether the Spring {@code RequestContext} is exposed to the model.
     *
     * @return {@code true} if Spring macro helpers are exposed
     */
    public boolean isExposeSpringMacroHelpers() {
        return exposeSpringMacroHelpers;
    }

    /**
     * Sets whether the Spring {@code RequestContext} is exposed to the model.
     *
     * @param exposeSpringMacroHelpers {@code true} to expose Spring macro helpers
     */
    public void setExposeSpringMacroHelpers(boolean exposeSpringMacroHelpers) {
        this.exposeSpringMacroHelpers = exposeSpringMacroHelpers;
    }

    /**
     * Returns the view name patterns resolved by this resolver, or {@code null} for all view names.
     *
     * @return allowed view name patterns, or {@code null}
     */
    public String[] getViewNames() {
        return viewNames;
    }

    /**
     * Sets the view name patterns resolved by this resolver.
     *
     * @param viewNames view name patterns, or {@code null} for all
     */
    public void setViewNames(String[] viewNames) {
        this.viewNames = viewNames;
    }

    /**
     * Returns the order of the view resolver in Spring MVC's resolver chain.
     *
     * @return view resolver order
     */
    public int getOrder() {
        return order;
    }

    /**
     * Sets the order of the view resolver in Spring MVC's resolver chain.
     *
     * @param order view resolver order
     */
    public void setOrder(int order) {
        this.order = order;
    }

    /**
     * Returns the Spring WebFlux specific settings.
     *
     * @return WebFlux settings
     */
    public Webflux getWebflux() {
        return webflux;
    }

    /** Spring WebFlux specific settings. */
    public static class Webflux {
        /**
         * Scheduler views render on: none, bounded-elastic, parallel or the name of a Scheduler bean. Defaults to the
         * bean named handlebarsScheduler when present, otherwise views render on the subscribing thread.
         */
        private String scheduler;

        /**
         * Schedulers for views whose template name matches an Ant-style pattern, in order; the first match wins.
         * Values take the same forms as the scheduler property.
         */
        private Map<String, String> schedulerRules = new LinkedHashMap<>();

        /** Creates WebFlux settings initialized with default values. */
        public Webflux() {}

        /**
         * Returns the scheduler views render on.
         *
         * @return scheduler name, or {@code null} for the default
         */
        public String getScheduler() {
            return scheduler;
        }

        /**
         * Sets the scheduler views render on.
         *
         * @param scheduler none, bounded-elastic, parallel or a Scheduler bean name
         */
        public void setScheduler(String scheduler) {
            this.scheduler = scheduler;
        }

        /**
         * Returns the schedulers by view name pattern.
         *
         * @return scheduler names by pattern, in order
         */
        public Map<String, String> getSchedulerRules() {
            return schedulerRules;
        }

        /**
         * Sets the schedulers by view name pattern.
         *
         * @param schedulerRules scheduler names by pattern, in order
         */
        public void setSchedulerRules(Map<String, String> schedulerRules) {
            this.schedulerRules = schedulerRules;
        }
    }
}
