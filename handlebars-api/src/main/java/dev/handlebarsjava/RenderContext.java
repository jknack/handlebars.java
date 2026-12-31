/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import dev.handlebarsjava.buffer.OutputBuffer;
import dev.handlebarsjava.buffer.StaticText;
import dev.handlebarsjava.buffer.StringBuilderOutputBuffer;
import dev.handlebarsjava.lookup.PropertyLookup;
import java.time.Clock;
import java.time.ZoneId;
import java.util.*;
import org.jspecify.annotations.Nullable;

/**
 * Internal per-render execution state. This type is public only because generated templates and the runtime module
 * need to use it across packages. It is not part of the supported user API.
 *
 * @hidden
 */
public final class RenderContext extends RenderSession {

    private static final String PARTIAL_BLOCK_ID = "partial-block";
    private static final String PARTIAL_BLOCK = "@" + PARTIAL_BLOCK_ID;

    @SuppressWarnings("rawtypes")
    private final Deque<ExecutableTemplate> partialBlocks = new ArrayDeque<>();

    private final Handlebars handlebars;
    private final Map<Class<?>, Object> helperInstances = new HashMap<>();
    private @Nullable Frame currentFrame;
    private @Nullable Frame reusableFrames;
    // A stack to track block overrides injected by parent callers
    private final Deque<Map<String, TemplateBlock>> blockOverrides = new ArrayDeque<>();
    private int currentLine = 1;
    private @Nullable String tag;
    private int currentColumn = 1;
    private @Nullable StaticText currentIndent;

    /**
     * The part of {@link #currentIndent} that comes from partials. An indented {@code {{$block}}} does not change it:
     * after a nested block or partial, the text of its default content still contains the indentation of the block.
     */
    private @Nullable StaticText partialIndent;

    private final StringBuilder primitiveOutput = new StringBuilder(32);

    private final @Nullable Locale locale;
    private final @Nullable ZoneId timeZone;
    private final @Nullable Clock clock;
    private final Map<String, @Nullable Object> renderData;
    private String @Nullable [] inlinePartialNames;
    private TemplateBlock @Nullable [] inlinePartialBlocks;
    private int inlinePartialSize;

    RenderContext(Handlebars handlebars, OutputBuffer output) {
        this(handlebars, output, null, null, null, Map.of());
    }

    RenderContext(
            Handlebars handlebars,
            OutputBuffer output,
            @Nullable Locale locale,
            @Nullable ZoneId timeZone,
            @Nullable Clock clock,
            Map<String, @Nullable Object> data) {
        super(output);
        this.handlebars = handlebars;
        this.locale = locale;
        this.timeZone = timeZone;
        this.clock = clock;
        this.renderData = data;
    }

    /**
     * Returns the effective locale for this render (render override, engine default, or JVM default).
     *
     * @return the effective locale
     */
    public Locale locale() {
        if (locale != null) return locale;
        return handlebars.locale != null ? handlebars.locale : Locale.getDefault();
    }

    /**
     * Returns the effective clock for this render (render override, engine default, or system default zone clock).
     *
     * @return the effective clock
     */
    public Clock clock() {
        if (clock != null) return clock;
        return handlebars.clock != null ? handlebars.clock : Clock.systemDefaultZone();
    }

    /**
     * Returns the effective time zone for this render (render override, engine default, or {@link #clock()} zone).
     *
     * @return the effective time zone
     */
    public ZoneId timeZone() {
        if (timeZone != null) return timeZone;
        return handlebars.timeZone != null ? handlebars.timeZone : clock().getZone();
    }

    /**
     * Returns the configured message source, if any.
     *
     * @return the message source, or {@code null}
     */
    public @Nullable MessageSource messages() {
        return handlebars.messages;
    }

    /**
     * Formats and optionally HTML-escapes {@code value} for template output.
     *
     * @param value the value to format, or {@code null}
     * @return the formatted and escaped text, or {@code null} if nothing should be written
     */
    public @Nullable CharSequence format(@Nullable Object value) {
        if (value instanceof RenderSequence sequence) {
            return sequence;
        }
        if (value instanceof Handlebars.SafeString(CharSequence content)) {
            return content;
        }
        var formatted = formatRaw(value);
        if (formatted == null) {
            return null; // Ensure null safety before escaping
        }
        return handlebars.escaper.escape(formatted);
    }

    /**
     * Formats {@code value} without applying the escaping strategy.
     *
     * @param value the value to format, or {@code null}
     * @return the formatted text, or {@code null} if empty or {@code null}
     */
    public @Nullable CharSequence formatRaw(@Nullable Object value) {
        if (value instanceof Optional<?> optional) {
            value = optional.orElse(null);
        }
        if (value instanceof RenderSequence sequence) {
            return sequence;
        }
        var formatted = handlebars.formatter.format(value);
        if (formatted == null || formatted.isEmpty()) {
            return null;
        }
        return formatted;
    }

