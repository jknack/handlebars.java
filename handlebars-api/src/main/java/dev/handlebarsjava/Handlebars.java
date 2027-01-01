/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import dev.handlebarsjava.buffer.OutputBuffer;
import dev.handlebarsjava.buffer.OutputBufferFactory;
import dev.handlebarsjava.lookup.DefaultPropertyLookup;
import dev.handlebarsjava.lookup.PropertyLookup;
import dev.handlebarsjava.lookup.ReflectionCache;
import java.lang.reflect.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The main runtime environment and entry point for Handlebars. Resolves template registries,
 * helpers, decorators, formatters, and escaping strategies, and provides convenience render
 * methods.
 */
public class Handlebars {
    /** The configured template registry (or composite registry). */
    protected TemplateRegistry templates;

    /** The value formatter applied to expression results before escaping. */
    protected final ValueFormatter formatter;

    /** The escaping strategy applied to escaped template expressions. */
    protected final EscapingStrategy escaper;

    /** Registered helpers keyed by helper name. */
    protected final Map<String, Helper> helpers;

    final boolean defaultBlockHelperMissing;
    final HelperFactory helperFactory;

    /** Registered decorators keyed by decorator name. */
    protected final Map<String, Decorator> decorators;

    /** Global {@code @data} variables available to every render. */
    protected final Map<String, Object> data;

    /** Property lookup chain used to resolve template expressions against context objects. */
    protected final PropertyLookup propertyLookup;

    /** Factory used to acquire output buffers for byte-oriented rendering. */
    protected final OutputBufferFactory bufferFactory;

    final @Nullable Locale locale;
    final @Nullable ZoneId timeZone;
    final @Nullable Clock clock;
    final @Nullable MessageSource messages;

    private static final class CompositeRegistry implements TemplateRegistry {
        private final List<TemplateRegistry> registries;

        private CompositeRegistry(List<TemplateRegistry> registries) {
            this.registries = List.copyOf(registries);
        }

        @Override
        public ExecutableTemplate<?> getTemplate(String name) {
            for (var registry : registries) {
                var template = registry.getTemplate(name);
                if (template != null) return template;
            }
            return null;
        }

        @Override
        public Collection<Class<?>> helperProviders() {
            return registries.stream()
                    .flatMap(registry -> registry.helperProviders().stream())
                    .toList();
        }
    }

    /**
     * Creates a {@link Handlebars} instance from the supplied builder configuration.
     *
     * @param builder the configured builder
     */
    protected Handlebars(Builder builder) {
        this.templates = builder.templates;
        this.formatter = builder.formatter;
        this.escaper = builder.escaper;
        this.helpers = Map.copyOf(builder.helpers);
        this.helperFactory = builder.resolvedHelperFactory;
        this.defaultBlockHelperMissing = this.helpers.get("blockHelperMissing") == BuiltinHelper.BLOCK_HELPER_MISSING;
        this.decorators = Map.copyOf(builder.decorators);
        this.data = builder.data;
        this.propertyLookup = builder.propertyLookup;
        this.bufferFactory = builder.bufferFactory;
        this.locale = builder.locale;
        this.timeZone = builder.timeZone;
        this.clock = builder.clock;
        this.messages = builder.messages;
    }

    /**
     * Looks up a compiled template by logical name in the configured {@link TemplateRegistry}.
     *
     * @param <T> the expected root model type
     * @param name the logical template name
     * @return the executable template
     * @throws TemplateException.NotFound if no template with {@code name} is registered
     */
    @SuppressWarnings("unchecked")
    public <T> ExecutableTemplate<T> getTemplate(String name) {
        ExecutableTemplate<?> template = templates.getTemplate(name);
        if (template == null) {
            throw TemplateException.notFound(
                    name, "Ensure it was compiled and its registry was configured with Builder.withRegistry(...).");
        }
        return (ExecutableTemplate<T>) template;
    }

    /**
     * Opens a new {@link RenderSession} backed by a buffer acquired from the configured
     * {@link OutputBufferFactory}.
     *
     * @return a new render session; callers must close it when finished
     */
    public RenderSession newSession() {
        return newSession(bufferFactory.acquire());
    }

    /**
     * Opens a new {@link RenderSession} writing into the caller-supplied {@link OutputBuffer}.
     *
     * @param buffer the output buffer to write into
     * @return a new render session; callers must close it when finished
     */
    public RenderSession newSession(OutputBuffer buffer) {
        return new RenderContext(this, buffer);
    }

    /**
     * Renders the named template to a string. For other outputs or settings use {@link #renderer(String)}.
     *
     * @param <T> the root model type
     * @param name the logical template name
     * @param context the root model context, or {@code null}
     * @return the rendered template output
     */
    public <T> String render(String name, @Nullable T context) {
        return renderer(this.<T>getTemplate(name)).render(context);
    }

