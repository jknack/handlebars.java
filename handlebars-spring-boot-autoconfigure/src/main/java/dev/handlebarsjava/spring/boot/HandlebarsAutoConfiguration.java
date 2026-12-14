/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.boot;

import dev.handlebarsjava.Decorator;
import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.Helper;
import dev.handlebarsjava.HelperFactory;
import dev.handlebarsjava.MessageSource;
import dev.handlebarsjava.TemplateLoader;
import dev.handlebarsjava.TemplateRegistry;
import dev.handlebarsjava.jackson.JsonHelpers;
import dev.handlebarsjava.parser.TemplatePolicy;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateCache;
import dev.handlebarsjava.spring.webmvc.HandlebarsViewResolver;
import dev.handlebarsjava.spring.webmvc.SpringHelperFactory;
import dev.handlebarsjava.spring.webmvc.SpringMessages;
import java.util.List;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.result.view.UrlBasedViewResolver;
import org.springframework.web.servlet.view.AbstractTemplateViewResolver;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.ObjectMapper;

/**
 * Autoconfigures a {@link Handlebars} engine and a view resolver for Spring WebMVC or Spring WebFlux.
 *
 * <p>The engine loads {@code *.hbs} templates from {@code classpath:/templates}, resolves {@code {{i18n}}} keys
 * through a {@link MessageSource} bean, or else the application's Spring message source and registers every {@link Helper} and {@link Decorator} bean under its
 * bean name. Helper provider classes are created through Spring ({@link SpringHelperFactory}) unless the
 * application defines its own {@link HelperFactory}. Every property lives under {@code spring.handlebars}.
 */
@AutoConfiguration(
        afterName = {
            "org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration",
            "org.springframework.boot.webflux.autoconfigure.WebFluxAutoConfiguration",
            "org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration"
        })
