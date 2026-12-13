/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;

import dev.handlebarsjava.helper.EmbeddedHelpers;
import dev.handlebarsjava.test.HandlebarsTest;

class EmbeddedHelpersTest {

    private static final TemplateLoader loader = name -> name.equals("user/profile.hbs") ? "Hello {{name}}" : null;

    final EmbeddedHelpers embeddedHelpers = new EmbeddedHelpers(loader);

    @HandlebarsTest
    void defaultId() {
        expectTemplate("{{embedded \"user/profile.hbs\"}}")
                .withHelpers(embeddedHelpers)
                .rendersTo("<script id=\"user-profile-hbs\" type=\"text/x-handlebars\">\nHello {{name}}\n</script>");
    }

    @HandlebarsTest
    void customId() {
        expectTemplate("{{embedded \"user/profile.hbs\" \"x\"}}")
                .withHelpers(embeddedHelpers)
                .rendersTo("<script id=\"x\" type=\"text/x-handlebars\">\nHello {{name}}\n</script>");

        expectTemplate("{{embedded \"user/profile.hbs\" \"x&b\"}}")
                .withHelpers(embeddedHelpers)
                .rendersTo("<script id=\"x&amp;b\" type=\"text/x-handlebars\">\nHello {{name}}\n</script>");
    }
}