    /**
     * Formats and writes {@code value} to the current output buffer.
     *
     * @param value the value to write, or {@code null}
     * @param escaped {@code true} to apply escaping, {@code false} for raw output
     */
    public void writeFormatted(@Nullable Object value, boolean escaped) {
        write(escaped ? format(value) : formatRaw(value));
    }

    /**
     * Writes a block helper result. A {@code null} result means the helper wrote its own output.
     *
     * @param value the helper return value, or {@code null}
     */
    public void writeBlockResult(@Nullable Object value) {
        if (value != null) {
            var text = formatRaw(value);
            if (text instanceof RenderSequence sequence) {
                writeSequence(sequence, partialIndent);
            } else if (text != null) {
                write(text);
                if (partialIndent != null && text.charAt(text.length() - 1) == '\n') pendingIndent = partialIndent;
            }
        }
    }

    /**
     * Formats and writes a primitive {@code boolean} value to the current output buffer.
     *
     * @param value the value to write
     * @param escaped {@code true} to apply escaping, {@code false} for raw output
     */
    public void writeFormatted(boolean value, boolean escaped) {
        if (canWritePrimitive(escaped)) {
            write(value ? "true" : "false");
        } else {
            writeFormatted(Boolean.valueOf(value), escaped);
        }
    }

    /**
     * Formats and writes a primitive {@code char} value to the current output buffer.
     *
     * @param value the value to write
     * @param escaped {@code true} to apply escaping, {@code false} for raw output
     */
    public void writeFormatted(char value, boolean escaped) {
        if (handlebars.formatter == ValueFormatter.DEFAULT
                && (!escaped || handlebars.escaper instanceof StandardEscapingStrategy)) {
            primitiveOutput.setLength(0);
            primitiveOutput.append(value);
            writePrimitiveOutput(escaped);
        } else {
            writeFormatted(Character.valueOf(value), escaped);
        }
    }

    /**
     * Formats and writes a primitive {@code int} value to the current output buffer.
     *
     * @param value the value to write
     * @param escaped {@code true} to apply escaping, {@code false} for raw output
     */
    public void writeFormatted(int value, boolean escaped) {
        if (canWritePrimitive(escaped)) {
            primitiveOutput.setLength(0);
            primitiveOutput.append(value);
            writePrimitiveOutput();
        } else {
            writeFormatted(Integer.valueOf(value), escaped);
        }
    }

    /**
     * Formats and writes a primitive {@code long} value to the current output buffer.
     *
     * @param value the value to write
     * @param escaped {@code true} to apply escaping, {@code false} for raw output
     */
    public void writeFormatted(long value, boolean escaped) {
        if (canWritePrimitive(escaped)) {
            primitiveOutput.setLength(0);
            primitiveOutput.append(value);
            writePrimitiveOutput();
        } else {
            writeFormatted(Long.valueOf(value), escaped);
        }
    }

    /**
     * Formats and writes a primitive {@code float} value to the current output buffer.
     *
     * @param value the value to write
     * @param escaped {@code true} to apply escaping, {@code false} for raw output
     */
    public void writeFormatted(float value, boolean escaped) {
        if (canWritePrimitive(escaped)) {
            primitiveOutput.setLength(0);
            primitiveOutput.append(value);
            writePrimitiveOutput();
        } else {
            writeFormatted(Float.valueOf(value), escaped);
        }
    }

    /**
     * Formats and writes a primitive {@code double} value to the current output buffer.
     *
     * @param value the value to write
     * @param escaped {@code true} to apply escaping, {@code false} for raw output
     */
    public void writeFormatted(double value, boolean escaped) {
        if (canWritePrimitive(escaped)) {
            primitiveOutput.setLength(0);
            primitiveOutput.append(value);
            writePrimitiveOutput();
        } else {
            writeFormatted(Double.valueOf(value), escaped);
        }
    }

    private boolean canWritePrimitive(boolean escaped) {
        return handlebars.formatter == ValueFormatter.DEFAULT
                && (!escaped || handlebars.escaper instanceof StandardEscapingStrategy);
    }

    private void writePrimitiveOutput() {
        writePrimitiveOutput(false);
    }

    private void writePrimitiveOutput(boolean escaped) {
        try {
            write(escaped ? handlebars.escaper.escape(primitiveOutput) : primitiveOutput);
        } finally {
            primitiveOutput.setLength(0);
        }
    }

    /**
     * Acquires a temporary output buffer compatible with this render's primary buffer.
     *
     * @return a new or pooled output buffer
     */
    public OutputBuffer newBuffer() {
        return buffer instanceof StringBuilderOutputBuffer
                ? new StringBuilderOutputBuffer(new StringBuilder())
                : handlebars.bufferFactory.acquire();
    }

    /**
     * Resolves property {@code name} against {@code model} using the engine's property lookup.
     *
     * @param model the target context object, or {@code null}
     * @param name the property name
     * @param mode fallback behavior when the property is not found
     * @return the resolved value, or {@code null}
     */
    public @Nullable Object lookupProperty(@Nullable Object model, String name, PropertyLookup.FallbackMode mode) {
        return handlebars.propertyLookup.lookup(model, name, mode);
    }

    private static final Object MISSING = new Object();

