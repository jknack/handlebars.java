/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal.compiler;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LexicalScopeTest {
    @Test
    void generatesUniqueJavaSafeNames() {
        var scope = new LexicalScope();
        assertThat(scope.generateName(null, "class")).isEqualTo("classProp");
        assertThat(scope.generateName("", "class")).isEqualTo("classProp1");
        assertThat(scope.generateName("depth0", "Title")).isEqualTo("title");
        assertThat(scope.generateName("user", "name")).isEqualTo("userName");
        assertThat(scope.generateName("user", "name")).isEqualTo("userName1");
        assertThat(scope.generateName(null, "0")).isEqualTo("a0");
        assertThat(scope.generateName(null, "1abc")).isEqualTo("a1abc");
        assertThat(scope.generateName(null, "@#$")).isEqualTo("variable");
        assertThat(scope.generateName(null, "")).isEqualTo("variable1");
        assertThat(scope.generateName("a", "")).isEqualTo("aVariable");
        assertThat(scope.generateStaticName("tmp")).isEqualTo("tmp0");
        assertThat(scope.generateStaticName("tmp")).isEqualTo("tmp1");
        assertThat(scope.generateReusableName("x")).isEqualTo(scope.generateReusableName("x"));
        assertThat(scope.generateReusableName("y")).isNotEqualTo(scope.generateReusableName("x"));
    }

    @Test
    void cachesExpressionVariables() {
        var scope = new LexicalScope();
        assertThat(scope.isCached("a.b")).isFalse();
        assertThat(scope.getCachedVariable("a.b")).isNull();
        scope.cacheVariable("a.b", "ab");
        assertThat(scope.isCached("a.b")).isTrue();
        assertThat(scope.getCachedVariable("a.b")).isEqualTo("ab");
    }
}
