/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package com.github.jknack.handlebars.springmvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticApplicationContext;

import com.github.jknack.handlebars.Handlebars;
import com.github.jknack.handlebars.Parser;
import com.github.jknack.handlebars.Template;
import com.github.jknack.handlebars.cache.HighConcurrencyTemplateCache;
import com.github.jknack.handlebars.cache.TemplateCache;
import com.github.jknack.handlebars.io.ClassPathTemplateLoader;
import com.github.jknack.handlebars.io.TemplateSource;

public class Issue979 {

  private static class CountingCache implements TemplateCache {
    final AtomicInteger gets = new AtomicInteger();
    final TemplateCache delegate = new HighConcurrencyTemplateCache();

    @Override
    public void clear() {
      delegate.clear();
    }

    @Override
    public void evict(final TemplateSource source) {
      delegate.evict(source);
    }

    @Override
    public Template get(final TemplateSource source, final Parser parser) throws IOException {
      gets.incrementAndGet();
      return delegate.get(source, parser);
    }

    @Override
    public TemplateCache setReload(final boolean reload) {
      delegate.setReload(reload);
      return this;
    }
  }

  @Test
  public void templateCacheShouldBeConsultedOnEveryResolve() throws Exception {
    CountingCache cache = new CountingCache();
    HandlebarsViewResolver resolver =
        new HandlebarsViewResolver(new Handlebars(new ClassPathTemplateLoader("/templates")));
    resolver.setApplicationContext(new StaticApplicationContext());
    resolver.setPrefix("/");
    resolver.setSuffix(".hbs");
    resolver.setCache(true);
    resolver.setTemplateCache(cache);
    resolver.afterPropertiesSet();

    resolver.resolveViewName("hello", java.util.Locale.US);
    resolver.resolveViewName("hello", java.util.Locale.US);

    assertTrue(resolver.isCache());
    assertEquals(2, cache.gets.get());
  }

  @Test
  public void cacheDisabled() throws Exception {
    HandlebarsViewResolver resolver = new HandlebarsViewResolver();
    resolver.setCache(false);
    assertFalse(resolver.isCache());
  }
}