    /**
     * Renders a template to a string using character output, independently of the configured buffer factory.
     *
     * @param <T> the root model type
     * @param template the executable template to render
     * @param context the root model context, or {@code null}
     * @return the rendered template output
     */
    public <T> String render(ExecutableTemplate<T> template, @Nullable T context) {
        return renderer(template).render(context);
    }

    /**
     * Renders the named template to UTF-8 bytes. The array is owned by the caller.
     *
     * @param <T> the root model type
     * @param name the logical template name
     * @param context the root model context, or {@code null}
     * @return the rendered output encoded as UTF-8 bytes
     */
    public <T> byte[] renderBytes(String name, @Nullable T context) {
        return renderer(this.<T>getTemplate(name)).toBytes(context);
    }

    /**
     * Renders a template to UTF-8 bytes. The array is owned by the caller.
     *
     * @param <T> the root model type
     * @param template the executable template to render
     * @param context the root model context, or {@code null}
     * @return the rendered output encoded as UTF-8 bytes
     */
    public <T> byte[] renderBytes(ExecutableTemplate<T> template, @Nullable T context) {
        return renderer(template).toBytes(context);
    }

    /**
     * Returns a {@link Renderer} for the named template, to render a fragment, set the locale, time zone,
     * clock or data, or choose any output (stream, writer, channel, buffer).
     *
     * @param <T> the root model type
     * @param name the logical template name
     * @return a configured renderer for the template
     */
    public <T> Renderer<T> renderer(String name) {
        return renderer(this.<T>getTemplate(name));
    }

    /**
     * Returns a {@link Renderer} for the template; see {@link #renderer(String)}.
     *
     * @param <T> the root model type
     * @param template the executable template
     * @return a configured renderer for the template
     */
    public <T> Renderer<T> renderer(ExecutableTemplate<T> template) {
        return new Renderer<>(this, Objects.requireNonNull(template, "template"));
    }

    /**
     * Fluent builder for configuring and constructing a {@link Handlebars} instance.
     */
    public static class Builder {
        /** The configured template registry, or {@code null} until {@link #prepare()} runs. */
        protected TemplateRegistry templates;

        private final List<TemplateRegistry> registries = new ArrayList<>();
        private ValueFormatter formatter;
        private EscapingStrategy escaper;
        private final Map<String, Helper> helpers = new HashMap<>();
        private final Map<String, Decorator> decorators = new HashMap<>();
        private final Map<String, Object> data = new HashMap<>();
        private final List<PropertyLookup> propertyLookups = new ArrayList<>();
        private PropertyLookup propertyLookup;
        private OutputBufferFactory bufferFactory;
        private @Nullable Locale locale;
        private @Nullable ZoneId timeZone;
        private @Nullable Clock clock;
        private @Nullable MessageSource messages;
        private HelperFactory helperFactory;
        private HelperFactory resolvedHelperFactory;
        private final Map<Class<?>, Object> helperInstances = new HashMap<>();
        private final Set<Class<?>> instanceProviders = new LinkedHashSet<>();

        /** Creates a new builder pre-populated with all {@link BuiltinHelper} implementations. */
        protected Builder() {
            BuiltinHelper.forEach(helpers::put);
        }

        /**
         * Registers a global {@code @data} variable available to every render.
         *
         * @param name the data variable name (without {@code @})
         * @param value the variable value
         * @return this builder
         */
        public Builder withData(String name, Object value) {
            data.put(name, value);
            return this;
        }

        /**
         * The default locale for messages and formatting; {@link Locale#getDefault()} when not set.
         *
         * @param locale the default locale
         * @return this builder
         */
        public Builder withLocale(Locale locale) {
            this.locale = Objects.requireNonNull(locale, "locale");
            return this;
        }

        /**
         * The default time zone for {@code dateFormat} and {@code now}; the clock's zone when not set.
         *
         * @param timeZone the default time zone
         * @return this builder
         */
        public Builder withTimeZone(ZoneId timeZone) {
            this.timeZone = Objects.requireNonNull(timeZone, "timeZone");
            return this;
        }

        /**
         * The clock behind {@code now}; the system clock when not set.
         *
         * @param clock the default clock
         * @return this builder
         */
        public Builder withClock(Clock clock) {
            this.clock = Objects.requireNonNull(clock, "clock");
            return this;
        }

        /**
         * The source of messages for the {@code i18n} helper.
         *
         * @param messages the message source
         * @return this builder
         */
        public Builder withMessages(MessageSource messages) {
            this.messages = Objects.requireNonNull(messages, "messages");
            return this;
        }