@ConditionalOnClass(Handlebars.class)
@ConditionalOnWebApplication
@ConditionalOnProperty(prefix = "spring.handlebars", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(HandlebarsProperties.class)
public class HandlebarsAutoConfiguration {

    /** Creates the Handlebars autoconfiguration. */
    public HandlebarsAutoConfiguration() {}

    @Bean
    @ConditionalOnMissingBean(HelperFactory.class)
    HelperFactory springHelperFactory(ApplicationContext context) {
        return new SpringHelperFactory(context.getAutowireCapableBeanFactory());
    }

    /** Runtime engine: loads templates from the classpath and also honors any {@link TemplateRegistry} bean. */
    @Configuration(proxyBeanMethods = false)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    @ConditionalOnClass(RuntimeHandlebars.class)
    static class RuntimeEngineConfiguration {

        @Bean
        @ConditionalOnMissingBean(Handlebars.class)
        RuntimeHandlebars handlebars(
                HandlebarsProperties properties,
                ApplicationContext context,
                ListableBeanFactory beanFactory,
                HelperFactory helperFactory,
                ObjectProvider<MessageSource> messages,
                ObjectProvider<TemplateRegistry> registries,
                ObjectProvider<TemplateCache> cache,
                ObjectProvider<TemplatePolicy> policy,
                ObjectProvider<HandlebarsBuilderCustomizer> customizers,
                ObjectProvider<HandlebarsEngineCustomizer> engineCustomizers) {
            var builder = RuntimeHandlebars.builder()
                    .withLoader(TemplateLoader.classpath(properties.getPath(), properties.getSuffix()));
            registries.orderedStream().forEach(builder::withRegistry);
            configure(builder, context, beanFactory, helperFactory, messages);
            if (properties.isCache()) {
                cache.ifUnique(builder::withCache);
            } else {
                builder.withCache(TemplateCache.NOOP);
            }
            policy.ifUnique(builder::withPolicy);
            customizers.orderedStream().forEach(customizer -> customizer.customize(builder));
            engineCustomizers.orderedStream().forEach(customizer -> customizer.customize(builder));
            return builder.build();
        }
    }

    /**
     * Build-time engine, used when the runtime engine is not on the classpath: templates come from the {@link
     * TemplateRegistry} beans, in order.
     */
    @Configuration(proxyBeanMethods = false)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    @ConditionalOnMissingClass("dev.handlebarsjava.runtime.RuntimeHandlebars")
    static class CompiledEngineConfiguration {

        @Bean
        @ConditionalOnMissingBean(Handlebars.class)
        @ConditionalOnBean(TemplateRegistry.class)
        Handlebars handlebars(
                ApplicationContext context,
                ListableBeanFactory beanFactory,
                HelperFactory helperFactory,
                ObjectProvider<MessageSource> messages,
                ObjectProvider<TemplateRegistry> registries,
                ObjectProvider<HandlebarsEngineCustomizer> customizers) {
            var builder = Handlebars.builder();
            registries.orderedStream().forEach(builder::withRegistry);
            configure(builder, context, beanFactory, helperFactory, messages);
            customizers.orderedStream().forEach(customizer -> customizer.customize(builder));
            return builder.build();
        }
    }

    private static void configure(
            Handlebars.Builder builder,
            ApplicationContext context,
            ListableBeanFactory beanFactory,
            HelperFactory helperFactory,
            ObjectProvider<MessageSource> messages) {
        builder.withMessages(messages.getIfAvailable(() -> SpringMessages.of(context)));
        builder.withHelperFactory(helperFactory);
        beanFactory.getBeansOfType(Helper.class).forEach(builder::withHelper);
        beanFactory.getBeansOfType(Decorator.class).forEach(builder::withDecorator);
    }

    // The engine configurations above are ordered first so the view resolvers can condition on the engine bean.

    /** View resolver for Spring WebMVC. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass({HandlebarsViewResolver.class, AbstractTemplateViewResolver.class})
    static class ServletViewConfiguration {

        @Bean
        @ConditionalOnBean(Handlebars.class)
        @ConditionalOnMissingBean(name = "handlebarsViewResolver")
        HandlebarsViewResolver handlebarsViewResolver(Handlebars handlebars, HandlebarsProperties properties) {
            var resolver = new HandlebarsViewResolver(handlebars);
            resolver.setContentType(properties.getContentType());
            resolver.setDevMode(properties.isDevMode());
            resolver.setExposeRequestAttributes(properties.isExposeRequestAttributes());
            resolver.setExposeSessionAttributes(properties.isExposeSessionAttributes());
            resolver.setExposeSpringMacroHelpers(properties.isExposeSpringMacroHelpers());
            if (properties.getViewNames() != null) {
                resolver.setViewNames(properties.getViewNames());
            }
            resolver.setOrder(properties.getOrder());
            return resolver;
        }
    }

    /**
     * View resolver for Spring WebFlux. Rendering runs on the subscribing thread unless a scheduler is configured:
     * {@code spring.handlebars.webflux.scheduler} (or a {@code Scheduler} bean named {@code handlebarsScheduler})
     * for every view, and {@code spring.handlebars.webflux.scheduler-rules} for views matching a pattern.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.REACTIVE)
    @ConditionalOnClass({dev.handlebarsjava.spring.webflux.HandlebarsViewResolver.class, UrlBasedViewResolver.class})
    static class ReactiveViewConfiguration {
        private static final String DEFAULT_SCHEDULER_BEAN = "handlebarsScheduler";

        @Bean
        @ConditionalOnBean(Handlebars.class)
        @ConditionalOnMissingBean(name = "handlebarsViewResolver")
        dev.handlebarsjava.spring.webflux.HandlebarsViewResolver handlebarsViewResolver(
                Handlebars handlebars, HandlebarsProperties properties, ApplicationContext context) {
            var resolver = new dev.handlebarsjava.spring.webflux.HandlebarsViewResolver(handlebars);
            resolver.setSupportedMediaTypes(List.of(MediaType.parseMediaType(properties.getContentType())));
            resolver.setDevMode(properties.isDevMode());
            if (properties.getViewNames() != null) {
                resolver.setViewNames(properties.getViewNames());
            }
            resolver.setOrder(properties.getOrder());
            var webflux = properties.getWebflux();
            if (webflux.getScheduler() != null) {
                resolver.setScheduler(scheduler(webflux.getScheduler(), context));
            } else if (context.containsBean(DEFAULT_SCHEDULER_BEAN)) {
                resolver.setScheduler(context.getBean(DEFAULT_SCHEDULER_BEAN, Scheduler.class));
            }
            webflux.getSchedulerRules()
                    .forEach((pattern, name) -> resolver.addSchedulerRule(pattern, scheduler(name, context)));
            return resolver;
        }

        private static Scheduler scheduler(String name, ApplicationContext context) {
            return switch (name) {
                case "none" -> Schedulers.immediate();
                case "bounded-elastic" -> Schedulers.boundedElastic();
                case "parallel" -> Schedulers.parallel();
                default -> context.getBean(name, Scheduler.class);
            };
        }
    }

    /** Registers the JSON helpers with the application's Jackson 3 mapper when {@code handlebars-jackson} is present. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({JsonHelpers.class, ObjectMapper.class})
    static class JsonHelpersConfiguration {

        @Bean
        @Order(0)
        @ConditionalOnBean(ObjectMapper.class)
        @ConditionalOnMissingBean(name = "jsonHelpersCustomizer")
        HandlebarsEngineCustomizer jsonHelpersCustomizer(ObjectMapper mapper) {
            return builder -> builder.withHelpers(new JsonHelpers(mapper));
        }
    }
}
