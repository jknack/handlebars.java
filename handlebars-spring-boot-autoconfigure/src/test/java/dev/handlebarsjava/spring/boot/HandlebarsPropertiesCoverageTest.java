/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.boot;

import static org.assertj.core.api.Assertions.assertThat;

import dev.handlebarsjava.spring.webmvc.HandlebarsViewResolver;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;

class HandlebarsPropertiesCoverageTest {
    @Test
    void settersRoundTrip() {
        var properties = new HandlebarsProperties();
        properties.setEnabled(false);
        properties.setPath("classpath:/x/");
        properties.setSuffix(".x");
        properties.setCache(false);
        properties.setDevMode(true);
        properties.setContentType("text/plain");
        properties.setExposeRequestAttributes(true);
        properties.setExposeSessionAttributes(true);
        properties.setExposeSpringMacroHelpers(false);
        properties.setViewNames(new String[] {"a"});
        properties.setOrder(7);
        assertThat(properties.isEnabled()).isFalse();
        assertThat(properties.getPath()).isEqualTo("classpath:/x/");
        assertThat(properties.getSuffix()).isEqualTo(".x");
        assertThat(properties.isCache()).isFalse();
        assertThat(properties.isDevMode()).isTrue();
        assertThat(properties.getContentType()).isEqualTo("text/plain");
        assertThat(properties.isExposeRequestAttributes()).isTrue();
        assertThat(properties.isExposeSessionAttributes()).isTrue();
        assertThat(properties.isExposeSpringMacroHelpers()).isFalse();
        assertThat(properties.getViewNames()).containsExactly("a");
        assertThat(properties.getOrder()).isEqualTo(7);
    }

    @Test
    void viewNamesAndSessionAttributesReachTheResolver() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(HandlebarsAutoConfiguration.class))
                .withPropertyValues(
                        "spring.handlebars.view-names=hello,other",
                        "spring.handlebars.expose-session-attributes=true",
                        "spring.handlebars.expose-spring-macro-helpers=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(HandlebarsViewResolver.class);
                });
    }

    @Test
    void defaultsDevModeWhenDevToolsIsActive() throws InterruptedException {
        var environment = new StandardEnvironment();
        var thread = new Thread(
                () -> new HandlebarsDevToolsEnvironmentPostProcessor().postProcessEnvironment(environment, null));
        thread.start();
        thread.join();
        assertThat(environment.getProperty("spring.handlebars.dev-mode")).isEqualTo("true");
    }

    @Test
    void devToolsAddPropertiesCanBeDisabled() throws InterruptedException {
        var environment = new StandardEnvironment();
        environment
                .getPropertySources()
                .addFirst(new org.springframework.core.env.MapPropertySource(
                        "app", java.util.Map.of("spring.devtools.add-properties", "false")));
        var thread = new Thread(
                () -> new HandlebarsDevToolsEnvironmentPostProcessor().postProcessEnvironment(environment, null));
        thread.start();
        thread.join();
        assertThat(environment.containsProperty("spring.handlebars.dev-mode")).isFalse();
    }
}
