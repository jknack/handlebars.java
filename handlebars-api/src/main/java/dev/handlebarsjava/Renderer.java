/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import dev.handlebarsjava.buffer.OutputBuffer;
import dev.handlebarsjava.buffer.OutputBufferFactory;
import dev.handlebarsjava.buffer.StreamingOutputBuffer;
import dev.handlebarsjava.buffer.StringBuilderOutputBuffer;
import java.io.IOException;
import java.io.OutputStream;
import java.io.Writer;
import java.nio.ByteBuffer;
import java.nio.channels.WritableByteChannel;
import java.time.Clock;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * Renders one template, or selected fragments, with per-render settings and a choice of output. Create it with
 * {@link Handlebars#renderer(String)}; it is immutable, every setter returns a new renderer, so a configured one can
 * be shared.
 *
 * <pre>{@code
 * hbs.renderer("page").locale(Locale.FRENCH).toBytes(model);
 * hbs.renderer("page").fragment("sidebar").to(model, writer);
 * }</pre>
 *
 * <p>Anything not set uses the defaults of the {@link Handlebars} instance. Output is fully rendered before it is
 * written, so nothing is written if rendering fails.
 *
 * @param <T> the model type
 */
public final class Renderer<T> {
    private static final FragmentSeparator NO_FRAGMENT_SEPARATOR = new FragmentSeparator("", "", "");

    private final Handlebars handlebars;
    private final ExecutableTemplate<T> template;
    private final @Nullable List<String> fragments;
    private final FragmentSeparator fragmentSeparator;
    final @Nullable Locale locale;
    final @Nullable ZoneId timeZone;
    final @Nullable Clock clock;
    final Map<String, @Nullable Object> data;

    Renderer(Handlebars handlebars, ExecutableTemplate<T> template) {
        this(handlebars, template, null, NO_FRAGMENT_SEPARATOR, null, null, null, Map.of());
    }

    private Renderer(
            Handlebars handlebars,
            ExecutableTemplate<T> template,
            @Nullable List<String> fragments,
            FragmentSeparator fragmentSeparator,
            @Nullable Locale locale,
            @Nullable ZoneId timeZone,
            @Nullable Clock clock,
            Map<String, @Nullable Object> data) {
        this.handlebars = handlebars;
        this.template = template;
        this.fragments = fragments;
        this.fragmentSeparator = fragmentSeparator;
        this.locale = locale;
        this.timeZone = timeZone;
        this.clock = clock;
        this.data = data;
    }

    /**
     * Renders only the named {@code {{#fragment "name"}}} block of the template, replacing any earlier selection.
     *
     * @param name the fragment name
     * @return a new renderer configured for the fragment
     */
    public Renderer<T> fragment(String name) {
        return new Renderer<>(
                handlebars,
                template,
                List.of(Objects.requireNonNull(name, "fragment")),
                fragmentSeparator,
                locale,
                timeZone,
                clock,
                data);
    }

    /**
     * Renders only the fragment identified by a {@link TemplateFragment}, such as a generated registry enum constant,
     * replacing any earlier selection.
     *
     * @param fragment the fragment to render
     * @return a new renderer configured for the fragment
     */
    public Renderer<T> fragment(TemplateFragment fragment) {
        return fragment(Objects.requireNonNull(fragment, "fragment").fragmentName());
    }

    /**
     * Renders the named fragments in the supplied order, concatenating their output. Replaces any earlier selection.
     *
     * @param names one or more fragment names
     * @return a new renderer configured for the fragments
     * @throws IllegalArgumentException if no names are supplied
     */
    public Renderer<T> fragment(String... names) {
        Objects.requireNonNull(names, "fragments");
        if (names.length == 0) throw new IllegalArgumentException("At least one fragment is required");
        return new Renderer<>(handlebars, template, List.of(names), fragmentSeparator, locale, timeZone, clock, data);
    }

    /**
     * Renders the identified fragments in the supplied order, concatenating their output. Replaces any earlier selection.
     *
     * @param fragments one or more fragments to render
     * @return a new renderer configured for the fragments
     * @throws IllegalArgumentException if no fragments are supplied
     */
    public Renderer<T> fragment(TemplateFragment... fragments) {
        Objects.requireNonNull(fragments, "fragments");
        var names = new ArrayList<String>(fragments.length);
        for (var fragment : fragments) {
            names.add(Objects.requireNonNull(fragment, "fragment").fragmentName());
        }
        return fragment(names.toArray(String[]::new));
    }

    /**
     * Separates selected fragments with {@code separator}, without a prefix or suffix.
     *
     * @param separator text placed between fragments
     * @return a new renderer configured with the separator
     */
    public Renderer<T> fragmentSeparator(String separator) {
        return fragmentSeparator(separator, "", "");
    }

    /**
     * Joins selected fragments with a separator, prefix, and suffix. The prefix and suffix surround the entire
     * selection, including a single fragment. Full-template rendering is unaffected.
     *
     * @param separator text placed between fragments
     * @param prefix text placed before the first fragment
     * @param suffix text placed after the last fragment
     * @return a new renderer configured with the joining text
     */
    public Renderer<T> fragmentSeparator(String separator, String prefix, String suffix) {
        return new Renderer<>(
                handlebars,
                template,
                fragments,
                new FragmentSeparator(
                        Objects.requireNonNull(separator, "separator"),
                        Objects.requireNonNull(prefix, "prefix"),
                        Objects.requireNonNull(suffix, "suffix")),
                locale,
                timeZone,
                clock,
                data);
    }

    /**
     * The locale for messages and formatting, see {@link Options#locale()}.
     *
     * @param locale the locale for this render
     * @return a new renderer configured with {@code locale}
     */
    public Renderer<T> locale(Locale locale) {
        return new Renderer<>(
                handlebars,
                template,
                fragments,
                fragmentSeparator,
                Objects.requireNonNull(locale, "locale"),
                timeZone,
                clock,
                data);
    }

    /**
     * The time zone for {@code dateFormat} and {@code now}, see {@link Options#timeZone()}.
     *
     * @param timeZone the time zone for this render
     * @return a new renderer configured with {@code timeZone}
     */
    public Renderer<T> timeZone(ZoneId timeZone) {
        return new Renderer<>(
                handlebars,
                template,
                fragments,
                fragmentSeparator,
                locale,
                Objects.requireNonNull(timeZone, "timeZone"),
                clock,
                data);
    }

    /**
     * The source of the current time for {@code now}, see {@link Options#clock()}.
     *
     * @param clock the clock for this render
     * @return a new renderer configured with {@code clock}
     */
    public Renderer<T> clock(Clock clock) {
        return new Renderer<>(
                handlebars,
                template,
                fragments,
                fragmentSeparator,
                locale,
                timeZone,
                Objects.requireNonNull(clock, "clock"),
                data);
    }

    /**
     * {@code @variables} for this render only. They are applied after, and win over, the global data of
     * {@link Handlebars.Builder#withData(String, Object)}, which is never modified. Replaces earlier data.
     *
     * @param data per-render {@code @variable} bindings
     * @return a new renderer configured with {@code data}
     */
    public Renderer<T> data(Map<String, @Nullable Object> data) {
        return new Renderer<>(
                handlebars,
                template,
                fragments,
                fragmentSeparator,
                locale,
                timeZone,
                clock,
                Collections.unmodifiableMap(new HashMap<>(data)));
    }

    /**
     * Renders to a string using character output, independently of the configured buffer factory.
     *
     * @param model the template root model, or {@code null}
     * @return the rendered output
     */
    public String render(@Nullable T model) {
        var builder = new StringBuilder(OutputBufferFactory.DEFAULT_INITIAL_CAPACITY);
        try (var session = session(new StringBuilderOutputBuffer(builder))) {
            execute(session, model);
            return builder.toString();
        }
    }

    /**
     * Renders to UTF-8 bytes. The array is owned by the caller; the pooled buffer is released.
     *
     * @param model the template root model, or {@code null}
     * @return the rendered UTF-8 bytes
     */
    public byte[] toBytes(@Nullable T model) {
        try (var session = session()) {
            execute(session, model);
            return session.buffer().toByteArray();
        }
    }

    /**
     * Writes UTF-8 to the stream, which is neither flushed nor closed.
     *
     * @param model the template root model, or {@code null}
     * @param out the destination output stream
     * @throws IOException if writing to the stream fails
     */
    public void to(@Nullable T model, OutputStream out) throws IOException {
        Objects.requireNonNull(out, "Output stream");
        try (var session = session()) {
            execute(session, model);
            session.buffer().writeTo(out);
        }
    }

    /**
     * Writes to the writer, which is neither flushed nor closed.
     *
     * @param model the template root model, or {@code null}
     * @param out the destination writer
     * @throws IOException if writing to the writer fails
     */
    public void to(@Nullable T model, Writer out) throws IOException {
        Objects.requireNonNull(out, "Output writer");
        try (var session = session()) {
            execute(session, model);
            out.write(session.buffer().toUtf8String());
        }
    }

    /**
     * Renders directly to the writer as output is produced. Unlike {@link #to(Object, Writer)}, a rendering failure
     * may leave partial output in the writer. The writer is neither flushed nor closed.
     *
     * @param model the template root model, or {@code null}
     * @param out the destination writer
     */
    public void streamTo(@Nullable T model, Writer out) {
        Objects.requireNonNull(out, "Output writer");
        try (var session = session(new StreamingOutputBuffer(out))) {
            execute(session, model);
        }
    }

    /**
     * Renders directly to the stream as output is produced. Unlike {@link #to(Object, OutputStream)}, a rendering
     * failure may leave partial output in the stream. The stream is neither flushed nor closed.
     *
     * @param model the template root model, or {@code null}
     * @param out the destination output stream
     */
    public void streamTo(@Nullable T model, OutputStream out) {
        Objects.requireNonNull(out, "Output stream");
        try (var session = session(new StreamingOutputBuffer(out))) {
            execute(session, model);
        }
    }

    /**
     * Writes UTF-8 to the channel, which is not closed. A channel that makes no progress causes an
     * {@link IOException}; use {@link #to(Object, Consumer)} for nonblocking I/O.
     *
     * @param model the template root model, or {@code null}
     * @param out the destination byte channel
     * @throws IOException if writing to the channel fails or the channel makes no progress
     */
    public void to(@Nullable T model, WritableByteChannel out) throws IOException {
        Objects.requireNonNull(out, "Output channel");
        try (var session = session()) {
            execute(session, model);
            session.buffer().writeTo(out);
        }
    }

    /**
     * Copies UTF-8 to the buffer and returns the number of bytes written. Rendering failure or insufficient remaining
     * space leaves the destination unchanged.
     *
     * @param model the template root model, or {@code null}
     * @param out the destination byte buffer
     * @return the number of bytes written
     * @throws java.nio.BufferOverflowException if the remaining space is insufficient
     * @throws java.nio.ReadOnlyBufferException if the destination is read-only
     */
    public int to(@Nullable T model, ByteBuffer out) {
        Objects.requireNonNull(out, "Output buffer");
        try (var session = session()) {
            execute(session, model);
            return session.buffer().writeTo(out);
        }
    }

    /**
     * Invokes {@code sink} with read-only views of the UTF-8 output. Views borrow pooled memory and are valid only
     * during the callback; it must consume or copy them and must not retain them for asynchronous I/O.
     *
     * @param model the template root model, or {@code null}
     * @param sink callback receiving read-only byte buffer views of the rendered UTF-8 output
     */
    public void to(@Nullable T model, Consumer<List<ByteBuffer>> sink) {
        Objects.requireNonNull(sink, "Output callback");
        try (var session = session()) {
            execute(session, model);
            sink.accept(session.buffer().toByteBuffer());
        }
    }

    /**
     * Opens a session with these settings on a pooled buffer, for callers that drive a template themselves. Close it
     * to release the buffer.
     *
     * @return a new render session
     */
    public RenderSession session() {
        return session(handlebars.bufferFactory.acquire());
    }

    private RenderSession session(OutputBuffer buffer) {
        return new RenderContext(handlebars, buffer, locale, timeZone, clock, data);
    }

    private void execute(RenderSession session, @Nullable T model) {
        if (fragments == null) {
            template.render(session, model);
        } else {
            session.buffer().write(fragmentSeparator.prefix());
            for (int i = 0; i < fragments.size(); i++) {
                if (i > 0) session.buffer().write(fragmentSeparator.separator());
                template.renderFragment(fragments.get(i), session, model);
            }
            session.buffer().write(fragmentSeparator.suffix());
        }
    }

    private record FragmentSeparator(String separator, String prefix, String suffix) {}
}
