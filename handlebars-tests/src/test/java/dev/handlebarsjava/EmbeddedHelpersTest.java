/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.assertThat;

import dev.handlebarsjava.helper.EmbeddedHelpers;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import org.junit.jupiter.api.Test;

class EmbeddedHelpersTest {

    private static String render(String template) {
        var loader = (TemplateLoader) name -> name.equals("user/profile.hbs") ? "Hello {{name}}" : null;
        var hbs = RuntimeHandlebars.builder()
                .withLoader(loader)
                .withHelper(new EmbeddedHelpers(loader))
                .build();
        return hbs.render(hbs.getInlineTemplate(template), java.util.Map.of());
    }

    @Test
    void defaultId() {
        assertThat(render("{{embedded \"user/profile.hbs\"}}"))
                .isEqualTo("<script id=\"user-profile-hbs\" type=\"text/x-handlebars\">\nHello {{name}}\n</script>");
    }

    @Test
    void customId() {
        assertThat(render("{{embedded \"user/profile.hbs\" \"x\"}}"))
                .isEqualTo("<script id=\"x\" type=\"text/x-handlebars\">\nHello {{name}}\n</script>");
    }
}