        /**
         * Configures the {@link OutputBufferFactory} used for byte-oriented rendering. Defaults to a
         * pooled byte-array factory.
         *
         * @param bufferFactory the output buffer factory
         * @return this builder
         */
        public Builder withBufferFactory(OutputBufferFactory bufferFactory) {
            this.bufferFactory = bufferFactory;
            return this;
        }

        /**
         * Registers all entries from {@code globals} as global {@code @data} variables.
         *
         * @param globals map of global {@code @data} bindings
         * @return this builder
         */
        public Builder withData(Map<String, Object> globals) {
            this.data.putAll(globals);
            return this;
        }

        /**
         * Appends a custom {@link PropertyLookup} ahead of {@link DefaultPropertyLookup}.
         *
         * @param propertyLookup the property lookup strategy to add
         * @return this builder
         */
        public Builder withPropertyLookup(PropertyLookup propertyLookup) {
            propertyLookups.add(propertyLookup);
            return this;
        }

        /**
         * Registers a {@link Helper} under the given name, replacing any existing helper with that name.
         *
         * @param name the helper name
         * @param helper the helper implementation
         * @return this builder
         */
        public Builder withHelper(String name, Helper helper) {
            helpers.put(name, helper);
            return this;
        }

        /**
         * Registers public helper methods or enum constants from a helper provider class, honoring
         * {@link Helper.Provider} and {@link Helper.Method} annotations.
         *
         * @param source the helper provider class
         * @return this builder
         */
        public Builder withHelpers(Class<?> source) {
            if (HelperSources.register(helpers, Objects.requireNonNull(source, "Helper source"))) {
                instanceProviders.add(source);
            }
            return this;
        }

        /**
         * Registers public helper methods from a provider class under the supplied name prefix.
         *
         * @param prefix prefix prepended to each helper name
         * @param source the helper provider class
         * @return this builder
         */
        public Builder withHelpers(String prefix, Class<?> source) {
            Objects.requireNonNull(source, "Helper source");
            if (HelperSources.register(helpers, source, prefix)) {
                instanceProviders.add(source);
            }
            return this;
        }

        /**
         * Creates provider instances for instance helper methods; defaults to the no-argument constructor.
         *
         * @param helperFactory the factory used to instantiate helper providers
         * @return this builder
         */
        public Builder withHelperFactory(HelperFactory helperFactory) {
            this.helperFactory = Objects.requireNonNull(helperFactory, "Helper factory");
            return this;
        }

        /**
         * Registers helpers from a provider instance, enum constant, or {@link Class} provider.
         *
         * @param source a helper provider instance, enum constant, or {@link Class}
         * @return this builder
         */
        public Builder withHelpers(Object source) {
            Objects.requireNonNull(source, "Helper source");
            if (source instanceof Class<?> type) {
                return withHelpers(type);
            }
            if (HelperSources.register(helpers, source)) {
                helperInstances.put(source.getClass(), source);
            }
            return this;
        }

        /**
         * Registers public helper methods from a provider instance under the supplied name prefix.
         *
         * @param prefix prefix prepended to each helper name
         * @param source a helper provider instance, enum constant, or {@link Class}
         * @return this builder
         */
        public Builder withHelpers(String prefix, Object source) {
            Objects.requireNonNull(source, "Helper source");
            if (source instanceof Class<?> type) {
                return withHelpers(prefix, type);
            }
            if (HelperSources.register(helpers, source, prefix)) {
                helperInstances.put(source.getClass(), source);
            }
            return this;
        }

        /**
         * Registers a {@link Decorator} under the given name.
         *
         * @param name the decorator name
         * @param decorator the decorator implementation
         * @return this builder
         */
        public Builder withDecorator(String name, Decorator decorator) {
            decorators.put(name, decorator);
            return this;
        }

        /**
         * Adds a {@link TemplateRegistry} to the end of the lookup chain.
         *
         * @param registry the template registry to add
         * @return this builder
         */
        public Builder withRegistry(TemplateRegistry registry) {
            addRegistries(List.of(registry));
            return this;
        }

        /**
         * Adds multiple {@link TemplateRegistry} instances to the end of the lookup chain.
         *
         * @param registries the template registries to add in lookup order
         * @return this builder
         */
        public Builder withRegistry(TemplateRegistry... registries) {
            addRegistries(Arrays.asList(registries));
            return this;
        }

        private void addRegistries(Collection<TemplateRegistry> additions) {
            for (var registry : additions) {
                Objects.requireNonNull(registry, "Template registry");
            }
            registries.addAll(additions);
            templates = registries.size() == 1 ? registries.getFirst() : new CompositeRegistry(registries);
        }

