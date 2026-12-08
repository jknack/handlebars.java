/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.parser.TemplateOpCode.Symbol;
import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;

class ParserApiTest {
    @Test
    void publicSignaturesDoNotExposeAntlr() {
        for (var type : new Class<?>[] {
            HandlebarsParser.class,
            HandlebarsErrorReporter.class,
            ParsedTemplate.class,
            TemplateOpCode.class,
            Symbol.class,
            CompilerOption.class
        }) {
            assertIndependentOfAntlr(type);
        }
    }

    private static void assertIndependentOfAntlr(Class<?> type) {
        assertThat(type.toGenericString()).doesNotContain("org.antlr");
        if (type.getGenericSuperclass() != null) {
            assertThat(type.getGenericSuperclass().getTypeName()).doesNotContain("org.antlr");
        }
        for (var parent : type.getGenericInterfaces()) {
            assertThat(parent.getTypeName()).doesNotContain("org.antlr");
        }
        for (var constructor : type.getConstructors()) {
            assertThat(constructor.toGenericString()).doesNotContain("org.antlr");
        }
        for (var method : type.getMethods()) {
            assertThat(method.toGenericString()).doesNotContain("org.antlr");
        }
        for (var field : type.getFields()) {
            assertThat(field.toGenericString()).doesNotContain("org.antlr");
        }
        for (var nested : type.getDeclaredClasses()) {
            if (Modifier.isPublic(nested.getModifiers())) {
                assertIndependentOfAntlr(nested);
            }
        }
    }

    @Test
    void sourceSymbolsPreserveOriginalSpellingAndCoordinates() {
        var parsed =
                new HandlebarsParser().parse("symbols.hbs", "before\n{{echo .50 'a\\nb' path}}", java.util.Set.of());
        var call = (TemplateOpCode.InvokeHelper) parsed.instructions().getLast();
        assertThat(call.call().positionalArgs().get(0).symbol()).isEqualTo(new Symbol(".50", 2, 6));
        assertThat(call.call().positionalArgs().get(1).symbol()).isEqualTo(new Symbol("'a\\nb'", 2, 10));
        assertThat(call.call().positionalArgs().get(2).symbol()).isEqualTo(new Symbol("path", 2, 17));
        assertThat(call.call().positionalArgs().get(0).toString()).isEqualTo(".50");
        assertThat(((TemplateOpCode.Arg.Literal) call.call().positionalArgs().get(1)).value())
                .isEqualTo("a\nb");
    }

    @Test
    void sourceAndSyntaxErrorsPreserveDiagnosticColumnConventions() {
        var errors = new HandlebarsErrorReporter("page.hbs", "line\nbad token\nnext");
        var source = errors.createSourceException("invalid", new Symbol("token", 2, 4));
        var syntax = errors.createSyntaxException("invalid", "token", 2, 4);
        assertThat(source.getLine()).isEqualTo(2);
        assertThat(source.getColumn()).isEqualTo(5);
        assertThat(syntax.getLine()).isEqualTo(2);
        assertThat(syntax.getColumn()).isEqualTo(4);
        var evidence = "\n   1 | line\n   2 | bad token\n     |      ^^^^^\n   3 | next";
        assertThat(source).hasMessage("page.hbs:[2,5]: invalid:" + evidence);
        assertThat(syntax).hasMessage("page.hbs:[2,4]: invalid:" + evidence);
    }
}
