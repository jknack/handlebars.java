/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal;

import dev.handlebarsjava.parser.HandlebarsErrorReporter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.Token;

/** Adapts ANTLR diagnostics to parser-independent source errors. */
public final class AntlrErrorListener extends BaseErrorListener {
    private final HandlebarsErrorReporter errors;

    public AntlrErrorListener(HandlebarsErrorReporter errors) {
        this.errors = errors;
    }

    @Override
    public void syntaxError(
            Recognizer<?, ?> recognizer,
            Object offendingSymbol,
            int line,
            int charPositionInLine,
            String msg,
            RecognitionException e) {
        var text = offendingSymbol instanceof Token token ? token.getText() : null;
        throw errors.createSyntaxException(
                formatErrorMessage(msg, recognizer, e, text), text, line, charPositionInLine);
    }

    private static String formatErrorMessage(
            String msg, Recognizer<?, ?> recognizer, RecognitionException e, String found) {
        if ("<EOF>".equals(found)) found = "EOF";

        Map<String, String> mappings = Map.of(
                "token recognition error at: ", "unexpected character ",
                "no viable alternative at input: ", "unexpected character ");
        for (var mapping : mappings.entrySet()) {
            if (msg.startsWith(mapping.getKey())) {
                return mapping.getValue() + msg.substring(mapping.getKey().length());
            }
        }

        if ("EOF".equals(found)) {
            return "unexpected end of file (unclosed block or missing tag)";
        }

        if (e != null && e.getExpectedTokens() != null) {
            var vocab = recognizer.getVocabulary();
            List<String> expectedTokens = new ArrayList<>();
            for (int tokenId : e.getExpectedTokens().toArray()) {
                if (tokenId == HbsLexer.WS_CONTROL) continue;
                if (tokenId == HbsLexer.END) {
                    expectedTokens.add("closing tag");
                    continue;
                }
                if (tokenId == Token.EOF) {
                    expectedTokens.add("EOF");
                    continue;
                }
                var displayName = vocab.getDisplayName(tokenId);
                if (displayName != null) {
                    expectedTokens.add(displayName.replace("'", ""));
                }
            }

            var expected = expectedTokens.size() > 3 ? "a valid expression" : String.join(" or ", expectedTokens);
            if (msg.startsWith("mismatched input")) {
                return String.format("found '%s', expected %s", found, expected);
            } else if (msg.startsWith("extraneous input")) {
                return String.format("unexpected token '%s', expected %s", found, expected);
            }
        }
        return msg.replace("<EOF>", "EOF");
    }
}
