/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.boot;

import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.devtools.system.DevToolsEnablementDeducer;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.ClassUtils;

/**
 * Defaults {@code spring.handlebars.dev-mode} to {@code true} while Spring Boot DevTools is active, the way Boot
 * does for its own template engines. The default has the lowest precedence, so any explicit value wins, and
 * {@code spring.devtools.add-properties=false} turns it off.
 */
class HandlebarsDevToolsEnvironmentPostProcessor implements EnvironmentPostProcessor {
    static final String SOURCE_NAME = "handlebarsDevtools";
    static final String DEV_MODE = "spring.handlebars.dev-mode";
    private static final String DEDUCER = "org.springframework.boot.devtools.system.DevToolsEnablementDeducer";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (ClassUtils.isPresent(DEDUCER, getClass().getClassLoader()) && DevTools.active(environment)) {
            addDefaults(environment);
        }
    }

    static void addDefaults(ConfigurableEnvironment environment) {
        environment.getPropertySources().addLast(new MapPropertySource(SOURCE_NAME, Map.of(DEV_MODE, "true")));
    }

    /** Isolated so DevTools classes load only when DevTools is on the classpath. */
    private static final class DevTools {
        static boolean active(ConfigurableEnvironment environment) {
            return DevToolsEnablementDeducer.shouldEnable(Thread.currentThread())
                    && environment.getProperty("spring.devtools.add-properties", Boolean.class, true);
        }
    }
}
