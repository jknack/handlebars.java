/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.helper;

import dev.handlebarsjava.Helper;
import dev.handlebarsjava.Options;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The {@code log} helper, like handlebarsjs: {@code {{log "this is" variable "a log output"}}} or
 * {@code {{log "message" level="warn"}}}. Levels are {@code trace}, {@code debug}, {@code info} (default),
 * {@code warn} and {@code error}; {@code logger="name"} sets the logger name (default {@code handlebars}).
 *
 * <p>When SLF4J is on the class path, messages go to it (found by reflection, there is no dependency on it). Otherwise
 * they are printed to {@code System.out} as {@code [LEVEL] message}. The helper renders nothing.
 */
@Helper.Provider
public final class LogHelpers {
    private static final String DEFAULT_LOGGER = "handlebars";
    private static final Sink SINK = resolve(LogHelpers.class.getClassLoader());

    private LogHelpers() {}

    /** Destination of log messages. */
    @FunctionalInterface
    public interface Sink {
        /**
         * Emits a log message at the given level.
         *
         * @param level the log level ({@code trace}, {@code debug}, {@code info}, {@code warn}, or {@code error})
         * @param logger the logger name
         * @param message the formatted message text
         */
        void log(String level, String logger, String message);
    }

    /**
     * {@code {{log "a" value level="info"}}}: logs its arguments, separated by a space.
     *
     * @param options the helper invocation options carrying positional arguments and optional
     *     {@code level} and {@code logger} hash parameters
     * @throws IllegalArgumentException if {@code level} is not one of {@code trace}, {@code debug},
     *     {@code info}, {@code warn}, or {@code error}
     */
    @Helper.Method("log")
    public static void log(Options options) {
        var level = options.<String>hash("level", "info").toLowerCase(Locale.ROOT);
        switch (level) {
            case "trace", "debug", "info", "warn", "error" -> {}
            default ->
                throw new IllegalArgumentException(
                        "found '" + level + "', expected 'level' to be one of trace, debug, info, warn or error");
        }
        var message = Stream.of(options.arguments).map(String::valueOf).collect(Collectors.joining(" "));
        SINK.log(level, options.<String>hash("logger", DEFAULT_LOGGER), message);
    }

    /**
     * SLF4J when available through the given class loader, {@code System.out} otherwise.
     *
     * @param loader the class loader to probe for SLF4J, or {@code null} for the bootstrap loader
     * @return a log {@link Sink} backed by SLF4J or standard output
     */
    public static Sink resolve(@Nullable ClassLoader loader) {
        try {
            var factory = Class.forName("org.slf4j.LoggerFactory", true, loader);
            var logger = Class.forName("org.slf4j.Logger", true, loader);
            var getLogger = factory.getMethod("getLogger", String.class);
            var methods = new ConcurrentHashMap<String, Method>();
            for (var level : new String[] {"trace", "debug", "info", "warn", "error"}) {
                methods.put(level, logger.getMethod(level, String.class));
            }
            return (level, name, message) -> {
                try {
                    methods.get(level).invoke(getLogger.invoke(null, name), message);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("unable to log with SLF4J", e);
                }
            };
        } catch (ReflectiveOperationException | LinkageError e) {
            return (level, name, message) -> System.out.println("[" + level.toUpperCase(Locale.ROOT) + "] " + message);
        }
    }
}
