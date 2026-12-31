/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PathExpressionTest {
    @Test
    void parsesContextAndDataPrefixesWithoutChangingKeys() {
        assertThat(PathExpression.parse("@../../index")).isEqualTo(new PathExpression(2, "index", true, true));
        assertThat(PathExpression.parse("../this")).isEqualTo(new PathExpression(1, "", true, false));
        assertThat(PathExpression.parse("this/[a.b]/name")).isEqualTo(new PathExpression(0, "[a.b]/name", true, false));
        assertThat(PathExpression.parse("./name")).isEqualTo(new PathExpression(0, "name", true, false));
        assertThat(PathExpression.parse("user.name")).isEqualTo(new PathExpression(0, "user.name", false, false));
        assertThat(PathExpression.parse("[this]")).isEqualTo(new PathExpression(0, "[this]", false, false));
    }

    @Test
    void tokenizesBracketedAndDecimalKeysConsistently() {
        assertThat(PathExpression.segments("user.[a.b/c].name")).containsExactly("user", "[a.b/c]", "name");
        assertThat(PathExpression.segments("values.1.25.name")).containsExactly("values", "1.25", "name");
        assertThat(PathExpression.segments("line1.0.name")).containsExactly("line1", "0", "name");
        assertThat(PathExpression.segments("a.v2.1.25")).containsExactly("a", "v2", "1.25");
        assertThat(PathExpression.segments("-1.5")).containsExactly("-1.5");
        assertThat(PathExpression.segments("user/[]/[a[b]")).containsExactly("user", "[]", "[a[b]");
        assertThat(PathExpression.stripBrackets("[a.b/c]")).isEqualTo("a.b/c");
        assertThat(PathExpression.stripBrackets("name")).isEqualTo("name");
        assertThat(PathExpression.lastSeparator("user.[a.b/c].name")).isEqualTo(12);
        assertThat(PathExpression.lastSeparator("[a.b/c]")).isEqualTo(-1);
        assertThat(PathExpression.lastSeparator("1.25")).isEqualTo(-1);
        assertThat(PathExpression.lastSeparator("line1.0")).isEqualTo(5);
    }

    @Test
    void classifiesHelperIdentifiersWithoutSanitizingPropertyNames() {
        for (var id : new String[] {
            "helper", "even", "lte", "a-b", "", "1.25", "1.25e2", ".5", "-1.0", "0x1.0p2", "NaN", "Infinity"
        }) {
            assertThat(PathExpression.isSimpleId(id)).as(id).isTrue();
        }
        for (var path :
                new String[] {"this.name", "./name", "../name", "..", "@index", "[helper]", "a/b", "1.2.3", "[a.b]"}) {
            assertThat(PathExpression.isSimpleId(path)).as(path).isFalse();
        }
    }
}
