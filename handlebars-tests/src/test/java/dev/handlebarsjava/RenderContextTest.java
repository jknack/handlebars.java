/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.assertj.core.api.Assertions.*;

import dev.handlebarsjava.lookup.PropertyLookup;
import dev.handlebarsjava.test.HandlebarsTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RenderContextTest {

    @Test
    void siblingFramesDoNotLeakDataOrBlockParams() {
        try (var session = Handlebars.builder().build().newSession()) {
            var context = (RenderContext) session;
            var root = new Object();
            var first = new Object();
            var second = new Object();
            context.pushFrame(root);
            context.setData("inherited", "parent");
            context.setBlockParam("alias", "parent");
            context.pushFrame(first);
            context.setData("inherited", "child");
            context.setData("local", "first");
            context.setBlockParam("alias", null);
            context.setBlockParam("localAlias", first);
            assertThat(context.blockParam("alias")).isNull();
            assertThat(context.parent(1)).isSameAs(root);

            context.popFrame();
            assertThat(context.peekFrame()).isSameAs(root);
            assertThat(context.data("inherited")).isEqualTo("parent");
            assertThat(context.blockParam("alias")).isEqualTo("parent");

            context.pushFrame(second);
            assertThat(context.peekFrame()).isSameAs(second);
            assertThat(context.parent(1)).isSameAs(root);
            assertThat(context.parent(2)).isNull();
            assertThat(context.data()).isEmpty();
            assertThat(context.data("inherited")).isEqualTo("parent");
            assertThat(context.data("local")).isNull();
            assertThat(context.blockParam("alias")).isEqualTo("parent");
            assertThat(context.blockParam("localAlias")).isNull();
            assertThatThrownBy(() -> context.data(0, "local", PropertyLookup.STRICT))
                    .isInstanceOf(IllegalArgumentException.class);
            context.setData("inherited", null);
            assertThat(context.data()).containsEntry("inherited", null);
            assertThat(context.data("inherited")).isEqualTo("parent");
        }
    }

    @Test
    void dataSnapshotsRemainDetachedAfterFramesArePopped() {
        try (var session =
                Handlebars.builder().withData("global", "root").build().newSession()) {
            var context = (RenderContext) session;
            context.pushFrame("root");
            context.pushFrame("first");
            context.setData("value", "first");
            var snapshot = context.data();
            assertThat(snapshot).containsExactlyEntriesOf(Map.of("value", "first"));
            snapshot.put("external", true);
            assertThat(context.data("external")).isNull();
            context.popFrame();

            context.pushFrame("second");
            context.setData("value", "second");
            assertThat(context.data()).containsExactlyEntriesOf(Map.of("value", "second"));
            context.popFrame();

            assertThat(snapshot).containsExactlyInAnyOrderEntriesOf(Map.of("value", "first", "external", true));
            assertThat(context.data()).containsEntry("global", "root");
        }
    }

    @Test
    void grownFrameStorageIsClearedBeforeReuse() {
        try (var session = Handlebars.builder().build().newSession()) {
            var context = (RenderContext) session;
            context.pushFrame("root");
            context.pushFrame("first");
            for (int i = 0; i < 25; i++) {
                context.setData("data" + i, i);
                context.setBlockParam("param" + i, i);
            }
            assertThat(context.data()).hasSize(25);
            assertThat(context.data("data24")).isEqualTo(24);
            assertThat(context.blockParam("param24")).isEqualTo(24);
            context.popFrame();

            context.pushFrame("second");
            var emptySnapshot = context.data();
            assertThat(emptySnapshot).isEmpty();
            assertThatThrownBy(() -> emptySnapshot.put("unexpected", true))
                    .isInstanceOf(UnsupportedOperationException.class);
            for (int i = 0; i < 25; i++) {
                assertThat(context.data("data" + i)).isNull();
                assertThat(context.blockParam("param" + i)).isNull();
            }
            context.setData("new", "value");
            context.setBlockParam("new", "alias");
            assertThat(context.data()).containsExactlyEntriesOf(Map.of("new", "value"));
            assertThat(context.blockParam("new")).isEqualTo("alias");
            assertThat(emptySnapshot).isEmpty();
        }
    }

    @Test
    void rootFramesRestoreGlobalsAndRootAfterPop() {
        try (var session =
                Handlebars.builder().withData("global", "configured").build().newSession()) {
            var context = (RenderContext) session;
            var first = new Object();
            var second = new Object();
            context.pushFrame(first);
            assertThat(context.data("root")).isSameAs(first);
            context.setData("global", "changed");
            context.setData("temporary", first);
            context.setBlockParam("temporary", first);
            context.popFrame();
            assertThat(context.peekFrame()).isNull();
            assertThat(context.data()).isEmpty();
            assertThat(context.blockParam("temporary")).isNull();
            context.popFrame();

            context.pushFrame(second);
            assertThat(context.data("root")).isSameAs(second);
            assertThat(context.data("global")).isEqualTo("configured");
            assertThat(context.data("temporary")).isNull();
            assertThat(context.blockParam("temporary")).isNull();
            assertThat(context.parent(1)).isNull();
        }
    }

    @Test
    void failedBlocksRestoreParentBeforeAnotherBlockRuns() {
        try (var session = Handlebars.builder().build().newSession()) {
            var context = (RenderContext) session;
            context.pushFrame("root");
            var failure = new IllegalStateException("failed block");
            var failing = TemplateBlock.create(
                    session,
                    "",
                    (engine, model) -> {
                        assertThat(context.data("temporary")).isEqualTo("first");
                        assertThat(context.blockParam("alias")).isEqualTo("first");
                        throw failure;
                    },
                    new String[] {"alias"});
            assertThatThrownBy(() -> failing.accept("first", new BlockScope(Map.of("temporary", "first"), "first")))
                    .isSameAs(failure);
            assertThat(context.peekFrame()).isEqualTo("root");
            assertThat(context.data("temporary")).isNull();
            assertThat(context.blockParam("alias")).isNull();

            var sibling = TemplateBlock.create(
                    session,
                    "",
                    (engine, model) -> {
                        assertThat(context.parent(1)).isEqualTo("root");
                        assertThat(context.data()).isEmpty();
                        assertThat(context.data("temporary")).isNull();
                        assertThat(context.blockParam("alias")).isNull();
                    },
                    null);
            sibling.accept("second");
            assertThat(context.peekFrame()).isEqualTo("root");
        }
    }

    @HandlebarsTest
    void helperDataStaysLocalToEachItemAndSnapshotsStayStable() {
        var snapshots = new ArrayList<Map<String, Object>>();
        expectTemplate("{{#each items as |item index|}}{{visit}}/{{index}}/{{@index}}/{{@root.title}};"
                        + "{{/each}}{{@temporary}}")
                .withInput(mapOf("title", "root", "items", List.of("first", "second")))
                .withData("inherited", "global")
                .withHelper("visit", options -> {
                    snapshots.add(options.data());
                    assertThat(options.<String>data("inherited")).isEqualTo("global");
                    var previous = options.data("temporary", "clean");
                    options.setData("temporary", options.context);
                    return previous;
                })
                .rendersTo("clean/0/0/root;clean/1/1/root;");
        assertThat(snapshots)
                .containsExactly(
                        Map.of("index", 0, "index_1", 1, "key", 0, "first", true, "last", false),
                        Map.of("index", 1, "index_1", 2, "key", 1, "first", false, "last", true));
    }

    @HandlebarsTest
    void nestedLoopsRestoreDataAndAliasesAfterEachInnerLoop() {
        expectTemplate("{{#each groups as |group groupIndex|}}{{#each group.items as |item itemIndex|}}"
                        + "{{groupIndex}}.{{itemIndex}}={{item}}:{{../name}}:{{@../index}}:{{@root.title}};"
                        + "{{/each}}[{{groupIndex}}/{{@index}}]{{/each}}")
                .withInput(mapOf(
                        "title",
                        "root",
                        "groups",
                        List.of(
                                mapOf("name", "first", "items", List.of("a", "b")),
                                mapOf("name", "second", "items", List.of("c")))))
                .rendersTo("0.0=a:first:0:root;0.1=b:first:0:root;[0/0]1.0=c:second:1:root;[1/1]");
    }
}
