/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package com.github.jknack.handlebars.issues;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.github.jknack.handlebars.Handlebars;

public class Issue1236 {

  private final Handlebars handlebars = new Handlebars();

  @Test
  public void parentNameInsideEachOverNumbers() throws IOException {
    Map<String, Object> model = Map.of("items", List.of(1, 2), "total", 2);

    assertEquals("1 of 2,2 of 2,", render("{{#each items}}{{this}} of {{total}},{{/each}}", model));
  }

  @Test
  public void parentNameInsideBlockNestedInNumericContext() throws IOException {
    Map<String, Object> model = Map.of("pages", List.of(1, 2), "showLinks", true);

    assertEquals(
        "<a>1</a><a>2</a>",
        render("{{#each pages}}{{#if showLinks}}<a>{{this}}</a>{{/if}}{{/each}}", model));
  }

  @Test
  public void parentDataVariableInsideNumericContext() throws IOException {
    Map<String, Object> model = Map.of("groups", List.of(List.of(1, 2), List.of(3)));

    assertEquals(
        "001", render("{{#each groups}}{{#each this}}{{@../index}}{{/each}}{{/each}}", model));
  }

  private String render(final String template, final Object model) throws IOException {
    return handlebars.compileInline(template).apply(model);
  }
}