    /**
     * Tells whether {@code model} defines property {@code name}, even when its value is {@code null}.
     *
     * @param model the context object, or {@code null}
     * @param name the property name
     * @return {@code true} if the property exists
     */
    public boolean hasProperty(@Nullable Object model, String name) {
        return handlebars.propertyLookup.lookup(model, name, (scope, key, cause) -> MISSING) != MISSING;
    }

    /**
     * Resolves property {@code name} with Handlebars compatibility mode, walking parent frames if absent on
     * {@code model}.
     *
     * @param model the immediate context object, or {@code null}
     * @param name the property name
     * @param mode fallback behavior when no frame defines the property
     * @return the resolved value, or {@code null}
     */
    public @Nullable Object lookupCompat(@Nullable Object model, String name, PropertyLookup.FallbackMode mode) {
        var compatMode = new CompatFallbackMode(mode);
        // Fast path: strictly check the immediate context first
        var result = lookupProperty(model, name, compatMode);
        if (result != null || compatMode.resolved) {
            return result;
        }

        var frame = this.currentFrame;
        while (frame != null) {
            result = lookupProperty(frame.model, name, compatMode);
            if (result != null) {
                return result;
            }
            frame = frame.parent;
        }
        return compatMode.getOrFailed();
    }

    /**
     * Returns the model from the ancestor frame at {@code depth}.
     *
     * @param depth number of parent hops from the current frame
     * @return the ancestor model, or {@code null}
     */
    public @Nullable Object parent(int depth) {
        var frame = this.currentFrame;

        for (int i = 0; i < depth && frame != null; i++) {
            frame = frame.parent;
        }

        return frame != null ? frame.model : null;
    }

    /**
     * Looks up a block parameter binding by {@code name} across active frames.
     *
     * @param name the block parameter name
     * @return the bound value, or {@code null} if not bound
     */
    public @Nullable Object blockParam(String name) {
        var frame = this.currentFrame;
        while (frame != null) {
            if (frame.blockParams != null && frame.blockParams.has(name)) {
                return frame.getBlockParam(name);
            }
            frame = frame.parent;
        }
        return null;
    }

    /**
     * Pushes a new context frame onto the frame stack, initializing root {@code @data} entries on the first frame.
     *
     * @param context the frame context model, or {@code null}
     */
    public void pushFrame(@Nullable Object context) {
        var pushRoot = currentFrame == null;
        if (reusableFrames == null) {
            currentFrame = new Frame(currentFrame, context);
        } else {
            var frame = reusableFrames;
            reusableFrames = frame.parent;
            frame.parent = currentFrame;
            frame.model = context;
            currentFrame = frame;
        }
        currentFrame.inlinePartialMark = inlinePartialSize;
        if (pushRoot) {
            currentFrame.setData("root", context);
            currentFrame.setData("locale", locale().toLanguageTag());
            // dump them all, allow to override `root`
            currentFrame.setData("timeZone", timeZone().getId());
            handlebars.data.forEach(currentFrame::setData);
            renderData.forEach(currentFrame::setData);
        }
    }

    /**
     * Pushes a frame for the current {@code each} item without block parameters.
     *
     * @param each the active iteration cursor
     */
    public void pushEachFrame(Handlebars.EachIterator each) {
        pushFrame(each.value());
        currentFrame.setEachData(each.index(), each.key(), each.first(), each.last());
    }

    /**
     * Pushes a frame for the current {@code each} item, binding {@code as |value key|} block parameters.
     *
     * @param each the active iteration cursor
     * @param value the block parameter name for the item value
     * @param key the optional block parameter name for the item key or index, or {@code null}
     */
    public void pushEachFrame(Handlebars.EachIterator each, String value, String key) {
        pushEachFrame(each);
        currentFrame.setBlockParam(value, each.value());
        if (key != null) {
            currentFrame.setBlockParam(key, each.key());
        }
    }

    /**
     * Pushes a frame for an unrolled or direct {@code each} iteration step.
     *
     * @param context the current item value, or {@code null}
     * @param index the 0-based iteration index
     * @param key the entry key or index, or {@code null}
     * @param first {@code true} if this is the first item
     * @param last {@code true} if this is the last item
     * @param blockParams zero, one, or two block parameter names ({@code value}, {@code key})
     */
    public void pushEachFrame(
            @Nullable Object context,
            int index,
            @Nullable Object key,
            boolean first,
            boolean last,
            String[] blockParams) {
        pushFrame(context);
        currentFrame.setEachData(index, key, first, last);
        if (blockParams.length > 0) {
            currentFrame.setBlockParam(blockParams[0], context);
            if (blockParams.length > 1) {
                currentFrame.setBlockParam(blockParams[1], key);
            }
        }
    }

    /**
     * Pops the current context frame and returns it to the render-local free list.
     */
    public void popFrame() {
        if (currentFrame != null) {
            var frame = currentFrame;
            currentFrame = frame.parent;
            if (currentFrame == null) {
                reusableFrames = null;
            } else {
                restoreInlinePartials(frame.inlinePartialMark);
                frame.clear();
                // Inactive frames use parent as the next link in the render-local free list.
                frame.parent = reusableFrames;
                reusableFrames = frame;
            }
        }
    }

