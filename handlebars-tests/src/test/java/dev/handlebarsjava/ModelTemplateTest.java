/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;

import dev.handlebarsjava.test.HandlebarsTest;
import java.util.Optional;

public class ModelTemplateTest {

    @HandlebarsTest
    void shouldSupportMapModel() {
        expectTemplate("{{@model java.util.Map<String, Object>}}\n{{this.name}}")
                .withInput(mapOf("name", "Joel"))
                .rendersTo("Joel");
    }

    @HandlebarsTest
    void shouldSupportOptionalModel() {
        expectTemplate("{{@model java.util.Optional<Object>}}\n{{this}}")
                .withInput(java.util.Optional.of("Joel"))
                .withPrintCode(true)
                .rendersTo("Joel");
    }

    @HandlebarsTest
    void shouldSupportContainerShorthands() {
        expectTemplate("{{@model mapOf<String, Object>}}\n{{this.name}}")
                .withInput(mapOf("name", "Joel"))
                .rendersTo("Joel");
        expectTemplate("{{@model listOf<String>}}\n{{#each this}}{{this}}{{/each}}")
                .withInput(java.util.List.of("a", "b"))
                .rendersTo("ab");
        expectTemplate("{{@model java.util.List<String>}}\n{{#each this}}{{this}}{{/each}}")
                .withInput(java.util.List.of("a", "b"))
                .rendersTo("ab");
        expectTemplate("{{@model setOf<String>}}\n{{#each this}}{{this}}{{/each}}")
                .withInput(java.util.Set.of("a"))
                .rendersTo("a");
        expectTemplate("{{@model java.util.Set<String>}}\n{{#each this}}{{this}}{{/each}}")
                .withInput(java.util.Set.of("a"))
                .rendersTo("a");
    }

    public record Person(String name, int age) {
        @Override
        public String toString() {
            return name;
        }
    }

    public record Holder(Optional<Person> person) {}

    @HandlebarsTest
    void shouldUnwrapOptionalRoot() {
        expectTemplate("{{@model optionalOf<dev.handlebarsjava.ModelTemplateTest$Person>}}\n{{name}}:{{age}}")
                .withInput(Optional.of(new Person("Joel", 46)))
                .withPrintCode(true)
                .rendersTo("Joel:46");
        expectTemplate("{{@model optionalOf<dev.handlebarsjava.ModelTemplateTest$Person>}}\n[{{name}}]")
                .withInput(Optional.empty())
                .rendersTo("[]");
    }

    @HandlebarsTest
    void shouldUnwrapOptionalProperty() {
        expectTemplate("{{@model dev.handlebarsjava.ModelTemplateTest$Holder}}\n{{person.name}}|{{person}}")
                .withInput(new Holder(Optional.of(new Person("Joel", 46))))
                .rendersTo("Joel|Joel");
        expectTemplate("{{@model dev.handlebarsjava.ModelTemplateTest$Holder}}\n[{{person.name}}]")
                .withInput(new Holder(Optional.empty()))
                .rendersTo("[]");
    }
}
