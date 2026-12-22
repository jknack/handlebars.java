/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.helper.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.MessageFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MessageConverterTest {

    private static String i18next(String pattern) {
        return MessageConverter.I18NEXT.convert(pattern);
    }

    @Test
    void doubledQuoteInAMessageWithPlaceholdersBecomesOneQuote() {
        assertThat(i18next("L''utilisateur {0}")).isEqualTo("L'utilisateur {{arg0}}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"L''utilisateur {0}", "{0} said ''{1}''", "''{0}''", "Hello {0}, {1}!"})
    void doubledQuoteRendersLikeMessageFormat(String pattern) {
        var formatted = new MessageFormat(pattern).format(new Object[] {"a", "b"});

        assertThat(i18next(pattern).replace("{{arg0}}", "a").replace("{{arg1}}", "b"))
                .isEqualTo(formatted);
    }

    @Test
    void doubledQuoteInAMessageWithoutPlaceholdersIsKept() {
        // {{i18n "key"}} renders such a message without MessageFormat, so it shows both quotes as well
        assertThat(i18next("It''s here")).isEqualTo("It''s here");
    }

    @Test
    void singleQuoteIsKept() {
        assertThat(i18next("{0} doesn't exist")).isEqualTo("{{arg0}} doesn't exist");
    }

    @Test
    void quotedPlaceholderIsStillConverted() {
        assertThat(i18next("'{0}' is {0}")).isEqualTo("'{{arg0}}' is {{arg0}}");
    }

    @Test
    void quotedTextKeepsItsQuotes() {
        assertThat(i18next("'it''s' {0}")).isEqualTo("'it's' {{arg0}}");
    }

    @Test
    void doubledQuoteInsideAnArgumentFormatGoesWithTheFormat() {
        assertThat(i18next("At {0,time,h 'o''clock' a}")).isEqualTo("At {{arg0, datetime}}");
    }
}
