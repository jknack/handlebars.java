/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * Built-in Handlebars helpers and shared block execution entry points used by generated and
 * runtime-interpreted templates.
 */
public enum BuiltinHelper implements Helper {
    /** Conditional block helper ({@code {{#if condition}}}). */
    IF {
        @Override
        public Object apply(Options options) {
            return conditional(
                    options.arguments[0], options.context, includeZero(options), options.fn, options.inverse);
        }
    },
    /** Negated conditional block helper ({@code {{#unless condition}}}). */
    UNLESS {
        @Override
        public Object apply(Options options) {
            return conditional(
                    options.arguments[0], options.context, includeZero(options), options.inverse, options.fn);
        }
    },
    /** Context-switching block helper ({@code {{#with value}}}). */
    WITH {
        @Override
        public Object apply(Options options) {
            with(options.renderContext, options.arguments[0], options.context, options.fn, options.inverse);
            return null;
        }
    },
    /** Iteration block helper ({@code {{#each items}}}). */
    EACH {
        @Override
        public Object apply(Options options) {
            each(options.arguments[0], options.context, options.fn, options.inverse);
            return null;
        }
    },
    /** Dynamic property lookup helper ({@code {{lookup obj key}}}). */
    LOOKUP {
        @Override
        public Object apply(Options options) throws Exception {
            var obj = options.arguments[0];
            if (obj == null) {
                return null;
            }
            var field = options.arguments[1];
            return options.lookupProperty(obj, field == null ? null : field.toString());
        }
    },
    /** Default fallback helper invoked for block expressions without a registered helper. */
    BLOCK_HELPER_MISSING {
        @Override
        public Object apply(Options options) {
            var value = options.arguments.length == 1 ? options.arguments[0] : options.context;
            return BuiltinHelper.blockHelperMissing(value, options.context, options.fn, options.inverse);
        }

        @Override
        protected String helperName() {
            return "blockHelperMissing";
        }
    },
    /* Logical */
    /** Equality comparison helper ({@code eq}). */
    EQ {
        @Override
        public Object apply(Options options) throws Exception {
            var eq = Handlebars.Utils.compare(options.arguments[0], options.arguments[1]) == 0;
            if (options.isBlockHelper) {
                if (eq) {
                    options.fn.accept(options.context);
                } else {
                    options.inverse.accept(options.context);
                }
                return null;
            } else {
                return eq;
            }
        }
    },
    /** Inequality comparison helper ({@code neq}). */
    NEQ {
        @Override
        public Object apply(Options options) throws Exception {
            var neq = Handlebars.Utils.compare(options.arguments[0], options.arguments[1]) != 0;
            if (options.isBlockHelper) {
                if (neq) {
                    options.fn.accept(options.context);
                } else {
                    options.inverse.accept(options.context);
                }
                return null;
            } else {
                return neq;
            }
        }
    },
    /** Less-than comparison helper ({@code lt}). */
    LT {
        @Override
        public Object apply(Options options) throws Exception {
            var lt = Handlebars.Utils.compare(options.arguments[0], options.arguments[1]) < 0;
            if (options.isBlockHelper) {
                if (lt) {
                    options.fn.accept(options.context);
                } else {
                    options.inverse.accept(options.context);
                }
                return null;
            } else {
                return lt;
            }
        }
    },
    /** Less-than-or-equal comparison helper ({@code lte}). */
    LTE {
        @Override
        public Object apply(Options options) throws Exception {
            var lt = Handlebars.Utils.compare(options.arguments[0], options.arguments[1]) <= 0;
            if (options.isBlockHelper) {
                if (lt) {
                    options.fn.accept(options.context);
                } else {
                    options.inverse.accept(options.context);
                }
                return null;
            } else {
                return lt;
            }
        }
    },
    /** Greater-than comparison helper ({@code gt}). */
    GT {
        @Override
        public Object apply(Options options) throws Exception {
            var gt = Handlebars.Utils.compare(options.arguments[0], options.arguments[1]) > 0;
            if (options.isBlockHelper) {
                if (gt) {
                    options.fn.accept(options.context);
                } else {
                    options.inverse.accept(options.context);
                }
                return null;
            } else {
                return gt;
            }
        }
    },
    /** Greater-than-or-equal comparison helper ({@code gte}). */
    GTE {
        @Override
        public Object apply(Options options) throws Exception {
            var gt = Handlebars.Utils.compare(options.arguments[0], options.arguments[1]) >= 0;
            if (options.isBlockHelper) {
                if (gt) {
                    options.fn.accept(options.context);
                } else {
                    options.inverse.accept(options.context);
                }
                return null;
            } else {
                return gt;
            }
        }
    },
    /** Logical conjunction helper ({@code and}). */
    AND {
        @Override
        public Object apply(Options options) throws Exception {
            boolean and = true;
            for (var arg : options.arguments) {
                if (!Handlebars.Utils.isTruthy(arg)) {
                    and = false;
                    break;
                }
            }
            if (options.isBlockHelper) {
                if (and) {
                    options.fn.accept(options.context);
                } else {
                    options.inverse.accept(options.context);
                }
                return null;
            } else {
                return and;
            }
        }
    },
    /** Logical disjunction helper ({@code or}). */
    OR {
        @Override
        public Object apply(Options options) throws Exception {
            boolean or = false;
            for (var arg : options.arguments) {
                if (Handlebars.Utils.isTruthy(arg)) {
                    or = true;
                    break;
                }
            }
            if (options.isBlockHelper) {
                if (or) {
                    options.fn.accept(options.context);
                } else {
                    options.inverse.accept(options.context);
                }
                return null;
            } else {
                return or;
            }
        }
    },
    /** Logical negation helper ({@code not}). */
    NOT {
        @Override
        public Object apply(Options options) throws Exception {
            var not = !Handlebars.Utils.isTruthy(options.arguments[0]);
            if (options.isBlockHelper) {
                if (not) {
                    options.fn.accept(options.context);
                } else {
                    options.inverse.accept(options.context);
                }
                return null;
            } else {
                return not;
            }
        }
    };

