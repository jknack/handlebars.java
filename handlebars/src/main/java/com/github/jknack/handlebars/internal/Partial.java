/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package com.github.jknack.handlebars.internal;

import static org.apache.commons.lang3.StringUtils.join;
import static org.apache.commons.lang3.Validate.notNull;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.github.jknack.handlebars.Context;
import com.github.jknack.handlebars.FastStringWriter;
import com.github.jknack.handlebars.Handlebars;
import com.github.jknack.handlebars.HandlebarsError;
import com.github.jknack.handlebars.HandlebarsException;
import com.github.jknack.handlebars.PathCompiler;
import com.github.jknack.handlebars.PathExpression;
import com.github.jknack.handlebars.Template;
import com.github.jknack.handlebars.io.TemplateLoader;
import com.github.jknack.handlebars.io.TemplateSource;

/**
 * Partials begin with a greater than sign, like {{> box}}. Partials are rendered at runtime (as
 * opposed to compile time), so recursive partials are possible. Just avoid infinite loops. They
 * also inherit the calling context.
 *
 * @author edgar.espina
 * @since 0.1.0
 */
class Partial extends HelperResolver {

  /** Special hash/map properties that we need to override. */
  private static final List<List<PathExpression>> OVERRIDE_PROPERTIES =
      Arrays.asList(PathCompiler.compile("size"), PathCompiler.compile("empty"));

  /** The partial path. */
  private Template path;

  /** A partial context. Optional. */
  private String context;

  /** Null-Safe version of {@link #context}. */
  private String scontext;

  /** True when the partial context is a literal. */
  private boolean hasLiteral;

  /** Literal partial context (string or number). */
  private Object literal;

  /** The start delimiter. */
  private String startDelimiter;

  /** The end delimiter. */
  private String endDelimiter;

  /** The indent to apply to the partial. */
  private String indent;

  /** Template loader. */
  private TemplateLoader loader;

  /** A partial block body. */
  private Template partial;

  /** Used to clear context after partial block got executed. See #655. */
  private boolean decorate;

  private String source;

  /**
   * Creates a new {@link Partial}.
   *
   * @param handlebars The Handlebars object. Required.
   * @param path The template path.
   * @param context The template context.
   * @param hash Template params
   */
  Partial(
      final Handlebars handlebars,
      final Template path,
      final String context,
      final Map<String, Param> hash,
      final String source) {
    super(handlebars);
    this.path = notNull(path, "The path is required.");
    this.context = context;
    this.scontext = context == null ? "this" : context;
    this.hash(hash);
    this.loader = handlebars.getLoader();
    this.source = source;
  }

  @Override
  public void before(final Context context, final Writer writer) throws IOException {
    LinkedList<Map<String, Template>> partials = context.data(Context.INLINE_PARTIALS);
    partials.addLast(new HashMap<>(partials.getLast()));
  }

  @Override
  public void after(final Context context, final Writer writer) throws IOException {
    LinkedList<Map<String, Template>> partials = context.data(Context.INLINE_PARTIALS);
    if (partials.size() > 0) {
      partials.removeLast();
    }
  }

  @Override
  public boolean decorate() {
    return decorate;
  }

  /**
   * Set a literal (string or number) as partial context.
   *
   * @param has True if there is a literal.
   * @param value The literal.
   * @return This partial.
   */
  Partial setLiteralContext(final boolean has, final Object value) {
    this.hasLiteral = has;
    this.literal = value;
    return this;
  }

  /**
   * Used to clear context after partial block got executed. See #655
   *
   * @param decorate True to clear context.
   * @return This partial.
   */
  Partial setDecorate(final boolean decorate) {
    this.decorate = decorate;
    return this;
  }