        /**
         * Sets the {@link ValueFormatter} used to convert expression values to text.
         *
         * @param formatter the value formatter, or {@code null} to use {@link ValueFormatter#DEFAULT}
         * @return this builder
         */
        public Builder withFormatter(ValueFormatter formatter) {
            this.formatter = formatter;
            return this;
        }

        /**
         * Sets the {@link EscapingStrategy} used for escaped expressions.
         *
         * @param escaper the escaping strategy, or {@code null} to use {@link StandardEscapingStrategy#HTML}
         * @return this builder
         */
        public Builder withEscapingStrategy(EscapingStrategy escaper) {
            this.escaper = escaper;
            return this;
        }

        /** Applies default values and validates helper provider factories prior to building. */
        protected void prepare() {
            if (templates == null) {
                templates = name -> null;
            }
            if (formatter == null) {
                formatter = ValueFormatter.DEFAULT;
            }
            if (escaper == null) {
                escaper = StandardEscapingStrategy.HTML;
            }
            propertyLookup = lookupProperty(propertyLookups);
            resolvedHelperFactory = resolveHelperFactory();
            if (bufferFactory == null) {
                bufferFactory = OutputBufferFactory.byteArray().build();
            }
        }

        private HelperFactory resolveHelperFactory() {
            if (helperFactory == null) {
                var providers = new LinkedHashSet<>(instanceProviders);
                registries.forEach(registry -> providers.addAll(registry.helperProviders()));
                providers.stream()
                        .filter(type -> !helperInstances.containsKey(type))
                        .forEach(HelperSources::requireDefaultConstructor);
            }
            var delegate = helperFactory == null ? HelperFactory.DEFAULT : helperFactory;
            if (helperInstances.isEmpty()) {
                return delegate;
            }
            var instances = Map.copyOf(helperInstances);
            return new HelperFactory() {
                @Override
                public <T> T create(Class<T> type) {
                    var instance = instances.get(type);
                    return instance == null ? delegate.create(type) : type.cast(instance);
                }
            };
        }

        /**
         * Returns the template registry configured on this builder, or {@code null} if none was added yet.
         *
         * @return the configured template registry
         */
        protected TemplateRegistry configuredRegistry() {
            return templates;
        }

        /**
         * Finalizes defaults and builds a configured {@link Handlebars} instance.
         *
         * @return a new {@link Handlebars} instance
         */
        public Handlebars build() {
            prepare();
            return new Handlebars(this);
        }

        private PropertyLookup lookupProperty(List<PropertyLookup> propertyLookups) {
            return switch (propertyLookups.size()) {
                case 0 -> new DefaultPropertyLookup();
                case 1 -> PropertyLookup.chain(propertyLookups.getFirst(), new DefaultPropertyLookup());
                default ->
                    PropertyLookup.chain(Stream.concat(propertyLookups.stream(), Stream.of(new DefaultPropertyLookup()))
                            .toList());
            };
        }
    }

    /**
     * Creates a new {@link Builder} for configuring a {@link Handlebars} instance.
     *
     * @return a new builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * A {@link CharSequence} wrapper whose content is already safe for output and bypasses
     * {@link EscapingStrategy} escaping.
     *
     * @param content the pre-escaped or trusted character sequence, must not be {@code null}
     */
    public record SafeString(CharSequence content) implements CharSequence {
        /**
         * Compact constructor to enforce fail-fast null safety.
         */
        public SafeString {
            Objects.requireNonNull(content, "SafeString content cannot be null");
        }

        @Override
        public int length() {
            return content.length();
        }

        @Override
        public char charAt(int index) {
            return content.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return content.subSequence(start, end);
        }

        /**
         * MUST be overridden so the template engine prints the raw string, not the default record
         * 'SafeString[content=...]' format.
         */
        @Override
        public String toString() {
            return content.toString();
        }
    }

    /**
     * Cursor over an {@code each} value. Tracks the current item, key, index, and first/last flags, unwrapping
     * {@link Map.Entry} items into their key and value.
     *
     * <pre>{@code
     * var each = Handlebars.Utils.eachIterator(items);
     * while (each.next()) {
     *     render(each.value());
     * }
     * }</pre>
     */
    public static final class EachIterator {
        private final Iterator<?> iterator;
        private Object value;
        private Object key;
        private int index = -1;

        private EachIterator(Iterator<?> iterator) {
            this.iterator = iterator;
        }

        /**
         * Returns {@code true} when the iterable has no items.
         *
         * @return {@code true} if no items remain before iteration starts
         */
        public boolean isEmpty() {
            return index < 0 && !iterator.hasNext();
        }