    /**
     * Returns the template helper name under which this constant is registered.
     *
     * @return the registered helper name
     */
    protected String helperName() {
        return name().toLowerCase(Locale.ROOT);
    }

    static void forEach(BiConsumer<String, Helper> consumer) {
        for (var h : values()) {
            consumer.accept(h.helperName(), h);
        }
    }

    /**
     * Shared entry point for generated {@code each} blocks that do not need an {@link Options} object.
     *
     * @param iterable the collection, map, array, iterator, or bean to iterate over, or {@code null}
     * @param context the enclosing context passed to {@code inverse} when empty
     * @param fn the loop body block
     * @param inverse the fallback block rendered when {@code iterable} has no elements
     */
    public static void each(
            @Nullable Object iterable, @Nullable Object context, TemplateBlock fn, TemplateBlock inverse) {
        int i = 0;
        var iterator = Handlebars.Utils.asIterator(iterable);
        while (iterator.hasNext()) {
            var value = iterator.next();
            Object field;
            if (value instanceof Map.Entry<?, ?> entry) {
                value = entry.getValue();
                field = entry.getKey();
            } else {
                field = i;
            }
            fn.acceptEach(value, i, field, i == 0, !iterator.hasNext());
            i += 1;
        }
        if (i == 0) {
            inverse.accept(context);
        }
    }

    /**
     * Default {@code blockHelperMissing} behavior, shared by generated code and the registered helper.
     *
     * @param value the resolved expression value for the block invocation
     * @param context the enclosing template context
     * @param fn the main block
     * @param inverse the inverse ({@code {{else}}}) block
     * @return always {@code null}
     */
    public static @Nullable Object blockHelperMissing(
            @Nullable Object value, @Nullable Object context, TemplateBlock fn, TemplateBlock inverse) {
        if (Boolean.TRUE.equals(value)) {
            fn.accept(context);
        } else if (Boolean.FALSE.equals(value) || value == null) {
            inverse.accept(context);
        } else if (value instanceof Collection<?> || value.getClass().isArray()) {
            each(value, context, fn, inverse);
        } else {
            fn.accept(value);
        }
        return null;
    }

    /**
     * Shared entry point for generated {@code if} blocks that do not need an {@link Options} object.
     *
     * @param conditional the condition value or {@link Predicate}
     * @param context the current template context
     * @param fn the truthy block
     * @param inverse the falsy ({@code {{else}}}) block
     */
    public static void ifBlock(
            @Nullable Object conditional, @Nullable Object context, TemplateBlock fn, TemplateBlock inverse) {
        conditional(conditional, context, false, fn, inverse);
    }

    /**
     * Shared entry point for generated {@code unless} blocks that do not need an {@link Options} object.
     *
     * @param conditional the condition value or {@link Predicate}
     * @param context the current template context
     * @param fn the falsy block
     * @param inverse the truthy ({@code {{else}}}) block
     */
    public static void unless(
            @Nullable Object conditional, @Nullable Object context, TemplateBlock fn, TemplateBlock inverse) {
        conditional(conditional, context, false, inverse, fn);
    }

    /**
     * Shared entry point for generated {@code with} blocks that do not need an {@link Options} object.
     *
     * @param session the active render session
     * @param value the scoped context value
     * @param context the enclosing context passed to {@code inverse} when {@code value} is falsy
     * @param fn the main block executed with {@code value} as its context
     * @param inverse the fallback block executed with {@code context} when {@code value} is falsy
     */
    public static void with(
            RenderSession session,
            @Nullable Object value,
            @Nullable Object context,
            TemplateBlock fn,
            TemplateBlock inverse) {
        if (Handlebars.Utils.isTruthy(value)) {
            if (fn.blockParams.length == 0) {
                fn.accept(value);
            } else {
                fn.accept(value, new BlockScope(((RenderContext) session).data(), value));
            }
        } else {
            inverse.accept(context);
        }
    }

    private static boolean includeZero(Options options) {
        return Boolean.TRUE == options.hash("includeZero");
    }

    /**
     * Evaluates an {@code if}/{@code unless} condition; predicates are tested against the current context.
     *
     * @param value the condition value or {@link Predicate}
     * @param context the current template context passed to a {@link Predicate}
     * @return {@code true} if the condition is satisfied
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static boolean condition(@Nullable Object value, @Nullable Object context) {
        if (value instanceof Predicate predicate) {
            return predicate.test(context);
        }
        return Handlebars.Utils.isTruthy(value);
    }

    private static @Nullable Object conditional(
            @Nullable Object value,
            @Nullable Object context,
            boolean includeZero,
            TemplateBlock fn,
            TemplateBlock inverse) {
        boolean truthy = condition(value, context);
        if (!truthy && includeZero && value instanceof Number num && num.doubleValue() == 0) {
            truthy = true;
        }
        if (truthy) {
            fn.accept(context);
        } else {
            inverse.accept(context);
        }
        return null;
    }

    @Override
    public abstract @Nullable Object apply(Options options) throws Exception;
}
