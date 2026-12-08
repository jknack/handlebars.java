/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.TestTemplate;
import org.junit.jupiter.api.extension.ExtendWith;

/** Runs a specification against explicitly configured engines or engines available on the classpath. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@TestTemplate
@ExtendWith(HandlebarsTestExtension.class)
public @interface HandlebarsTest {
    /** JUnit configuration parameter for the default engine selection. */
    String ENGINE_CONFIGURATION_PARAMETER = "dev.handlebarsjava.test.engines";

    /**
     * Engines to execute the test against. When empty, uses {@link #ENGINE_CONFIGURATION_PARAMETER} or all engines
     * available on the classpath.
     *
     * @return selected execution engines
     */
    Engine[] value() default {};

    /** Execution engines supported by Handlebars template tests. */
    enum Engine {
        /** Compiles templates with the annotation processor and runs the generated Java code. */
        BUILD_TIME,
        /** Compiles and evaluates templates dynamically using the runtime engine. */
        RUNTIME
    }
}
