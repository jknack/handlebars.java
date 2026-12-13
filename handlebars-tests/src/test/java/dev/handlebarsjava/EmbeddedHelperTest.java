/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;

import dev.handlebarsjava.helper.EmbeddedHelper;
import dev.handlebarsjava.test.HandlebarsTest;

class EmbeddedHelperTest {

    private static final TemplateLoader loader = name -> name.equals("user/profile.hbs") ? "Hello {{name}}" : null;

    final EmbeddedHelper embeddedHelper = new EmbeddedHelper(loader);

    @HandlebarsTest
    void defaultId() {
        expectTemplate("{{embedded \"user/profile.hbs\"}}")
                .withHelpers(embeddedHelper)
                .rendersTo("<script id=\"user-profile-hbs\" type=\"text/x-handlebars\">\nHello {{name}}\n</script>");
    }

    @HandlebarsTest
    void customId() {
        expectTemplate("{{embedded \"user/profile.hbs\" \"x\"}}")
                .withHelpers(embeddedHelper)
                .rendersTo("<script id=\"x\" type=\"text/x-handlebars\">\nHello {{name}}\n</script>");

        expectTemplate("{{embedded \"user/profile.hbs\" \"x&b\"}}")
                .withHelpers(embeddedHelper)
                .rendersTo("<script id=\"x&amp;b\" type=\"text/x-handlebars\">\nHello {{name}}\n</script>");
    }
}