    /**
     * Returns the model of the current frame.
     *
     * @return the current context model, or {@code null}
     */
    public @Nullable Object peekFrame() {
        return currentFrame != null ? currentFrame.model : null;
    }

    /**
     * Sets a {@code @data} variable in the current frame.
     *
     * @param key the data variable name without the {@code @} prefix
     * @param value the data value, or {@code null}
     */
    public void setData(String key, @Nullable Object value) {
        if (currentFrame != null) {
            currentFrame.setData(key, value);
        }
    }

    /**
     * Binds a block parameter in the current frame.
     *
     * @param key the block parameter name
     * @param value the bound value, or {@code null}
     */
    public void setBlockParam(String key, @Nullable Object value) {
        if (currentFrame != null) {
            currentFrame.setBlockParam(key, value);
        }
    }

    /**
     * Returns the {@code @data} map for the current frame.
     *
     * @return the data variables on the current frame, or an empty map if no frame is active
     */
    public Map<String, @Nullable Object> data() {
        return currentFrame != null ? currentFrame.getData() : Map.of();
    }

    /**
     * Looks up a {@code @data} variable by {@code key}, searching enclosing frames.
     *
     * @param key the data variable name without the {@code @} prefix
     * @return the data value, or {@code null} if undefined
     */
    public @Nullable Object data(String key) {
        return currentFrame == null ? null : currentFrame.getData(key);
    }

    /**
     * Looks up a {@code @data} variable starting {@code depth} parent frames above the current frame.
     *
     * @param depth number of parent hops from the current frame
     * @param key the data variable name without the {@code @} prefix
     * @param mode fallback behavior when the data variable is undefined
     * @return the resolved data value, or {@code null}
     */
    public @Nullable Object data(int depth, String key, PropertyLookup.FallbackMode mode) {
        var frame = this.currentFrame;

        // 1. Advance to the target depth
        for (int i = 0; i < depth && frame != null; i++) {
            frame = frame.parent;
        }

        if (frame == null) {
            return mode.resolve(null, key, null);
        }
        if (frame.hasData(key)) {
            return frame.getData(key);
        }
        return mode.resolve(frame.model, key, null);
    }

    /**
     * Returns the registered helper for {@code name}, if any.
     *
     * @param name the helper name
     * @return the registered helper, or {@code null}
     */
    public @Nullable Helper getHelper(String name) {
        return handlebars.helpers.get(name);
    }

    /**
     * Returns a helper instance required when helper methods are NOT static method. The default helper factory
     * uses the default constructor to create a new instance. Advance usage may use a custom helper factory to inject
     * dependencies into the helper instance.
     *
     * @param <T> the provider type
     * @param provider the helper provider class
     * @return the provider instance for this render session
     */
    public <T> T getHelper(Class<T> provider) {
        var instance = helperInstances.get(provider);
        if (instance == null) {
            instance = handlebars.helperFactory.create(provider);
            helperInstances.put(provider, instance);
        }
        return provider.cast(instance);
    }

    /**
     * Invokes the helper registered under {@code name}, falling back to {@code helperMissing} if unregistered.
     *
     * @param name the helper name
     * @param options the invocation options
     * @return the helper return value, or {@code null}
     */
    public @Nullable Object invokeHelper(String name, Options options) {
        try {
            var helper = handlebars.helpers.get(name);
            if (helper == null) {
                helper = handlebars.helpers.get("helperMissing");
                if (helper == null) {
                    throw new UnsupportedOperationException("Missing helper: '" + name + "'");
                }
            }
            return helper.apply(options);
        } catch (Exception e) {
            throw Handlebars.Utils.sneakyThrow(e);
        }
    }

    /**
     * Runs {@code blockHelperMissing}, skipping {@link Options} allocation unless the helper was overridden.
     *
     * @param name the missing helper or property name
     * @param value the resolved context value, or {@code null}
     * @param context the enclosing context, or {@code null}
     * @param hash named hash arguments
     * @param fn the primary block body
     * @param inverse the inverse ({@code else}) block body
     * @return the block helper result, or {@code null} if output was written directly
     */
    public @Nullable Object blockHelperMissing(
            String name,
            @Nullable Object value,
            @Nullable Object context,
            Map<String, @Nullable Object> hash,
            TemplateBlock fn,
            TemplateBlock inverse) {
        if (handlebars.defaultBlockHelperMissing) {
            return BuiltinHelper.blockHelperMissing(value, context, fn, inverse);
        }
        return invokeHelper(
                "blockHelperMissing", new Options(this, name, context, new Object[] {value}, hash, fn, inverse, true));
    }

    /**
     * Invokes a pre-resolved {@link Helper} with {@code options}.
     *
     * @param helper the helper instance
     * @param options the invocation options
     * @return the helper return value, or {@code null}
     */
    public @Nullable Object invokeHelper(Helper helper, Options options) {
        try {
            return helper.apply(options);
        } catch (Exception e) {
            throw Handlebars.Utils.sneakyThrow(e);
        }
    }

