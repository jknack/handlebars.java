/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.runtime.RuntimeHandlebars;
import java.io.IOException;
import org.junit.jupiter.api.Test;

class TemplateExceptionTest {
    @Test
    void fragmentNotFoundPreservesMessageAndLocation() {
        var exception = TemplateException.fragmentNotFound("page.hbs", "missing");
        assertThat(exception)
                .isInstanceOf(TemplateException.FragmentNotFound.class)
                .isInstanceOf(TemplateException.class)
                .hasMessage("page.hbs: Fragment not found: 'missing'")
                .hasNoCause();
        assertThat(exception.getTemplateName()).isEqualTo("page.hbs");
        assertThat(exception.getTag()).isNull();
        assertThat(exception.getLine()).isZero();
        assertThat(exception.getColumn()).isZero();
    }

    @Test
    void defaultFragmentRenderingThrowsSpecificExceptionWithoutTemplateName() {
        ExecutableTemplate<Object> template = (session, model) -> {};
        assertThatThrownBy(() -> template.renderFragment("missing", null, null))
                .isInstanceOf(TemplateException.FragmentNotFound.class)
                .hasMessage("Fragment not found: 'missing'")
                .hasNoCause();
        assertThat(TemplateException.fragmentNotFound(null, "missing").getTemplateName())
                .isNull();
    }

    @Test
    void loadingPreservesMessageLocationAndCause() {
        var cause = new IOException("unavailable");
        var exception = TemplateException.loading("page.hbs", cause);
        assertThat(exception)
                .isInstanceOf(TemplateException.Loading.class)
                .isInstanceOf(TemplateException.class)
                .hasMessage("Could not load template: page.hbs")
                .hasCause(cause);
        assertThat(exception.getTemplateName()).isEqualTo("page.hbs");
        assertThat(exception.getTag()).isNull();
        assertThat(exception.getLine()).isZero();
        assertThat(exception.getColumn()).isZero();
    }

    @Test
    void runtimeLoaderPropagatesSpecificLoadingException() {
        var cause = new IOException("unavailable");
        var runtime = RuntimeHandlebars.builder()
                .withLoader(name -> {
                    throw cause;
                })
                .build();
        assertThatThrownBy(() -> runtime.getTemplate("page.hbs"))
                .isInstanceOf(TemplateException.Loading.class)
                .hasCause(cause);
    }

    @Test
    void runtimeFragmentRenderingThrowsSpecificException() {
        var runtime = RuntimeHandlebars.builder().build();
        var template = runtime.getInlineTemplate("page.hbs", "{{#fragment 'content'}}body{{/fragment}}");
        var session = runtime.newSession();
        try (var out = session.buffer()) {
            assertThatThrownBy(() -> template.renderFragment("missing", session, null))
                    .isInstanceOf(TemplateException.FragmentNotFound.class)
                    .hasMessage("page.hbs: Fragment not found: 'missing'");
        }
    }
}
