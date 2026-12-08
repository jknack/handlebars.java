/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.webflux;

import static java.util.Objects.requireNonNull;

import dev.handlebarsjava.Handlebars;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.reactive.result.view.AbstractUrlBasedView;
import org.springframework.web.reactive.result.view.UrlBasedViewResolver;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

/**
 * Resolves view names to Handlebars templates. The view name, with the optional prefix and suffix, is the
 * template name given to the engine, so the engine's template loader decides where templates live. The view
 * name {@code "page :: name"} renders only the {@code {{#fragment "name"}}} block of {@code page}.
 *
 * <p>Rendering runs on the subscribing thread by default. Use {@link #setScheduler(Scheduler)} to move it
 * elsewhere, and {@link #addSchedulerRule(String, Scheduler)} to do so for matching view names only:
 *
 * <pre>{@code
 * var resolver = new HandlebarsViewResolver(handlebars);
 * resolver.addSchedulerRule("reports/**", Schedulers.boundedElastic());
 * registry.viewResolver(resolver);
 * }</pre>
 *
 * Views are rendered as {@code text/html;charset=UTF-8} unless {@link #setSupportedMediaTypes(List)} says otherwise.
 */
public class HandlebarsViewResolver extends UrlBasedViewResolver {
    private static final String FRAGMENT_SEPARATOR = "::";

    private record SchedulerRule(String pattern, Scheduler scheduler) {}

    private final Handlebars handlebars;
    private final AntPathMatcher matcher = new AntPathMatcher();
    private final List<SchedulerRule> rules = new CopyOnWriteArrayList<>();
    private Scheduler scheduler = Schedulers.immediate();
    private boolean devMode;

    /**
     * Creates a view resolver backed by the given Handlebars engine.
     *
     * @param handlebars Handlebars engine used to load and render views
     */
    public HandlebarsViewResolver(Handlebars handlebars) {
        this.handlebars = requireNonNull(handlebars, "The Handlebars engine is required.");
        setViewClass(requiredViewClass());
    }

    /**
     * Picks up template edits and new templates without a restart: for a {@link
     * dev.handlebarsjava.runtime.RuntimeHandlebars} engine whose cache is {@link
     * dev.handlebarsjava.runtime.TemplateCache.Evictable}, clears it before every lookup. Not for production.
     *
     * @param devMode {@code true} to enable development mode
     */
    public void setDevMode(boolean devMode) {
        this.devMode = devMode;
    }

    /**
     * Sets the scheduler rendering runs on for views no {@link #addSchedulerRule rule} matches. Defaults to {@link
     * Schedulers#immediate()}, which renders on the subscribing thread.
     *
     * @param scheduler default render scheduler
     */
    public void setScheduler(Scheduler scheduler) {
        this.scheduler = requireNonNull(scheduler, "The scheduler is required.");
    }

    /**
     * Renders views whose template name matches the Ant-style pattern on the given scheduler. The first matching
     * rule wins, in the order rules were added.
     *
     * @param pattern Ant-style pattern matched against the template name, for example {@code reports/**}
     * @param scheduler scheduler matching views render on
     */
    public void addSchedulerRule(String pattern, Scheduler scheduler) {
        rules.add(new SchedulerRule(
                requireNonNull(pattern, "The pattern is required."),
                requireNonNull(scheduler, "The scheduler is required.")));
    }

    /**
     * Replaces the scheduler rules. Iteration order of the map decides which rule wins.
     *
     * @param rules patterns mapped to the scheduler matching views render on
     */
    public void setSchedulerRules(Map<String, Scheduler> rules) {
        this.rules.clear();
        rules.forEach(this::addSchedulerRule);
    }

    @Override
    protected Class<?> requiredViewClass() {
        return HandlebarsView.class;
    }

    @Override
    protected AbstractUrlBasedView createView(String viewName) {
        var separator = viewName.indexOf(FRAGMENT_SEPARATOR);
        var name = separator < 0 ? viewName : viewName.substring(0, separator).trim();
        var view = (HandlebarsView) super.createView(name);
        view.setHandlebars(handlebars);
        view.setDevMode(devMode);
        view.setScheduler(schedulerFor(name));
        if (separator >= 0) {
            view.setFragment(
                    viewName.substring(separator + FRAGMENT_SEPARATOR.length()).trim());
        }
        return view;
    }

    private Scheduler schedulerFor(String name) {
        for (var rule : rules) {
            if (matcher.match(rule.pattern(), name)) {
                return rule.scheduler();
            }
        }
        return scheduler;
    }
}
