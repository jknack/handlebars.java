/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.parser;

import static org.assertj.core.api.Assertions.assertThat;

import dev.handlebarsjava.ast.Expression;
import dev.handlebarsjava.ast.Node;
import dev.handlebarsjava.ast.Reference;
import dev.handlebarsjava.ast.TemplateNode;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** Executes the snippets published in the template analysis guide. */
class RecipeTest {
    private final HandlebarsParser parser = new HandlebarsParser();

    private TemplateNode doc(String source) {
        return parser.analyze("t.hbs", source);
    }

    @Test
    void collectHelperCandidates() {
        var document =
                doc("{{#each items}}{{upper name}}{{link href=url}}{{title}}{{/each}}" + "{{#if (eq a b)}}x{{/if}}");

        var heads = EnumSet.of(
                Reference.Kind.SECTION_HEAD, Reference.Kind.SUBEXPRESSION_HEAD, Reference.Kind.DECORATOR_HEAD);

        Set<String> calls = new TreeSet<>();
        document.references().stream()
                .filter(reference -> heads.contains(reference.kind()))
                .forEach(reference -> calls.add(reference.path()));

        document.nodes(Node.OutputNode.class)
                .map(Node.OutputNode::call)
                .filter(call -> !call.arguments().isEmpty() || !call.hash().isEmpty())
                .filter(call -> call.target() instanceof Expression.PathNode)
                .forEach(call -> calls.add(((Expression.PathNode) call.target()).path()));

        assertThat(calls).containsExactly("each", "eq", "if", "link", "upper");
    }

    @Test
    void collectHelperCandidatesInsideBlocks() {
        var document = doc("{{#each items}}{{upper name}}{{link href=url}}{{title}}{{/each}}");

        Set<String> calls = new TreeSet<>();
        document.nodes(Node.OutputNode.class)
                .map(Node.OutputNode::call)
                .filter(call -> !call.bare())
                .filter(call -> call.target() instanceof Expression.PathNode)
                .forEach(call -> calls.add(((Expression.PathNode) call.target()).path()));

        assertThat(calls).containsExactly("link", "upper");
    }

    @Test
    void collectPartialReferences() {
        var document = doc("{{> header}}{{> \"footer\" ctx}}{{#> layout title=t}}x{{/layout}}"
                + "{{> (lookup . \"dyn\")}}{{< base}}y{{/base}}");

        var partials = document.nodes(Node.PartialNode.class).toList();
        assertThat(partials).hasSize(5);

        var names = partials.stream()
                .filter(partial -> !partial.dynamic())
                .map(partial -> partial.name() instanceof Expression.PathNode path
                        ? path.path()
                        : partial.name().toString())
                .distinct()
                .toList();
        assertThat(names).hasSize(4).contains("header", "layout", "base");

        var dynamic = partials.stream().filter(Node.PartialNode::dynamic).toList();
        assertThat(dynamic).hasSize(1);

        var withData = partials.stream()
                .filter(partial -> partial.context() != null || !partial.hash().isEmpty())
                .toList();
        assertThat(withData).hasSize(2);
    }

    @Test
    void collectBlockHelpersAndUsage() {
        var document = doc("{{#each items as |item i|}}{{/each}}{{^unless x}}{{/unless}}{{#if a}}{{/if}}");

        var sections = document.nodes(Node.BlockNode.class)
                .filter(block -> block.kind() == Node.BlockKind.SECTION)
                .map(block -> ((Expression.PathNode) block.head().target()).path())
                .distinct()
                .toList();
        assertThat(sections).containsExactly("each", "if");

        var withParams = document.nodes(Node.BlockNode.class)
                .filter(block -> !block.blockParams().isEmpty())
                .toList();
        assertThat(withParams).hasSize(1);
    }

    @Test
    void collectDataAndContextReferences() {
        var document = doc("{{user.name}}{{#each items}}{{../title}}{{@index}}{{fmt price currency=cur}}{{/each}}");

        var data = document.references().stream()
                .filter(reference -> reference.kind() == Reference.Kind.OUTPUT
                        || reference.kind() == Reference.Kind.ARGUMENT
                        || reference.kind() == Reference.Kind.HASH_VALUE)
                .map(Reference::path)
                .distinct()
                .toList();
        assertThat(data).contains("user.name", "price", "cur", "../title");

        var parentScope = document.references().stream()
                .filter(reference -> reference.path().startsWith("../"))
                .toList();
        assertThat(parentScope).hasSize(1);

        var dataVars = document.references().stream()
                .filter(reference -> reference.path().startsWith("@"))
                .toList();
        assertThat(dataVars).hasSize(1);
    }

    @Test
    void reportLocations() {
        var document = doc("a\n{{foo}} {{bar.baz}}");

        var lines = new ArrayList<String>();
        for (var reference : document.references()) {
            var span = reference.span();
            lines.add(reference.path() + ":" + span.startLine() + ":"
                    + document.source().substring(span.startOffset(), span.endOffset()));
        }
        assertThat(lines).containsExactly("foo:2:foo", "bar.baz:2:bar.baz");
    }
}
