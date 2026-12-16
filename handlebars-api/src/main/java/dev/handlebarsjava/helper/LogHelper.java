/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.helper;

import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.Helper;
import dev.handlebarsjava.Options;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The {@code log} helper, like handlebarsjs: {@code {{log "this is" variable "a log output"}}} or
 * {@code {{log "message" level="warn"}}}. Levels are {@code trace}, {@code debug}, {@code info} (default),
 * {@code warn} and {@code error}; {@code logger="name"} sets the logger name (default {@code handlebars}).
 *
 * <p>When SLF4J is on the class path, messages go to it (found by reflection, there is no dependency on it). Otherwise
 * they are printed to {@code System.out} as {@code [LEVEL] message}. Use {@link #LogHelper(Sink)}} to supply a custom
 * destination without SLF4J detection or reflective dispatch. The helper renders nothing.
 */
@Helper.Provider
public final class LogHelper implements Helper {
    private static final String DEFAULT_LOGGER = "handlebars";

    /** Destination of log messages. */
    @FunctionalInterface
    public interface Sink {
        /**
         * Emits a log message at the given level.
         *
         * @param logger the logger name
         * @param level the log level ({@code trace}, {@code debug}, {@code info}, {@code warn}, or {@code error})
         * @param message the formatted message text
         */
        void log(String logger, String level, String message);
    }

    private final Sink sink;

    /**
     * Creates a log helper using the supplied sink, without resolving or invoking SLF4J reflectively.
     *
     * <pre>{@code
     * Handlebars.builder().withHelpers(LogHelper.create((logger, level, message) -> {
     *     // Bridge directly to your logging framework.
     * }));
     * }</pre>
     *
     * @param sink destination for log messages
     */
    public LogHelper(Sink sink) {
        this.sink = sink;
    }

    /**
     * Creates a log helper using SLF4J if available, {@code System.out} otherwise. It uses reflection to avoid a
     * compile-time dependency on SLF4J.
     */
    public LogHelper() {
        this(resolve(LogHelper.class.getClassLoader()));
    }

    /**
     * Creates a log helper using the supplied sink, without resolving or invoking SLF4J reflectively.
     *
     * <pre>{@code
     * Handlebars.builder().withHelpers(LogHelper.create((level, message) -> {
     *     // Bridge directly to your logging framework.
     * }));
     * }</pre>
     *
     * @param sink destination for log messages
     */
    public LogHelper(BiConsumer<String, String> sink) {
        this((logger, level, message) -> sink.accept(level, message));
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
    public @Nullable Object apply(Options options) {
        var level = options.<String>hash("level", "info").toLowerCase(Locale.ROOT);
        switch (level) {
            case "trace", "debug", "info", "warn", "error" -> {}
            default ->
                throw new IllegalArgumentException(
                        "found '" + level + "', expected 'level' to be one of trace, debug, info, warn or error");
        }
        var message = Stream.of(options.arguments).map(String::valueOf).collect(Collectors.joining(" "));
        sink.log(options.<String>hash("logger", DEFAULT_LOGGER), level, message);
        return null;
    }

    /**
     * SLF4J when available through the given class loader, {@code System.out} otherwise.
     *
     * @param loader the class loader to probe for SLF4J, or {@code null} for the bootstrap loader
     * @return a log {@link Sink} backed by SLF4J or standard output
     */
    /*package*/ static Sink resolve(@Nullable ClassLoader loader) {
        try {
            var factory = Class.forName("org.slf4j.LoggerFactory", true, loader);
            var logger = Class.forName("org.slf4j.Logger", true, loader);
            var getLogger = factory.getMethod("getLogger", String.class);
            var methods = new ConcurrentHashMap<String, java.lang.reflect.Method>();
            for (var level : new String[] {"trace", "debug", "info", "warn", "error"}) {
                methods.put(level, logger.getMethod(level, String.class));
            }
            return (name, level, message) -> {
                if (!methods.containsKey(level)) {
                    throw new IllegalArgumentException(
                            "found '" + level + "', expected 'level' to be one of trace, debug, info, warn or error");
                }
                try {
                    methods.get(level).invoke(getLogger.invoke(null, name), message);
                } catch (ReflectiveOperationException e) {
                    throw Handlebars.Utils.sneakyThrow(e);
                }
            };
        } catch (ReflectiveOperationException | LinkageError e) {
            return (name, level, message) -> System.out.println("[" + level.toUpperCase(Locale.ROOT) + "] " + message);
        }
    }
}
