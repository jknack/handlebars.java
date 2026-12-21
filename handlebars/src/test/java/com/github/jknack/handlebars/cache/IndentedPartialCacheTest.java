/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package com.github.jknack.handlebars.cache;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Future;

import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.Test;

import com.github.jknack.handlebars.Handlebars;
import com.github.jknack.handlebars.MapTemplateLoader;
import com.github.jknack.handlebars.Template;
import com.github.jknack.handlebars.io.TemplateSource;

/**
 * With pretty print enabled, a standalone partial preceded by whitespace is compiled from an
 * indent-applying wrapper around the loaded {@link TemplateSource}. That wrapper must be a stable cache key: rendering the same
 * template again must neither re-parse the partial nor add new cache entries.
 */
public class IndentedPartialCacheTest {

  @Test
  public void indentedPartialIsCompiledOnce() throws IOException {
    ConcurrentMap<TemplateSource, Future<Pair<TemplateSource, Template>>> entries =
        new ConcurrentHashMap<>();
    Handlebars handlebars =
        new Handlebars(new MapTemplateLoader().define("p", "line1\nline2\n"))
            .with(new HighConcurrencyTemplateCache(entries))
            .prettyPrint(true);

    Template template = handlebars.compileInline("a\n  {{> p}}\nb");

    String first = template.apply(null);
    for (int i = 0; i < 5; i++) {
      assertEquals(first, template.apply(null));
    }
    // the inline template plus one entry for the indented partial
    assertEquals(2, entries.size());
  }

  @Test
  public void differentIndentsAreCachedSeparately() throws IOException {
    ConcurrentMap<TemplateSource, Future<Pair<TemplateSource, Template>>> entries =
        new ConcurrentHashMap<>();
    Handlebars handlebars =
        new Handlebars(new MapTemplateLoader().define("p", "x\ny\n"))
            .with(new HighConcurrencyTemplateCache(entries))
            .prettyPrint(true);

    Template template = handlebars.compileInline("  {{> p}}\n    {{> p}}\n");

    String first = template.apply(null);
    for (int i = 0; i < 3; i++) {
      assertEquals(first, template.apply(null));
    }
    // the inline template plus one entry per distinct indent
    assertEquals(3, entries.size());
  }
}
