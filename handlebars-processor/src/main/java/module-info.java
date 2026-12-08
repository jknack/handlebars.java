/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
/**
 * Compile-time Handlebars template code generator and {@code javac} annotation processor.
 */
module dev.handlebarsjava.processor {
    requires transitive dev.handlebarsjava.parser;
    requires transitive java.compiler;
    requires static jdk.compiler;
    requires transitive org.jspecify;
    requires com.palantir.javapoet;

    exports dev.handlebarsjava.compiler;
    exports dev.handlebarsjava.processor;

    provides javax.annotation.processing.Processor with
            dev.handlebarsjava.processor.HandlebarsProcessor;
}