  @Override
  protected void merge(final Context context, final Writer writer) throws IOException {
    try {
      String path = this.path.apply(context);
      /** Inline partial? */
      LinkedList<Map<String, Template>> partials = context.data(Context.INLINE_PARTIALS);
      Map<String, Template> inlineTemplates = partials.getLast();
      Template callee = context.data(Context.CALLEE);

      final boolean pathIsPartialBlock = "@partial-block".equals(path);
      final Template lastPartialBlock = InlinePartialUtils.partialBlock(partials);
      final boolean parentIsNotLastPartialBlock = !isCalleeOf(callee, lastPartialBlock);

      if (pathIsPartialBlock && parentIsNotLastPartialBlock) {
        throw new IllegalArgumentException(
            callee + " does not provide a @partial-block for " + this);
      }

      if (this.partial != null) {
        if (handlebars.preEvaluatePartialBlocks()) {
          this.partial.apply(context, new FastStringWriter(handlebars.blockBufferSize()));
        }

        inlineTemplates.put(
            "@partial-block",
            new PartialBlockForwardingTemplate(
                this, this.partial, InlinePartialUtils.partialBlock(partials), callee, handlebars));
      }

      Template template = InlinePartialUtils.find(partials, path);
      LinkedList<Template> inlineStack = null;

      if (template != null && !pathIsPartialBlock && !handlebars.infiniteLoops()) {
        inlineStack = context.data(Context.INLINE_INVOCATIONS);
        if (inlineStack.contains(template)) {
          String reason =
              String.format("infinite loop detected, inline partial '%s' is calling itself", path);
          String message = String.format("%s:%s:%s: %s", filename, line, column, reason);
          throw new HandlebarsException(
              new HandlebarsError(filename, line, column, reason, text(), message));
        }
        inlineStack.addLast(template);
      }

      if (template == null) {
        LinkedList<TemplateSource> invocationStack = context.data(Context.INVOCATION_STACK);

        try {
          if (invocationStack.size() >= handlebars.maxPartialDepth()) {
            String reason =
                String.format(
                    "maximum partial depth exceeded (%s), partial '%s'",
                    handlebars.maxPartialDepth(), path);
            String message = String.format("%s:%s:%s: %s", filename, line, column, reason);
            throw new HandlebarsException(
                new HandlebarsError(filename, line, column, reason, text(), message));
          }

          TemplateSource source = loader.sourceAt(path);

          if (exists(invocationStack, source.filename())) {
            TemplateSource caller = invocationStack.removeLast();
            Collections.reverse(invocationStack);

            final String message;
            final String reason;
            if (invocationStack.isEmpty()) {
              reason =
                  String.format(
                      "infinite loop detected, partial '%s' is calling itself", source.filename());

              message = String.format("%s:%s:%s: %s", caller.filename(), line, column, reason);
            } else {
              reason =
                  String.format(
                      "infinite loop detected, partial '%s' was previously loaded",
                      source.filename());

              message =
                  String.format(
                      "%s:%s:%s: %s\n%s",
                      caller.filename(),
                      line,
                      column,
                      reason,
                      "at " + join(invocationStack, "\nat "));
            }
            HandlebarsError error =
                new HandlebarsError(caller.filename(), line, column, reason, text(), message);
            throw new HandlebarsException(error);
          }

          if (indent != null) {
            source = partial(source, indent, handlebars.preventIndent());
          }

          template = handlebars.compile(source);
        } catch (FileNotFoundException fnf) {
          if (this.partial != null) {
            template = this.partial;
          } else {
            throw fnf;
          }
        }
      }
      context.setData(Context.CALLEE, this);
      Map<String, Object> hash = hash(context);
      // HACK: hide/override local attribute with parent version (if any)
      override(context, hash, OVERRIDE_PROPERTIES);
      Context ctx;
      if (hasLiteral && literal == null) {
        ctx = Context.newIsolatedPartialContext(context, hash);
      } else if (hasLiteral) {
        ctx = Context.newPartialContext(context, literal, hash);
      } else if (handlebars.explicitPartialContext() && this.context == null) {
        ctx = Context.newIsolatedPartialContext(context, hash);
      } else {
        ctx = Context.newPartialContext(context, this.scontext, hash);
      }
      try {
        template.apply(ctx, writer);
      } finally {
        if (inlineStack != null) {
          inlineStack.removeLast();
        }
      }
      context.setData(Context.CALLEE, callee);
    } catch (IOException ex) {
      String reason =
          String.format(
              "The partial '%s' at '%s' could not be found",
              loader.resolve(path.text()), ex.getMessage());
      String message = String.format("%s:%s:%s: %s", filename, line, column, reason);
      HandlebarsError error = new HandlebarsError(filename, line, column, reason, text(), message);
      throw new HandlebarsException(error);
    }
  }

  /**
   * Check for property conflicts and resolve them. Basically we ignore internal properties from Map
   * if they already present in current context.
   *
   * @param context Current context.
   * @param hash Partial context.
   * @param properties Property to check for.
   */
  private void override(
      final Context context,
      final Map<String, Object> hash,
      final List<List<PathExpression>> properties) {
    for (List<PathExpression> path : properties) {
      String key = path.toString();
      if (!hash.containsKey(key)) {
        hash.put(key, context.get(path));
      }
    }
  }

