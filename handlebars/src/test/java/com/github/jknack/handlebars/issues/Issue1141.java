/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package com.github.jknack.handlebars.issues;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.github.jknack.handlebars.AbstractTest;
import com.github.jknack.handlebars.Context;
import com.github.jknack.handlebars.ValueResolver;
import com.github.jknack.handlebars.context.MapValueResolver;

public class Issue1141 extends AbstractTest {

  public enum Key {
    PRESENT_NULL,
    ABSENT
  }

  @Test
  public void presentNullValueResolvesToNull() {
    Map<String, Object> map = new HashMap<>();
    map.put("name", null);
    map.put("title", "hello");

    assertNull(MapValueResolver.INSTANCE.resolve(map, "name"));
    assertEquals("hello", MapValueResolver.INSTANCE.resolve(map, "title"));
    assertSame(ValueResolver.UNRESOLVED, MapValueResolver.INSTANCE.resolve(map, "missing"));
  }

  @Test
  public void presentNullValueDoesNotFallThroughToNextResolver() throws IOException {
    List<String> fallbackCalls = new ArrayList<>();
    ValueResolver recording =
        new ValueResolver() {
          @Override
          public Object resolve(final Object context, final String name) {
            fallbackCalls.add(name);
            return UNRESOLVED;
          }

          @Override
          public Object resolve(final Object context) {
            return UNRESOLVED;
          }

          @Override
          public Set<Entry<String, Object>> propertySet(final Object context) {
            return Collections.emptySet();
          }
        };

    Map<String, Object> model = new HashMap<>();
    model.put("name", null);

    Context ctx = Context.newBuilder(model).resolver(MapValueResolver.INSTANCE, recording).build();
    assertEquals("", compile("{{name}}").apply(ctx));
    assertEquals(Collections.emptyList(), fallbackCalls);

    assertEquals("", compile("{{missing}}").apply(ctx));
    assertTrue(fallbackCalls.contains("missing"));
  }

  @Test
  public void presentNullInChildMapShadowsParentScope() throws IOException {
    Map<String, Object> child = new HashMap<>();
    child.put("name", null);

    shouldCompileTo("{{#with child}}{{name}}{{/with}}", $("name", "parent", "child", child), "");
    shouldCompileTo(
        "{{#with child}}{{other}}{{/with}}", $("other", "parent", "child", child), "parent");
  }

  @Test
  public void enumMapPresentNullResolvesToNull() {
    EnumMap<Key, String> map = new EnumMap<>(Key.class);
    map.put(Key.PRESENT_NULL, null);

    assertNull(MapValueResolver.INSTANCE.resolve(map, "PRESENT_NULL"));
    assertSame(ValueResolver.UNRESOLVED, MapValueResolver.INSTANCE.resolve(map, "ABSENT"));
  }
}
