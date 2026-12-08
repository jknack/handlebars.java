/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.boot;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

class HandlebarsDevToolsEnvironmentPostProcessorTest {
    @Test
    void defaultsDevModeOn() {
        var environment = new StandardEnvironment();
        HandlebarsDevToolsEnvironmentPostProcessor.addDefaults(environment);
        assertThat(environment.getProperty("spring.handlebars.dev-mode")).isEqualTo("true");
    }

    @Test
    void explicitValueWins() {
        var environment = new StandardEnvironment();
        environment
                .getPropertySources()
                .addFirst(new MapPropertySource("app", java.util.Map.of("spring.handlebars.dev-mode", "false")));
        HandlebarsDevToolsEnvironmentPostProcessor.addDefaults(environment);
        assertThat(environment.getProperty("spring.handlebars.dev-mode")).isEqualTo("false");
    }

    @Test
    void leavesDevModeOffWhenDevToolsIsNotActive() {
        var environment = new StandardEnvironment();
        new HandlebarsDevToolsEnvironmentPostProcessor().postProcessEnvironment(environment, null);
        assertThat(environment.containsProperty("spring.handlebars.dev-mode")).isFalse();
    }
}