    /**
     * Invokes a helper method on {@code provider} when the overload cannot be selected statically at compile time.
     *
     * @param provider the helper provider class
     * @param name the helper name
     * @param options the invocation options
     * @return the helper return value, or {@code null}
     */
    public @Nullable Object invokeProviderHelper(Class<?> provider, String name, Options options) {
        try {
            return HelperSources.invokeProvider(provider, name, options);
        } catch (Exception e) {
            throw Handlebars.Utils.sneakyThrow(e);
        }
    }

    // ---------------------------

    /**
     * Executes a prepared {@link TemplateBlock} with {@code context}.
     *
     * @param block the block to execute
     * @param context the context value passed to the block, or {@code null}
     */
    public void renderBlock(TemplateBlock block, @Nullable Object context) {
        block.accept(context);
    }

    /**
     * Invokes the decorator registered under {@code name}, if present.
     *
     * @param name the decorator name
     * @param options the decorator invocation options
     */
    public void invokeDecorator(String name, Options options) {
        var decorator = handlebars.decorators.get(name);
        if (decorator != null) {
            try {
                decorator.accept(options);
            } catch (Exception e) {
                throw Handlebars.Utils.sneakyThrow(e);
            }
        }
    }

    /**
     * Invokes a partial block ({@code {{#> partial}}...{{/partial}}}) with {@code block} as fallback content.
     *
     * @param partialName the partial name
     * @param partialContext the partial context value, or {@code null}
     * @param hash hash parameters passed to the partial
     * @param inheritedIndent indentation of the call site, added to the one of the enclosing partial, or {@code null}
     * @param block the default/partial block body
     */
    public void invokePartialBlock(
            Object partialName,
            @Nullable Object partialContext,
            Map<String, @Nullable Object> hash,
            @Nullable StaticText inheritedIndent,
            TemplateBlock block) {
        // {{#> @partial-block}}default{{/@partial-block}}: the block of the enclosing call wins over the default
        if (PARTIAL_BLOCK.equals(String.valueOf(partialName)) && partialBlock(partialContext, hash, inheritedIndent)) {
            return;
        }

        var enclosingBlock = data(PARTIAL_BLOCK_ID);
        partialBlocks.push(block.toTemplate());
        try {
            setData(PARTIAL_BLOCK_ID, block);
            invokePartial(partialName, partialContext, hash, inheritedIndent, true);
        } finally {
            partialBlocks.pop();
            setData(PARTIAL_BLOCK_ID, enclosingBlock);
        }
    }

    /**
     * Invokes a partial ({@code {{> partial}}}), inline partial, or {@code @partial-block}.
     *
     * @param partialName the partial name or {@code "@partial-block"}
     * @param partialContext the partial context value, or {@code null}
     * @param hash hash parameters passed to the partial
     * @param inheritedIndent indentation of the call site, added to the one of the enclosing partial, or {@code null}
     */
    public void invokePartial(
            @Nullable Object partialName,
            @Nullable Object partialContext,
            Map<String, @Nullable Object> hash,
            @Nullable StaticText inheritedIndent) {
        invokePartial(partialName, partialContext, hash, inheritedIndent, false);
    }

