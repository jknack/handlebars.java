/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.test;

import dev.handlebarsjava.test.HandlebarsTest.Engine;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * {@link TestFactory} variant of {@link HandlebarsTest}: the dynamic nodes produced by the factory
 * are executed once per selected engine, each engine grouped under its own container.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@TestFactory
@ExtendWith(HandlebarsTestExtension.class)
public @interface HandlebarsTestFactory {
    /**
     * Engines to execute the dynamic factory nodes against. When empty, uses
     * {@link HandlebarsTest#ENGINE_CONFIGURATION_PARAMETER} or all engines available on the classpath.
     *
     * @return selected execution engines
     */
    Engine[] value() default {};
}