        /**
         * Advances to the next item; returns {@code false} when there are no more items.
         *
         * @return {@code true} if moved to a next item, {@code false} at end of iteration
         */
        public boolean next() {
            if (!iterator.hasNext()) {
                return false;
            }
            index++;
            var item = iterator.next();
            if (item instanceof Map.Entry<?, ?> entry) {
                value = entry.getValue();
                key = entry.getKey();
            } else {
                value = item;
                key = index;
            }
            return true;
        }

        /**
         * Returns the value of the current item (the entry value when iterating a {@link Map} or bean).
         *
         * @return the current item value
         */
        public Object value() {
            return value;
        }

        /**
         * Returns the key of the current item (the entry key for maps/beans, or zero-based index otherwise).
         *
         * @return the current item key
         */
        public Object key() {
            return key;
        }

        /**
         * Returns the zero-based iteration index of the current item.
         *
         * @return the current item index
         */
        public int index() {
            return index;
        }

        /**
         * Returns {@code true} when positioned at the first item.
         *
         * @return {@code true} for the first item
         */
        public boolean first() {
            return index == 0;
        }

        /**
         * Returns {@code true} when positioned at the last item.
         *
         * @return {@code true} if there are no further items
         */
        public boolean last() {
            return !iterator.hasNext();
        }
    }

    /**
     * Static runtime utility methods shared by generated templates and built-in helpers.
     */
    public static class Utils {
        /** Creates a utility instance. */
        public Utils() {}

        /**
         * Creates an {@link EachIterator} over any iterable-like value (see {@link #asIterator(Object)}).
         *
         * @param iterable the collection, map, array, iterator, or bean to iterate, or {@code null}
         * @return a cursor over the resolved elements
         */
        public static EachIterator eachIterator(@Nullable Object iterable) {
            return new EachIterator(asIterator(iterable));
        }

        /**
         * Converts an iterable, iterator, map, array, or public bean/record into an {@link Iterator}
         * for {@code each} iteration.
         *
         * @param <T> the element type
         * @param value the value to adapt into an iterator, or {@code null}
         * @return an iterator over the elements or entries, or an empty iterator when {@code value} is {@code null}
         */
        @SuppressWarnings("unchecked")
        public static <T> Iterator<T> asIterator(@Nullable Object value) {
            if (value == null) {
                return Collections.emptyIterator();
            }
            if (value instanceof Iterable<?> iterable) {
                return (Iterator<T>) iterable.iterator();
            }
            if (value instanceof Iterator<?> it) {
                return (Iterator<T>) it;
            }
            if (value instanceof Map<?, ?> map) {
                return (Iterator<T>) map.entrySet().iterator();
            }
            if (value.getClass().isArray()) {
                return createArrayIterator(value);
            }

            Class<?> clazz = value.getClass();
            if (Modifier.isPublic(clazz.getModifiers())) {
                if (clazz.getName().startsWith("java.")) {
                    return (Iterator<T>) Collections.singleton(value).iterator();
                }
                return new PropertyIterator<>(value, ReflectionCache.of(clazz).entries());
            }
            return Collections.emptyIterator();
        }

        @SuppressWarnings("unchecked")
        private static <T> Iterator<T> createArrayIterator(Object array) {
            if (array instanceof Object[] objArray) {
                return new ObjectArrayIterator<>(objArray);
            }
            if (array instanceof int[] intArray) {
                return (Iterator<T>) new IntArrayIterator(intArray);
            }
            if (array instanceof long[] longArray) {
                return (Iterator<T>) new LongArrayIterator(longArray);
            }
            if (array instanceof float[] floatArray) {
                return (Iterator<T>) new FloatArrayIterator(floatArray);
            }
            if (array instanceof double[] doubleArray) {
                return (Iterator<T>) new DoubleArrayIterator(doubleArray);
            }

            // Fallback for less common primitives (byte[], boolean[], float[], etc.)
            return new GenericArrayIterator<>(array);
        }

