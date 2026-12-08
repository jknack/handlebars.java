/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.boot;

import static org.assertj.core.api.Assertions.assertThat;

import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.spring.webflux.HandlebarsView;
import dev.handlebarsjava.spring.webflux.HandlebarsViewResolver;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ReactiveWebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

class HandlebarsReactiveAutoConfigurationTest {
    private final ReactiveWebApplicationContextRunner runner = new ReactiveWebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(HandlebarsAutoConfiguration.class));

    @Test
    void definesEngineAndReactiveResolver() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(Handlebars.class).hasSingleBean(HandlebarsViewResolver.class);
            assertThat(context.getBean(HandlebarsViewResolver.class).getOrder())
                    .isEqualTo(org.springframework.core.Ordered.LOWEST_PRECEDENCE - 5);
        });
    }

    @Test
    void rendersFromDefaultLocation() {
        runner.run(context -> {
            var view = context.getBean(HandlebarsViewResolver.class)
                    .resolveViewName("hello", Locale.ROOT)
                    .block();
            assertThat(view).isInstanceOf(HandlebarsView.class);
            var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/"));
            view.render(Map.of("name", "Boot"), MediaType.TEXT_HTML, exchange).block();
            assertThat(exchange.getResponse().getBodyAsString().block()).isEqualTo("Hello Boot!\n");
        });
    }

    @Test
    void schedulerPropertiesReachTheViews() {
        runner.withPropertyValues(
                        "spring.handlebars.webflux.scheduler=parallel",
                        "spring.handlebars.webflux.scheduler-rules[reports/**]=bounded-elastic",
                        "spring.handlebars.webflux.scheduler-rules[hel*]=custom")
                .withUserConfiguration(SchedulerBeans.class)
                .run(context -> {
                    var resolver = context.getBean(HandlebarsViewResolver.class);
                    assertThat(scheduler(resolver, "hello")).isSameAs(SchedulerBeans.CUSTOM);
                });
    }

    @Test
    void usesTheHandlebarsSchedulerBeanByDefault() {
        runner.withUserConfiguration(DefaultSchedulerBean.class).run(context -> {
            var resolver = context.getBean(HandlebarsViewResolver.class);
            assertThat(scheduler(resolver, "hello")).isSameAs(DefaultSchedulerBean.DEFAULT);
        });
    }

    @Test
    void rendersOnTheSubscribingThreadByDefault() {
        runner.run(context -> {
            var resolver = context.getBean(HandlebarsViewResolver.class);
            assertThat(scheduler(resolver, "hello").getClass())
                    .isEqualTo(Schedulers.immediate().getClass());
        });
    }

    @Test
    void doesNotCreateTheServletResolver() {
        runner.run(context ->
                assertThat(context).doesNotHaveBean(dev.handlebarsjava.spring.webmvc.HandlebarsViewResolver.class));
    }

    private static Scheduler scheduler(HandlebarsViewResolver resolver, String name) {
        var view = (HandlebarsView) resolver.resolveViewName(name, Locale.ROOT).block();
        return view.getScheduler();
    }

    @Configuration(proxyBeanMethods = false)
    static class SchedulerBeans {
        static final Scheduler CUSTOM = Schedulers.newSingle("custom");

        @Bean
        Scheduler custom() {
            return CUSTOM;
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class DefaultSchedulerBean {
        static final Scheduler DEFAULT = Schedulers.newSingle("default");

        @Bean
        Scheduler handlebarsScheduler() {
            return DEFAULT;
        }
    }
}
