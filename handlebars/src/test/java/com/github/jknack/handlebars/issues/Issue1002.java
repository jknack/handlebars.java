/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package com.github.jknack.handlebars.issues;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.github.jknack.handlebars.AbstractTest;
import com.github.jknack.handlebars.Handlebars;

public class Issue1002 extends AbstractTest {

  @Override
  protected void configure(Handlebars handlebars) {
    handlebars.registerHelper("raw", (context, options) -> options.fn());
  }

  @Test
  public void rawBlockShouldWork() throws IOException {
    shouldCompileTo("{{{{raw}}}}{{ ... }}{{{{/raw}}}}", $, "{{ ... }}");
  }
}