        /**
         * Safely compares two objects using Handlebars/JavaScript numeric parity and enum coercion rules.
         *
         * @param a the first object, or {@code null}
         * @param b the second object, or {@code null}
         * @return a negative integer, zero, or a positive integer as {@code a} is less than, equal to,
         *     or greater than {@code b}
         * @throws IllegalArgumentException if the values are incompatible or do not implement {@link Comparable}
         */
        @SuppressWarnings("unchecked")
        public static int compare(@Nullable Object a, @Nullable Object b) {
            if (a == b) return 0;
            if (a == null || b == null) return a == null ? -1 : 1;

            // 1. The Javascript Parity Rule: 0 == 0.0
            if (a instanceof Number n1 && b instanceof Number n2) {
                // Same type (Long, BigInteger, BigDecimal, ...): compare exactly, doubles lose precision
                if (a.getClass() == b.getClass() && a instanceof Comparable<?> c1) {
                    return ((Comparable<Object>) c1).compareTo(b);
                }
                return Double.compare(n1.doubleValue(), n2.doubleValue());
            }

            // 2. Enum Coercion (Handlebars dynamic string matching)
            if (a instanceof Enum<?> ea && b instanceof CharSequence cb) {
                return ea.name().compareTo(cb.toString());
            }
            if (b instanceof Enum<?> eb && a instanceof CharSequence ca) {
                return ca.toString().compareTo(eb.name());
            }

            // 3. The Comparable Interface Fallback
            if (a instanceof Comparable<?> c1 && b instanceof Comparable<?>) {
                try {
                    return ((Comparable<Object>) c1).compareTo(b);
                } catch (ClassCastException e) {
                    // If types are fundamentally incompatible (e.g., String and Date)
                    throw new IllegalArgumentException("Cannot compare incompatible types: "
                            + a.getClass().getSimpleName()
                            + " and "
                            + b.getClass().getSimpleName());
                }
            }

            throw new IllegalArgumentException("Types do not implement Comparable: "
                    + a.getClass().getSimpleName()
                    + " and "
                    + b.getClass().getSimpleName());
        }

        /**
         * Escapes HTML special characters in {@code value} using {@link StandardEscapingStrategy#HTML}.
         *
         * @param value the character sequence to escape, or {@code null}
         * @return the escaped character sequence, or {@code null} if {@code value} is {@code null}
         */
        public static @Nullable CharSequence escapeExpression(@Nullable CharSequence value) {
            return StandardEscapingStrategy.HTML.escape(value);
        }

        /**
         * Determines the "Falseyness" of a value according to Handlebars rules.
         *
         * @param value The value to evaluate.
         * @return true if the value is considered falsey, false otherwise.
         */
        public static boolean isFalsy(@Nullable Object value) {
            return !isTruthy(value);
        }

        /**
         * Determines the "Truthiness" of a value according to Handlebars rules.
         *
         * @param value The value to evaluate.
         * @return true if the value is considered truthy, false otherwise.
         */
        public static boolean isTruthy(@Nullable Object value) {
            return switch (value) {
                case null -> false;
                case Boolean b -> b;
                case CharSequence s -> !s.isEmpty();
                case Collection<?> c -> !c.isEmpty();
                case Map<?, ?> m -> !m.isEmpty();
                case BigDecimal decimal -> decimal.signum() != 0;
                case Number n -> {
                    double numericValue = n.doubleValue();
                    yield numericValue != 0 && !Double.isNaN(numericValue);
                }
                case Object[] array -> array.length > 0;
                case Iterable<?> i -> i.iterator().hasNext();
                default -> {
                    if (value.getClass().isArray()) {
                        yield Array.getLength(value) > 0;
                    } else {
                        yield true;
                    }
                }
            };
        }

        /**
         * Creates and returns an immutable, empty map.
         *
         * @return an empty map of type {@code Map<String, Object>}
         */
        public static Map<String, @Nullable Object> mapOf() {
            return Collections.emptyMap();
        }

        /**
         * Creates a map containing a single key-value pair, allowing a {@code null} value.
         *
         * @param k1 the key
         * @param v1 the value associated with {@code k1}, may be {@code null}
         * @return a map containing the provided key-value pair
         */
        public static Map<String, @Nullable Object> mapOf(String k1, @Nullable Object v1) {
            if (v1 == null) {
                return nullableMapOf(k1, v1);
            }
            return Map.of(k1, v1);
        }

        /**
         * Creates a map containing two key-value pairs, allowing {@code null} values and preserving
         * insertion order.
         *
         * @param k1 the first key
         * @param v1 the first value associated with {@code k1}, may be {@code null}
         * @param k2 the second key
         * @param v2 the second value associated with {@code k2}, may be {@code null}
         * @return a new {@code Map<String, Object>} containing the provided key-value pairs in insertion order
         */
        public static Map<String, Object> mapOf(String k1, @Nullable Object v1, String k2, @Nullable Object v2) {
            return nullableMapOf(k1, v1, k2, v2);
        }

        /**
         * Creates a map containing three key-value pairs, allowing {@code null} values and preserving
         * insertion order.
         *
         * @param k1 the first key
         * @param v1 the first value associated with {@code k1}, may be {@code null}
         * @param k2 the second key
         * @param v2 the second value associated with {@code k2}, may be {@code null}
         * @param k3 the third key
         * @param v3 the third value associated with {@code k3}, may be {@code null}
         * @return a new {@code Map<String, Object>} containing the provided key-value pairs in insertion order
         */
        public static Map<String, @Nullable Object> mapOf(
                String k1, @Nullable Object v1, String k2, @Nullable Object v2, String k3, @Nullable Object v3) {
            return nullableMapOf(k1, v1, k2, v2, k3, v3);
        }