    private void invokePartial(
            @Nullable Object partialName,
            @Nullable Object partialContext,
            Map<String, @Nullable Object> hash,
            @Nullable StaticText inheritedIndent,
            boolean hasDefaultBlock) {
        var partialNameString = String.valueOf(partialName);
        if (PARTIAL_BLOCK.equals(partialNameString)) {
            // {{> @partial-block}}
            partialBlock(partialContext, hash, inheritedIndent);
            return;
        }

        // {{*inline partial}} vs {{> partial}}
        var inlineBlock = findInlinePartial(partialNameString);
        ExecutableTemplate<?> partial =
                inlineBlock != null ? inlineBlock.toTemplate() : handlebars.templates.getTemplate(partialNameString);

        if (partial == null) {
            // Render default block: {{#> dude}}success{{/dude}}
            var rendered = hasDefaultBlock && partialBlock(partialContext, hash, inheritedIndent);
            if (!rendered) {
                var partialMissing = handlebars.helpers.get("partialMissing");
                if (partialMissing != null) {
                    try {
                        var value = partialMissing.apply(
                                new Options(this, partialNameString, partialContext, null, hash, null, null, false));
                        if (value != null) {
                            write(value instanceof CharSequence text ? text : value.toString());
                        }
                    } catch (Exception e) {
                        throw Handlebars.Utils.sneakyThrow(e);
                    }
                } else {
                    throw TemplateException.notFound(partialNameString, "The partial could not be found");
                }
            }
        } else {
            invokePartial(partial, partialContext, hash, inheritedIndent);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void invokePartial(
            ExecutableTemplate template,
            @Nullable Object context,
            Map<String, @Nullable Object> hash,
            @Nullable StaticText inheritedIndent) {
        var partialContext = context;

        if (hash != null && !hash.isEmpty()) {
            partialContext = context == null ? hash : new PartialContext(handlebars.propertyLookup, context, hash);
        }

        var previousIndent = this.currentIndent;
        var previousPartialIndent = this.partialIndent;
        int inlineMark = inlinePartialSize;
        var waiting = this.pendingIndent;
        try {
            if (inheritedIndent != null) {
                this.partialIndent = partialIndent == null ? inheritedIndent : partialIndent.concat(inheritedIndent);
            }
            this.currentIndent = this.partialIndent;
            // Pass the modified context straight into the compiled partial
            template.render(this, partialContext);
        } finally {
            this.currentIndent = previousIndent;
            this.partialIndent = previousPartialIndent;
            restoreInlinePartials(inlineMark);
            // The line after the output of the partial, if any, belongs to the caller.
            if (pendingIndent != null && pendingIndent != waiting) pendingIndent = previousPartialIndent;
        }
    }

    private boolean partialBlock(
            @Nullable Object partialContext, Map<String, @Nullable Object> hash, @Nullable StaticText inheritedIndent) {
        var block = partialBlocks.poll();
        if (block != null) {
            try {
                invokePartial(block, partialContext, hash, inheritedIndent);
            } finally {
                partialBlocks.push(block);
            }
            return true;
        }
        return false;
    }

    public void registerInlinePartial(String name, TemplateBlock block) {
        if (inlinePartialNames == null) {
            inlinePartialNames = new String[4];
            inlinePartialBlocks = new TemplateBlock[4];
        } else if (inlinePartialSize == inlinePartialNames.length) {
            int next = inlinePartialSize * 2;
            inlinePartialNames = Arrays.copyOf(inlinePartialNames, next);
            inlinePartialBlocks = Arrays.copyOf(inlinePartialBlocks, next);
        }
        inlinePartialNames[inlinePartialSize] = name;
        inlinePartialBlocks[inlinePartialSize] = block;
        inlinePartialSize++;
    }

    public @Nullable TemplateBlock findInlinePartial(String name) {
        // Scan top-down so inner definitions shadow outer ones
        for (int i = inlinePartialSize - 1; i >= 0; i--) {
            if (inlinePartialNames[i].equals(name)) {
                return inlinePartialBlocks[i];
            }
        }
        return null;
    }

    public int markInlinePartials() {
        return inlinePartialSize;
    }

    public void restoreInlinePartials(int mark) {
        if (mark < inlinePartialSize) {
            Arrays.fill(inlinePartialNames, mark, inlinePartialSize, null);
            Arrays.fill(inlinePartialBlocks, mark, inlinePartialSize, null);
            inlinePartialSize = mark;
        }
    }

    /**
     * Returns whether the engine has a template with the given name, not counting inline partials.
     *
     * @param name the template name
     * @return {@code true} if the template exists
     */
    public boolean hasTemplate(String name) {
        return handlebars.templates.getTemplate(name) != null;
    }

    /**
     * Pushes a map of named block overrides onto the override stack.
     *
     * @param blocks the block overrides keyed by block name
     */
    public void pushBlocks(Map<String, TemplateBlock> blocks) {
        blockOverrides.push(blocks);
    }

    /**
     * Pops the most recently pushed block override map from the override stack.
     *
     * @param blocks the block override map passed to the matching {@link #pushBlocks(Map)} call
     */
    public void popBlocks(Map<String, TemplateBlock> blocks) {
        blockOverrides.pop();
    }

    /**
     * Finds the innermost override block registered for {@code name}.
     *
     * @param name the block name
     * @return the override block, or {@code null} if none is active
     */
    public @Nullable TemplateBlock getOverrideBlock(String name) {
        var iterator = blockOverrides.descendingIterator();

        while (iterator.hasNext()) {
            var block = iterator.next().get(name);
            if (block != null) return block;
        }
        return null;
    }

    /**
     * Returns the active partial indentation prefix.
     *
     * @return the active indentation, or {@code null}
     */
    public @Nullable StaticText getIndent() {
        return currentIndent;
    }

    /**
     * Sets the active partial indentation prefix.
     *
     * @param indent the indentation prefix, or {@code null}
     */
    public void setIndent(@Nullable StaticText indent) {
        this.currentIndent = indent;
    }

    /**
     * Returns the indentation to write before the next output.
     *
     * @return the pending indentation, or {@code null} if the current line does not need one
     */
    public @Nullable StaticText getPendingIndent() {
        return pendingIndent;
    }

    /**
     * Sets the indentation to write before the next output. Code that redirects the output clears it first and
     * restores it afterwards, because it belongs to the current line of the original output.
     *
     * @param indent the pending indentation, or {@code null}
     */
    public void setPendingIndent(@Nullable StaticText indent) {
        this.pendingIndent = indent;
    }

    /**
     * Writes pre-encoded static text, applying {@code indent} after line breaks when non-null. The indentation of a
     * partial after a trailing line break is written together with the next output, if there is any.
     *
     * @param text the pre-encoded static text segment
     * @param indent the active indentation prefix, or {@code null}
     * @param last {@code true} if no further segment follows in the current block or partial
     */
    public void writeStatic(StaticText text, @Nullable StaticText indent, boolean last) {
        var lineEnds = text.lineEnds();
        if (indent == null || lineEnds.length == 0) {
            write(text);
            return;
        }
        flushIndent();
        // The indentation of a {{$block}} is written at once: what waits is always the indentation of the partial.
        boolean defer = last || indent == partialIndent;
        buffer.writeStatic(text, indent, defer);
        if (defer && lineEnds[lineEnds.length - 1] == text.bytes().length) pendingIndent = partialIndent;
    }

    /**
     * Writes static UTF-8 text in one call, or line by line followed by {@code indent} when an indent is active. When
     * {@code last} is {@code true}, the indent after a trailing newline is written together with the next output.
     *
     * @param text UTF-8 encoded static bytes
     * @param lineEnds byte offsets immediately following each newline in {@code text}
     * @param indent UTF-8 indentation bytes, or {@code null}
     * @param last {@code true} if no further segment follows in the current block or partial
     */
    public void writeStatic(byte[] text, int[] lineEnds, @Nullable byte[] indent, boolean last) {
        if (indent == null || lineEnds.length == 0) {
            write(text);
            return;
        }
        flushIndent();
        int start = 0;
        for (int end : lineEnds) {
            if (last && end == text.length) {
                pendingIndent = partialIndent;
                break;
            }
            buffer.write(text, start, end - start);
            buffer.write(indent);
            start = end;
        }
        if (start < text.length) {
            buffer.write(text, start, text.length - start);
        }
    }

    /**
     * Computes byte offsets just past each {@code '\n'} in UTF-8 {@code text}; {@code '\n'} never occurs inside a
     * multibyte sequence.
     *
     * @param text UTF-8 encoded bytes
     * @return array of byte offsets immediately following each newline
     */
    public static int[] lineEnds(byte[] text) {
        int count = 0;
        for (byte b : text) {
            if (b == '\n') count++;
        }
        var ends = new int[count];
        for (int i = 0, n = 0; n < count; i++) {
            if (text[i] == '\n') ends[n++] = i + 1;
        }
        return ends;
    }

    /**
     * Temporarily redirects output. The caller owns {@code out} and must restore the previous buffer.
     *
     * @param out the replacement output buffer
     */
    public void setOut(OutputBuffer out) {
        this.buffer = out;
    }

    /**
     * Updates the current source trace location used for error reporting.
     *
     * @param tag the current template tag text, or {@code null}
     * @param line the 1-based line number
     * @param column the 1-based column number
     */
    public void setTrace(@Nullable String tag, int line, int column) {
        this.tag = tag;
        this.currentLine = line;
        this.currentColumn = column;
    }

    /**
     * Returns the template tag recorded for the current trace location.
     *
     * @return the tag text, or {@code null}
     */
    public @Nullable String getTag() {
        return tag;
    }

    /**
     * Returns the 1-based line number of the current trace location.
     *
     * @return the 1-based line number
     */
    public int getLine() {
        return currentLine;
    }

    /**
     * Returns the 1-based column number of the current trace location.
     *
     * @return the 1-based column number
     */
    public int getColumn() {
        return currentColumn;
    }

    private static class PartialContext extends AbstractMap<String, @Nullable Object> {
        private final PropertyLookup propertyLookup;
        private final Object context;
        private final Map<String, @Nullable Object> hash;

        public PartialContext(
                PropertyLookup propertyLookup, @Nullable Object context, Map<String, @Nullable Object> hash) {
            this.propertyLookup = propertyLookup;
            this.context = context;
            this.hash = hash;
        }

        @Override
        public Set<Entry<String, @Nullable Object>> entrySet() {
            var result = new LinkedHashMap<String, @Nullable Object>();
            // Maps and beans contribute their properties, collections and arrays their elements by index
            var it = Handlebars.Utils.eachIterator(context);
            while (it.next()) {
                // A plain value such as a string or a number iterates over itself and has no properties
                if (it.value() != context) {
                    result.put(String.valueOf(it.key()), it.value());
                }
            }
            // override all them
            result.putAll(hash);
            return result.entrySet();
        }

        @Override
        public boolean containsKey(Object key) {
            if (hash.containsKey(key)) {
                return true;
            }
            try {
                propertyLookup.lookup(context, (String) key, PropertyLookup.STRICT);
                return true;
            } catch (IllegalArgumentException e) {
                return false;
            }
        }

        @Override
        public @Nullable Object get(Object key) {
            // Check the hash overrides first
            if (hash.containsKey(key)) {
                return hash.get(key);
            }
            // Fall back to the original context object
            return propertyLookup.lookup(context, (String) key, PropertyLookup.DEFAULT);
        }
    }

    private static class FlatMap {
        private String[] keys;
        private Object[] values;
        private int initialSize;
        private int size;

        private FlatMap(int initialSize) {
            this.initialSize = initialSize;
        }

        private void put(String key, Object value) {
            if (keys == null) {
                keys = new String[initialSize];
                values = new Object[initialSize];
            }
            for (int i = 0; i < size; i++) {
                if (keys[i].equals(key)) {
                    values[i] = value;
                    return;
                }
            }
            if (size == keys.length) {
                keys = Arrays.copyOf(keys, size * 2);
                values = Arrays.copyOf(values, size * 2);
            }
            keys[size] = key;
            values[size] = value;
            size++;
        }

        public Object get(String key) {
            for (int i = 0; i < size; i++) {
                if (keys[i].equals(key)) {
                    return values[i];
                }
            }
            return null;
        }

        public boolean has(String key) {
            for (int i = 0; i < size; i++) {
                if (keys[i].equals(key)) {
                    return true;
                }
            }
            return false;
        }

        public Map<String, @Nullable Object> toMap() {
            if (size == 0) {
                return Map.of();
            }
            Map<String, Object> map = new HashMap<>(size);
            for (int i = 0; i < size; i++) {
                map.put(keys[i], values[i]);
            }
            return map;
        }

        private void clear() {
            if (size > 0) {
                Arrays.fill(keys, 0, size, null);
                Arrays.fill(values, 0, size, null);
                size = 0;
            }
        }
    }

    private static class Frame {
        Frame parent;
        Object model;
        private boolean hasEachData;
        private Object eachIndex;
        private Object eachIndex1;
        private Object eachKey;
        private boolean eachFirst;
        private boolean eachLast;
        private int inlinePartialMark;

        // Parallel arrays for @data variables
        private FlatMap data;

        // Parallel arrays for block params (e.g., |user|)
        private FlatMap blockParams;

        public Frame(Frame parent, Object model) {
            this.parent = parent;
            this.model = model;
        }

        public boolean hasData(String key) {
            if (data != null && data.has(key)) {
                return true;
            }
            if (hasEachData && isEachDataKey(key)) {
                return true;
            }
            return parent != null && parent.hasData(key);
        }

        public Map<String, @Nullable Object> getData() {
            if (!hasEachData) {
                return data == null ? Map.of() : data.toMap();
            }
            var result = new HashMap<String, Object>(8);
            result.put("index", eachIndex);
            result.put("index_1", eachIndex1);
            result.put("first", eachFirst);
            result.put("last", eachLast);
            result.put("key", eachKey);
            if (data != null) {
                result.putAll(data.toMap());
            }
            return result;
        }

        public @Nullable Object getData(String key) {
            Object value = null;
            if (data != null && data.has(key)) {
                value = data.get(key);
            } else if (hasEachData) {
                value = eachDataValue(key);
            }
            if (value != null) {
                return value;
            }
            return parent != null ? parent.getData(key) : null;
        }

        private static boolean isEachDataKey(String key) {
            return "index".equals(key)
                    || "index_1".equals(key)
                    || "first".equals(key)
                    || "last".equals(key)
                    || "key".equals(key);
        }

        private @Nullable Object eachDataValue(String key) {
            if (key == null) {
                return null;
            }
            return switch (key) {
                case "index" -> eachIndex;
                case "index_1" -> eachIndex1;
                case "first" -> eachFirst;
                case "last" -> eachLast;
                case "key" -> eachKey;
                default -> null;
            };
        }

        public void setEachData(int index, Object key, boolean first, boolean last) {
            hasEachData = true;
            eachIndex = Integer.valueOf(index);
            eachIndex1 = Integer.valueOf(index + 1);
            eachKey = key;
            eachFirst = first;
            eachLast = last;
        }

        public void setData(String key, Object value) {
            if (data == null) {
                data = new FlatMap(10);
            }
            data.put(key, value);
        }

        public void setBlockParam(String key, Object value) {
            if (blockParams == null) {
                blockParams = new FlatMap(3);
            }
            blockParams.put(key, value);
        }

        public @Nullable Object getBlockParam(String key) {
            return blockParams == null ? null : blockParams.get(key);
        }

        public void clear() {
            model = null;
            hasEachData = false;
            eachIndex = null;
            eachIndex1 = null;
            eachKey = null;
            if (data != null) {
                data.clear();
            }
            if (blockParams != null) {
                blockParams.clear();
            }
        }
    }

    private static class CompatFallbackMode implements PropertyLookup.FallbackMode {
        private final PropertyLookup.FallbackMode mode;

        private String failedKey;
        private Throwable failedCause;

        boolean resolved = true;

        public CompatFallbackMode(PropertyLookup.FallbackMode fallbackMode) {
            this.mode = fallbackMode;
        }

        @Override
        public @Nullable Object resolve(@Nullable Object scope, @Nullable String key, @Nullable Throwable cause) {
            resolved = false;
            if (mode == PropertyLookup.STRICT) {
                // Record the first failure, but DO NOT instantiate an exception yet!
                if (failedKey == null) {
                    failedKey = key;
                    failedCause = cause;
                }
                // keep traversing the scope upward
                return null;
            } else {
                return mode.resolve(scope, key, cause);
            }
        }

        public Object getOrFailed() {
            if (failedKey != null) {
                throw new IllegalArgumentException("'" + failedKey + "' not defined", failedCause);
            }
            return null;
        }
    }
}
