/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package com.github.jknack.handlebars.issues;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.github.jknack.handlebars.*;

public class Issue690 extends AbstractTest {

  @Override
  protected void configure(Handlebars handlebars) {
    handlebars.registerHelperMissing(
        new Helper<Object>() {
          @Override
          public Object apply(Object context, Options options) throws IOException {
            return options.data(Context.PARAM_SIZE);
          }
        });
  }

  @Test
  public void shouldNotThrowSyntaxError() throws IOException {
    shouldCompileTo("{{missing}} {{missing something}}", $, "0 1");
  }
}