        /**
         * Creates a map containing four key-value pairs, allowing {@code null} values and preserving
         * insertion order.
         *
         * @param k1 the first key
         * @param v1 the first value associated with {@code k1}, may be {@code null}
         * @param k2 the second key
         * @param v2 the second value associated with {@code k2}, may be {@code null}
         * @param k3 the third key
         * @param v3 the third value associated with {@code k3}, may be {@code null}
         * @param k4 the fourth key
         * @param v4 the fourth value associated with {@code k4}, may be {@code null}
         * @return a new {@code Map<String, Object>} containing the provided key-value pairs in insertion order
         */
        public static Map<String, @Nullable Object> mapOf(
                String k1,
                @Nullable Object v1,
                String k2,
                @Nullable Object v2,
                String k3,
                @Nullable Object v3,
                String k4,
                @Nullable Object v4) {
            return nullableMapOf(k1, v1, k2, v2, k3, v3, k4, v4);
        }

        /**
         * Creates a map containing five key-value pairs, allowing {@code null} values and preserving
         * insertion order.
         *
         * @param k1 the first key
         * @param v1 the first value associated with {@code k1}, may be {@code null}
         * @param k2 the second key
         * @param v2 the second value associated with {@code k2}, may be {@code null}
         * @param k3 the third key
         * @param v3 the third value associated with {@code k3}, may be {@code null}
         * @param k4 the fourth key
         * @param v4 the fourth value associated with {@code k4}, may be {@code null}
         * @param k5 the fifth key
         * @param v5 the fifth value associated with {@code k5}, may be {@code null}
         * @return a new {@code Map<String, Object>} containing the provided key-value pairs in insertion order
         */
        public static Map<String, @Nullable Object> mapOf(
                String k1,
                @Nullable Object v1,
                String k2,
                @Nullable Object v2,
                String k3,
                @Nullable Object v3,
                String k4,
                @Nullable Object v4,
                String k5,
                @Nullable Object v5) {
            return nullableMapOf(k1, v1, k2, v2, k3, v3, k4, v4, k5, v5);
        }

        /**
         * Creates a map containing six key-value pairs, allowing {@code null} values and preserving
         * insertion order.
         *
         * @param k1 the first key
         * @param v1 the first value associated with {@code k1}, may be {@code null}
         * @param k2 the second key
         * @param v2 the second value associated with {@code k2}, may be {@code null}
         * @param k3 the third key
         * @param v3 the third value associated with {@code k3}, may be {@code null}
         * @param k4 the fourth key
         * @param v4 the fourth value associated with {@code k4}, may be {@code null}
         * @param k5 the fifth key
         * @param v5 the fifth value associated with {@code k5}, may be {@code null}
         * @param k6 the sixth key
         * @param v6 the sixth value associated with {@code k6}, may be {@code null}
         * @return a new {@code Map<String, Object>} containing the provided key-value pairs in insertion order
         */
        public static Map<String, @Nullable Object> mapOf(
                String k1,
                @Nullable Object v1,
                String k2,
                @Nullable Object v2,
                String k3,
                @Nullable Object v3,
                String k4,
                @Nullable Object v4,
                String k5,
                @Nullable Object v5,
                String k6,
                @Nullable Object v6) {
            return nullableMapOf(k1, v1, k2, v2, k3, v3, k4, v4, k5, v5, k6, v6);
        }

        /**
         * Creates a new {@code Map<String, Object>} populated with alternating keys and values,
         * allowing {@code null} values and preserving insertion order.
         *
         * @param keysAndValues alternating keys (at even indices {@code 0, 2, ...}, must be
         *     {@link String}) and values (at odd indices {@code 1, 3, ...})
         * @return a {@code Map<String, Object>} containing the provided key-value pairs in insertion order
         * @throws IllegalArgumentException if {@code keysAndValues} has an odd number of elements
         * @throws ClassCastException if any key is not a {@link String}
         */
        public static Map<String, @Nullable Object> mapOf(@Nullable Object... keysAndValues) {
            return nullableMapOf(keysAndValues);
        }

        private static Map<String, @Nullable Object> nullableMapOf(@Nullable Object... keysAndValues) {
            if (keysAndValues.length % 2 != 0) {
                throw new IllegalArgumentException("Must have an even number of arguments");
            }
            var map = new LinkedHashMap<String, Object>();
            for (int i = 0; i < keysAndValues.length; i += 2) {
                map.put((String) keysAndValues[i], keysAndValues[i + 1]);
            }
            return map;
        }

