/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;

import dev.handlebarsjava.test.HandlebarsTest;

public class EnumTest {

    public enum UserType {
        ADMIN,
        USER,
        GUEST
    }

    public record User(String name, UserType type) {}

    @HandlebarsTest
    void dynamicEnum() {
        expectTemplate("""
            {{#eq type 'ADMIN'}}
            john is an admin
            {{~/eq}}\
            """).withInput(new User("john", UserType.ADMIN)).rendersTo("john is an admin");
    }

    @HandlebarsTest
    void staticEnum() {
        expectTemplate("""
            {{@model dev.handlebarsjava.EnumTest$User}}
            {{#or (eq type 'ADMIN') (eq type 'USER') }}
            {{name}} is an admin
            {{else}}
            {{name}} is a guest
            {{~/or}}\
            """).withInput(new User("john", UserType.GUEST)).rendersTo("john is a guest");

        expectTemplate("""
            {{@model dev.handlebarsjava.EnumTest$User}}
            {{#eq type 'ADMIN'}}
            john is an admin
            {{~/eq}}\
            """).withInput(new User("john", UserType.ADMIN)).rendersTo("john is an admin");
    }
}