  /**
   * @param callee parent template of the currently traversed template
   * @param partialBlock partial block candidate
   * @return returns if callee and partialBlock are the same
   */
  private boolean isCalleeOf(final Template callee, final Template partialBlock) {
    if (callee == null || partialBlock == null) {
      return false;
    }

    if (!callee.filename().equalsIgnoreCase(partialBlock.filename())) {
      return false;
    }

    return Arrays.equals(callee.position(), partialBlock.position());
  }

  /**
   * True, if the file was already processed.
   *
   * @param invocationStack The current invocation stack.
   * @param filename The filename to check for.
   * @return True, if the file was already processed.
   */
  private static boolean exists(final List<TemplateSource> invocationStack, final String filename) {
    for (TemplateSource ts : invocationStack) {
      if (ts.filename().equals(filename)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Custom template source that insert an indent per each new line found. This is required by
   * Mustache Spec.
   *
   * @param source The original template source.
   * @param indent The partial indent.
   * @return A template source that insert an indent per each new line found. This is required by
   *     Mustache Spec.
   */
  private static TemplateSource partial(
      final TemplateSource source, final String indent, final boolean firstLineOnly) {
    return new IndentedTemplateSource(source, indent, firstLineOnly);
  }

  /**
   * Template source that inserts an indent per each new line found. This is required by Mustache
   * Spec.
   *
   * <p>Instances are used as {@link com.github.jknack.handlebars.cache.TemplateCache} keys, so
   * equality must be value based: two wrappers are equal when they wrap equal sources with the same
   * indent settings. Delegating {@code equals} to the wrapped source does not work, because source
   * implementations only accept their own type and a new wrapper is created on every merge.
   */
  private static final class IndentedTemplateSource implements TemplateSource {

    /** The original template source. */
    private final TemplateSource source;

    /** The indent to apply. */
    private final String indent;

    /** True if only the first line is indented. */
    private final boolean firstLineOnly;

    /**
     * Creates a new indented template source.
     *
     * @param source The original template source.
     * @param indent The partial indent.
     * @param firstLineOnly True if only the first line is indented.
     */
    IndentedTemplateSource(
        final TemplateSource source, final String indent, final boolean firstLineOnly) {
      this.source = source;
      this.indent = indent;
      this.firstLineOnly = firstLineOnly;
    }

    @Override
    public long lastModified() {
      return source.lastModified();
    }

    @Override
    public String filename() {
      return source.filename();
    }

    @Override
    public String content(final Charset charset) throws IOException {
      return partialInput(source.content(charset));
    }

    @Override
    public int hashCode() {
      return Objects.hash(source, indent, firstLineOnly);
    }

    @Override
    public boolean equals(final Object obj) {
      if (this == obj) {
        return true;
      }
      if (obj instanceof IndentedTemplateSource that) {
        return firstLineOnly == that.firstLineOnly
            && indent.equals(that.indent)
            && source.equals(that.source);
      }
      return false;
    }

    @Override
    public String toString() {
      return source.toString();
    }

    /**
     * Apply the indent to the start of each line if necessary.
     *
     * @param input The whole input.
     * @return A new input.
     */
    private String partialInput(final String input) {
      StringBuilder buffer = new StringBuilder(input.length() + indent.length());
      buffer.append(indent);
      int len = input.length();
      for (int idx = 0; idx < len; idx++) {
        char ch = input.charAt(idx);
        buffer.append(ch);
        if (!firstLineOnly && ch == '\n' && idx < len - 1) {
          buffer.append(indent);
        }
      }
      return buffer.toString();
    }
  }

  @Override
  public String text() {
    return source;
  }

  /**
   * Set the end delimiter.
   *
   * @param endDelimiter The end delimiter.
   * @return This section.
   */
  public Partial endDelimiter(final String endDelimiter) {
    this.endDelimiter = endDelimiter;
    return this;
  }

  /**
   * Set the start delimiter.
   *
   * @param startDelimiter The start delimiter.
   * @return This section.
   */
  public Partial startDelimiter(final String startDelimiter) {
    this.startDelimiter = startDelimiter;
    return this;
  }

  /**
   * The start delimiter.
   *
   * @return The start delimiter.
   */
  public String startDelimiter() {
    return startDelimiter;
  }

  /**
   * The end delimiter.
   *
   * @return The end delimiter.
   */
  public String endDelimiter() {
    return endDelimiter;
  }

  /**
   * Set an indent for the partial.
   *
   * @param indent The indent.
   * @return This partial.
   */
  public Partial indent(final String indent) {
    this.indent = indent;
    return this;
  }

  /**
   * Set a partial block body.
   *
   * @param fn Partial block.
   * @return This partial.
   */
  public Partial setPartial(final Template fn) {
    this.partial = fn;
    return this;
  }
}