        /**
         * Throws any throwable 'sneakily' - you don't need to catch it, nor declare that you throw it
         * onwards. The exception is still thrown - javac will just stop whining about it.
         *
         * <p>Example usage:
         *
         * <pre>public void run() {
         *     throw sneakyThrow(new IOException("You don't need to catch me!"));
         * }</pre>
         *
         * <p>NB: The exception is not wrapped, ignored, swallowed, or redefined. The JVM actually does
         * not know or care about the concept of a 'checked exception'. All this method does is hide the
         * act of throwing a checked exception from the java compiler.
         *
         * <p>Note that this method has a return type of {@code RuntimeException}; it is advised you
         * always call this method as argument to the {@code throw} statement to avoid compiler errors
         * regarding no return statement and similar problems. This method won't of course return an
         * actual {@code RuntimeException} - it never returns, it always throws the provided exception.
         *
         * @param x The throwable to throw without requiring you to catch its type.
         * @return A dummy RuntimeException; this method never returns normally, it <em>always</em>
         * throws an exception!
         * @throws NullPointerException if {@code x} is {@code null}
         */
        public static RuntimeException sneakyThrow(final Throwable x) {
            if (x == null) {
                throw new NullPointerException("x");
            }

            throw sneakyThrow0(x);
        }

        /**
         * Make a checked exception un-checked and rethrow it.
         *
         * @param x   Exception to throw.
         * @param <E> Exception type.
         * @throws E Exception to throw.
         */
        @SuppressWarnings("unchecked")
        private static <E extends Throwable> E sneakyThrow0(final Throwable x) throws E {
            throw (E) x;
        }

        private static class ObjectArrayIterator<T> implements Iterator<T> {
            private int index = 0;
            private final Object[] array;

            ObjectArrayIterator(Object[] array) {
                this.array = array;
            }

            @Override
            public boolean hasNext() {
                return index < array.length;
            }

            @Override
            @SuppressWarnings("unchecked")
            public T next() {
                if (!hasNext()) throw new NoSuchElementException();
                return (T) array[index++];
            }
        }

        private static class IntArrayIterator implements Iterator<Integer> {
            private int index = 0;
            private final int[] array;

            IntArrayIterator(int[] array) {
                this.array = array;
            }

            @Override
            public boolean hasNext() {
                return index < array.length;
            }

            @Override
            public Integer next() {
                if (!hasNext()) throw new NoSuchElementException();
                return array[index++];
            }
        }

        private static class LongArrayIterator implements Iterator<Long> {
            private int index = 0;
            private final long[] array;

            LongArrayIterator(long[] array) {
                this.array = array;
            }

            @Override
            public boolean hasNext() {
                return index < array.length;
            }

            @Override
            public Long next() {
                if (!hasNext()) throw new NoSuchElementException();
                return array[index++];
            }
        }

        private static class FloatArrayIterator implements Iterator<Float> {
            private int index = 0;
            private final float[] array;

            FloatArrayIterator(float[] array) {
                this.array = array;
            }

            @Override
            public boolean hasNext() {
                return index < array.length;
            }

            @Override
            public Float next() {
                if (!hasNext()) throw new NoSuchElementException();
                return array[index++];
            }
        }

        private static class DoubleArrayIterator implements Iterator<Double> {
            private int index = 0;
            private final double[] array;

            DoubleArrayIterator(double[] array) {
                this.array = array;
            }

            @Override
            public boolean hasNext() {
                return index < array.length;
            }

            @Override
            public Double next() {
                if (!hasNext()) throw new NoSuchElementException();
                return array[index++];
            }
        }

        private static class GenericArrayIterator<T> implements Iterator<T> {
            private int index = 0;
            private final Object array;
            private final int length;

            GenericArrayIterator(Object array) {
                this.array = array;
                this.length = Array.getLength(array);
            }

            @Override
            public boolean hasNext() {
                return index < length;
            }

            @Override
            @SuppressWarnings("unchecked")
            public T next() {
                if (!hasNext()) throw new NoSuchElementException();
                return (T) Array.get(array, index++);
            }
        }

        private static class PropertyIterator<T> implements Iterator<T> {
            private int index = 0;
            private final Object source;
            private final ReflectionCache.Property[] properties;

            PropertyIterator(Object source, ReflectionCache.Property[] properties) {
                this.source = source;
                this.properties = properties;
            }

            @Override
            public boolean hasNext() {
                return index < properties.length;
            }

            @Override
            @SuppressWarnings("unchecked")
            public T next() {
                if (!hasNext()) throw new NoSuchElementException();
                var property = properties[index++];
                return (T) new AbstractMap.SimpleImmutableEntry<>(property.name(), property.get(source));
            }
        }
    }
}
