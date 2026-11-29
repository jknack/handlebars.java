/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package com.github.jknack.handlebars.issues;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;

import com.github.jknack.handlebars.AbstractTest;
import com.github.jknack.handlebars.Handlebars;

public class Issue1092 extends AbstractTest {

  static final String NOW = "2026-11-29 08:00:00";
  DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  @Override
  protected void configure(Handlebars handlebars) {
    handlebars.registerHelper("$now", (context, options) -> NOW);
    handlebars.registerHelper(
        "$timeBetween",
        (context, options) -> {
          return ChronoUnit.DAYS.between(
              LocalDateTime.parse(options.param(0), formatter),
              LocalDateTime.parse(context.toString(), formatter));
        });
  }

  @Test
  public void dollarHelperWithoutArgs() throws IOException {
    shouldCompileTo("a {{$now}} b", $, "a " + NOW + " b");
  }

  @Test
  public void dollarHelperInsideWith() throws IOException {
    shouldCompileTo("{{#with 'x' as |d|~}} {{d}} {{$now}} {{/with}}", $, "x " + NOW + " ");
  }

  @Test
  public void helperWith$ShouldWork() throws IOException {
    shouldCompileTo(
        "{{#with ($timeBetween ($now) \"2024-03-05 08:00:00\") as |days|~}}There are {{days}}"
            + " between {{$now}} and 2024-03-05.{{/with}}",
        $,
        "There are 999 between 2026-11-29 08:00:00 and 2024-03-05.");

    shouldCompileTo(
        "{{#with ($timeBetween ($now) \"2024-03-05 08:00:00\") as |days|~}}There are {{days}}"
            + " between {{$now what}} and 2024-03-05.{{/with}}",
        $,
        "There are 999 between 2026-11-29 08:00:00 and 2024-03-05.");
  }
}
