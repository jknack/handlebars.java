/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.Handlebars.Utils.mapOf;
import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.handlebarsjava.test.HandlebarsTest;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FeatureTest {
    @HandlebarsTest
    public void testHtmlEscaping() {
        expectTemplate("Escaped: {{content}} | Unescaped: {{{content}}}")
                .withInput(Map.of("content", "<script>alert('xss')</script>"))
                .rendersTo("Escaped: &lt;script&gt;alert(&#x27;xss&#x27;)&lt;/script&gt; | Unescaped:"
                        + " <script>alert('xss')</script>");
    }

    @HandlebarsTest
    public void testWhitespaceControl() {
        expectTemplate("<div>  \n  {{~message~}}  \n  </div>")
                .withInput(Map.of("message", "Hello"))
                .rendersTo("<div>Hello</div>");
    }

    @HandlebarsTest
    public void testNestedPathResolution() throws Exception {
        expectTemplate("User: {{data.user.profile.name}}, Status: {{data.active}}")
                .withInput(Map.of("data", Map.of("user", Map.of("profile", Map.of("name", "Obi-Wan")), "active", true)))
                .rendersTo("User: Obi-Wan, Status: true");
    }

    @HandlebarsTest
    public void testMissingVariablesSilentlyFail() throws Exception {
        expectTemplate("Before{{missing.path}}After")
                .withInput(Map.of("exists", "Yes"))
                .rendersTo("BeforeAfter");
    }

    @HandlebarsTest
    public void testHelperWithMixedArguments() throws Exception {
        // A complex helper using static positional, dynamic positional, static hash, and dynamic hash
        expectTemplate("{{format 'Currency' amount currency='USD' precision=config.decimals}}")
                .withHelper("format", (options) -> {
                    assertEquals(1250.5, ((Map<?, ?>) options.context).get("amount"));
                    var type = options.argument(0); // 'Currency'
                    double amount = options.argument(1);
                    var currency = options.hash("currency"); // 'USD'
                    int precision = options.hash("precision");

                    if ("Currency".equals(type)) {
                        return String.format("%s %." + precision + "f", currency, amount);
                    }
                    return "Unknown";
                })
                .withInput(Map.of("amount", 1250.5, "config", Map.of("decimals", 2)))
                .rendersTo("USD 1250.50");
    }

    @HandlebarsTest
    public void testLiteralOnlyHelperOptimization() throws Exception {
        expectTemplate("Label: {{translate 'greeting' lang='fr'}}")
                .withHelper("translate", (options) -> {
                    var key = options.argument(0);
                    var lang = options.hash("lang");
                    if ("greeting".equals(key) && "fr".equals(lang)) return "Bonjour";
                    return key;
                })
                .rendersTo("Label: Bonjour");
    }

    @HandlebarsTest
    void testCustomBlockHelpersWithCapture() {
        var template = """
        {{#checkRole "ADMIN"}}
          {{#times 3}}
          <p>Admin Alert for {{name}}!</p>
          {{/times}}
        {{else}}
          <p>Access Denied</p>
        {{/checkRole}}
        """;
        Map<String, Helper> helpers = Map.of(
                "times",
                (options) -> {
                    int count = options.argument(0);

                    var output = RenderSequence.builder();
                    for (int i = 0; i < count; i++) {
                        output.append(options.fn());
                    }
                    return output.build();
                },
                "checkRole",
                (Options options) -> {
                    var requiredRole = ((Map) options.context).get("role");
                    var userRole = options.argument(0);

                    return requiredRole.equals(userRole) ? options.fn() : options.inverse();
                });
        expectTemplate(template)
                .withHelpers(helpers)
                .withInput(Map.of("name", "Stembars", "role", "ADMIN"))
                .rendersTo("""
              <p>Admin Alert for Stembars!</p>
              <p>Admin Alert for Stembars!</p>
              <p>Admin Alert for Stembars!</p>
            """);

        expectTemplate(template)
                .withHelpers(helpers)
                .withInput(Map.of("name", "Alex", "role", "GUEST"))
                .rendersTo("  <p>Access Denied</p>\n");
    }

    @HandlebarsTest
    void testCustomBlockHelperHashArgumentsAndLocalVariables() {
        expectTemplate("""
            {{#themeConfig theme="dark"}}
            <div class="{{@currentTheme}}">
              <p>Welcome, {{name}}!</p>
            </div>
            {{/themeConfig}}
            """)
                .withHelper("themeConfig", (options) -> {
                    // Fetch the hash argument: theme="dark"
                    var theme = options.hash("theme");

                    options.setData("currentTheme", theme);

                    return options.fn();
                })
                .withInput(Map.of("name", "Stembars"))
                .rendersTo("""
            <div class="dark">
              <p>Welcome, Stembars!</p>
            </div>
            """);
    }

    @HandlebarsTest
    void testCustomBlockHelperContextShifting() {
        expectTemplate("""
            Parent Name: {{name}}
            {{#withMockUser}}
            Mocked Name: {{name}}
            Mocked Level: {{level}}
            {{/withMockUser}}
            Parent Name Again: {{name}}
            """)
                .withInput(Map.of("name", "stembars"))
                .withHelper("withMockUser", (options) -> {
                    // Create a completely new model scope
                    Map<String, Object> mockUser = Map.of("name", "System Admin", "level", 99);

                    return options.fn(mockUser);
                })
                .rendersTo("""
            Parent Name: stembars
            Mocked Name: System Admin
            Mocked Level: 99
            Parent Name Again: stembars
            """);
    }

    @HandlebarsTest
    void testUnregisteredBlockHelperFallback() {
        expectTemplate("""
            <h1>Hello</h1>
            {{#someUnknownHelper}}
            <p>I should still be rendered!</p>
            {{/someUnknownHelper}}
            """).rendersTo("""
            <h1>Hello</h1>
            """);
    }

    @HandlebarsTest
    void keepBlockScope() {
        expectTemplate("""
            {{#items}}{{@index}}:{{this}} {{/items}}\
            """).withInput(Map.of("items", List.of("a", "b", "c"))).rendersTo("0:a 1:b 2:c ");

        expectTemplate("""
            {{#list items}}{{this}} {{/list}}\
            """)
                .withInput(Map.of("items", List.of("a", "b", "c")))
                .withHelper("list", (options) -> {
                    var it = Handlebars.Utils.asIterator(options.argument(0));
                    var buffer = new StringBuilder();
                    while (it.hasNext()) {
                        var item = it.next();
                        buffer.append(options.fn(item));
                    }
                    return buffer;
                })
                .rendersTo("a b c ");
    }

    public record LeagueModel(String league, List<Team> teams) {}

    public record Team(String teamName, List<Player> players) {}

    public record Player(String name) {}

    public record User(String name, String role) {}

    @HandlebarsTest
    void testNestedLoopsWithDepthLookupsOnJavaBean() {
        // block param are not resolved, bc `team` don't exist on parent context
        expectTemplate("""
            {{@model dev.handlebarsjava.FeatureTest$LeagueModel}}
            {{#each teams as |team|}}
            Team: {{team.teamName}}
              {{#each team.players as |player|}}
              - Player: {{player.name}} | Team: {{../team.teamName}} | League: {{../../league}}
              {{/each}}
            {{/each}}\
            """)
                .withInput(new LeagueModel(
                        "Champions League",
                        List.of(
                                new Team("Red FC", List.of(new Player("Alice"), new Player("Bob"))),
                                new Team("Blue United", List.of(new Player("Charlie"))))))
                .rendersTo("""
            Team: Red FC
              - Player: Alice | Team:  | League: Champions League
              - Player: Bob | Team:  | League: Champions League
            Team: Blue United
              - Player: Charlie | Team:  | League: Champions League
            """);

        expectTemplate("""
            {{@model dev.handlebarsjava.FeatureTest$LeagueModel}}
            {{#each teams}}
            Team: {{teamName}}
              {{#each players}}
              - Player: {{name}} | Team: {{../teamName}} | League: {{../../league}}
              {{/each}}
            {{/each}}\
            """)
                .withInput(new LeagueModel(
                        "Champions League",
                        List.of(
                                new Team("Red FC", List.of(new Player("Alice"), new Player("Bob"))),
                                new Team("Blue United", List.of(new Player("Charlie"))))))
                .rendersTo("""
            Team: Red FC
              - Player: Alice | Team: Red FC | League: Champions League
              - Player: Bob | Team: Red FC | League: Champions League
            Team: Blue United
              - Player: Charlie | Team: Blue United | League: Champions League
            """);
    }

    @HandlebarsTest
    void testNestedLoopsWithDepthLookupsOnMap() {
        // block param are not resolved, bc `team` don't exist on parent context
        expectTemplate("""
            {{#each teams as |team|}}
            Team: {{team.teamName}}
              {{#each team.players as |player|}}
              - Player: {{player.name}} | Team: {{../team.teamName}} | League: {{../../league}}
              {{/each}}
            {{/each}}\
            """)
                .withInput(Map.of(
                        "league",
                        "Champions League",
                        "teams",
                        List.of(
                                new Team("Red FC", List.of(new Player("Alice"), new Player("Bob"))),
                                new Team("Blue United", List.of(new Player("Charlie"))))))
                .rendersTo("""
            Team: Red FC
              - Player: Alice | Team:  | League: Champions League
              - Player: Bob | Team:  | League: Champions League
            Team: Blue United
              - Player: Charlie | Team:  | League: Champions League
            """);
    }

    @HandlebarsTest
    void testEachBlockWithParametersAndPrivateVariables() {
        expectTemplate("""
            {{#each users as |user idx|}}
            [{{idx}}] {{@index}} - {{user.name}} ({{user.role}}) | First: {{@first}}, Last: {{@last}}
            {{else}}
            No users found.
            {{/each}}\
            """)
                .withInput(Map.of(
                        "users",
                        List.of(new User("Alice", "Admin"), new User("Bob", "Editor"), new User("Charlie", "Viewer"))))
                .rendersTo("""
            [0] 0 - Alice (Admin) | First: true, Last: false
            [1] 1 - Bob (Editor) | First: false, Last: false
            [2] 2 - Charlie (Viewer) | First: false, Last: true
            """);
    }

    @HandlebarsTest
    void testEachBlockElseBranch() {
        expectTemplate("{{#each users}}{{name}}{{else}}No users found.{{/each}}")
                .withInput(Map.of("users", List.of()))
                .rendersTo("No users found.");
    }

    @HandlebarsTest
    void testMapIterationWithKeys() {
        Map<String, Object> model = Map.of(
                "configs",
                mapOf(
                        "timeout", 5000,
                        "retries", 3,
                        "debug", true));

        expectTemplate("""
            {{#each configs}}
            {{@key}} = {{this}}
            {{/each}}\
            """).withInput(model).rendersTo("""
            timeout = 5000
            retries = 3
            debug = true
            """);
    }

    @HandlebarsTest
    void testImplicitThisWithPrimitives() {
        Map<String, Object> model = Map.of("fruits", List.of("Apple", "Banana", "Cherry"));

        // {{.}} and {{this}} should both resolve to the current string
        expectTemplate("{{#each fruits}}{{@index}}: {{.}} (or {{this}})\n{{/each}}")
                .withInput(model)
                .rendersTo("""
            0: Apple (or Apple)
            1: Banana (or Banana)
            2: Cherry (or Cherry)
            """);
    }

    @HandlebarsTest
    void testEachBlockWithNullIterable() {
        expectTemplate("{{#each users}}{{name}}{{else}}Safely caught null.{{/each}}")
                .withInput(mapOf("users", null))
                .rendersTo("Safely caught null.");
    }

    @HandlebarsTest
    void testNativeArrayIteration() {
        Map<String, Object> model = Map.of("matrix", new int[] {10, 20, 30});

        expectTemplate("{{#each matrix}}val: {{this}} {{/each}}")
                .withInput(model)
                .rendersTo("val: 10 val: 20 val: 30 ");
    }

    @HandlebarsTest
    void testIfBlockEdgeCasesWithDynamicMap() {
        // No @model directive -> Forces MapMode and Reflection
        var template = """
        Active: {{#if active}}YES{{else}}NO{{/if}}
        Suspended: {{#if suspended}}YES{{else}}NO{{/if}}
        Message: {{#if message}}YES{{else}}NO{{/if}}
        Tasks: {{#if tasks}}YES{{else}}NO{{/if}}
        Flags: {{#if flags}}YES{{else}}NO{{/if}}
        Config: {{#if config}}YES{{else}}NO{{/if}}
        Missing: {{#if missingProp}}YES{{else}}NO{{/if}}\
        """;
        expectTemplate(template)
                .withInput(Map.of(
                        "active",
                        true,
                        "suspended",
                        Boolean.TRUE,
                        "message",
                        "Hello World",
                        "tasks",
                        List.of("Task 1"),
                        "flags",
                        Map.of("debug", "true"),
                        "config",
                        new Object()
                        // "missingProp" is intentionally omitted to test null/undefined
                        ))
                .rendersTo("""
            Active: YES
            Suspended: YES
            Message: YES
            Tasks: YES
            Flags: YES
            Config: YES
            Missing: NO\
            """);

        // 2. Test FALSY Values (The Edge Cases)
        Map<String, Object> falsyModel = new HashMap<>();
        falsyModel.put("active", false);
        falsyModel.put("suspended", Boolean.FALSE);
        falsyModel.put("message", ""); // Falsy: Empty String
        falsyModel.put("tasks", Collections.emptyList()); // Falsy: Empty List
        falsyModel.put("flags", Collections.emptyMap()); // Falsy: Empty Map
        falsyModel.put("config", null); // Falsy: Null
        expectTemplate(template).withInput(falsyModel).rendersTo("""
            Active: NO
            Suspended: NO
            Message: NO
            Tasks: NO
            Flags: NO
            Config: NO
            Missing: NO\
            """);
    }

    // ========================================================================
    // TEST SUITE B: STATIC RECORD MODE (Hyper-Optimized Pipeline)
    // ========================================================================
    public static class AppState {
        public AppState(
                boolean active,
                Boolean suspended,
                String message,
                List<String> tasks,
                Map<String, String> flags,
                Object config) {
            this.active = active;
            this.suspended = suspended;
            this.message = message;
            this.tasks = tasks;
            this.flags = flags;
            this.config = config;
        }

        boolean active;
        Boolean suspended;
        String message;
        List<String> tasks;
        Map<String, String> flags;
        Object config;

        public boolean isActive() {
            return active;
        }

        public Boolean getSuspended() {
            return suspended;
        }

        public String getMessage() {
            return message;
        }

        public List<String> getTasks() {
            return tasks;
        }

        public Map<String, String> getFlags() {
            return flags;
        }

        public Object getConfig() {
            return config;
        }
    }

    @HandlebarsTest
    void testIfBlockEdgeCasesWithStaticJavaBean() {
        // The @model directive activates the Static Compilation Pipeline
        var template = """
        {{@model dev.handlebarsjava.FeatureTest$AppState}}
        Active: {{#if active}}YES{{else}}NO{{/if}}
        Suspended: {{#if suspended}}YES{{else}}NO{{/if}}
        Message: {{#if message}}YES{{else}}NO{{/if}}
        Tasks: {{#if tasks}}YES{{else}}NO{{/if}}
        Flags: {{#if flags}}YES{{else}}NO{{/if}}
        Config: {{#if config}}YES{{else}}NO{{/if}}\
        """;

        // 1. Test TRUTHY Values
        var truthyModel = new AppState(
                true, Boolean.TRUE, "System Operational", List.of("Boot", "Init"), Map.of("env", "prod"), new Object());

        expectTemplate(template).withInput(truthyModel).rendersTo("""
            Active: YES
            Suspended: YES
            Message: YES
            Tasks: YES
            Flags: YES
            Config: YES\
            """);

        // 2. Test FALSY Values (The Edge Cases)
        var falsyModel = new AppState(
                false,
                Boolean.FALSE,
                "", // Falsy: Empty String
                Collections.emptyList(), // Falsy: Empty List
                Collections.emptyMap(), // Falsy: Empty Map
                null // Falsy: Null
                );

        expectTemplate(template).withInput(falsyModel).rendersTo("""
            Active: NO
            Suspended: NO
            Message: NO
            Tasks: NO
            Flags: NO
            Config: NO\
            """);
    }

    @HandlebarsTest
    void testEscapedVersusRawInterpolation() {
        expectTemplate("""
            Escaped: {{payload}}
            Raw Triple: {{{payload}}}
            Raw Ampersand: {{&payload}}\
            """)
                .withInput(Map.of("payload", "<script>alert('xss');</script>"))
                .rendersTo("""
            Escaped: &lt;script&gt;alert(&#x27;xss&#x27;);&lt;/script&gt;
            Raw Triple: <script>alert('xss');</script>
            Raw Ampersand: <script>alert('xss');</script>\
            """);
    }

    @HandlebarsTest
    void testRawInterpolationWithCustomHelpers() {
        expectTemplate("""
            Escaped Helper: {{highlight keyword}}
            Raw Helper: {{{highlight keyword}}}\
            """)
                .withHelper("highlight", (args) -> "<span class=\"highlight\">" + args.argument(0) + "</span>")
                .withInput(Map.of("keyword", "Stembars"))
                .rendersTo("""
            Escaped Helper: &lt;span class&#x3D;&quot;highlight&quot;&gt;Stembars&lt;/span&gt;
            Raw Helper: <span class="highlight">Stembars</span>\
            """);
    }

    @HandlebarsTest
    void testRawBlocksForFrontendFrameworks() {
        expectTemplate("""
            Backend says: {{backendMessage}}

            {{{{raw}}}}
            <div x-data="{ open: true }">
              <span x-show="open">{{ user.clientSideVariable }}</span>
              {{#each items}}
                Client-side loop rendering...
              {{/each}}
            </div>
            {{{{/raw}}}}

            Done: {{status}}\
            """)
                .withInput(Map.of(
                        "backendMessage", "Hello from Java",
                        "status", "200 OK"))
                .rendersTo("""
            Backend says: Hello from Java


            Done: 200 OK\
            """);

        expectTemplate("""
            Backend says: {{backendMessage}}

            {{{{raw}}}}
            <div x-data="{ open: true }">
              <span x-show="open">{{ user.clientSideVariable }}</span>
              {{#each items}}
                Client-side loop rendering...
              {{/each}}
            </div>
            {{{{/raw}}}}

            Done: {{status}}\
            """)
                .withInput(Map.of(
                        "backendMessage", "Hello from Java",
                        "status", "200 OK"))
                .withHelper("raw", (options) -> options.fn())
                .rendersTo("""
            Backend says: Hello from Java

            <div x-data="{ open: true }">
              <span x-show="open">{{ user.clientSideVariable }}</span>
              {{#each items}}
                Client-side loop rendering...
              {{/each}}
            </div>

            Done: 200 OK\
            """);

        expectTemplate("""
            Backend says: {{backendMessage}}

            {{{{raw}}}}
            <div x-data="{ open: true }">
              <span x-show="open">{{user.clientSideVariable}}</span>
              {{#each items}}
                Client-side loop rendering...
              {{/each}}
            </div>
            {{{{/raw}}}}

            Done: {{status}}\
            """)
                .withInput(Map.of(
                        "backendMessage", "Hello from Java",
                        "status", "200 OK"))
                .withHelper("raw", (options) -> options.fn())
                .rendersTo("""
            Backend says: Hello from Java

            <div x-data="{ open: true }">
              <span x-show="open">{{user.clientSideVariable}}</span>
              {{#each items}}
                Client-side loop rendering...
              {{/each}}
            </div>

            Done: 200 OK\
            """);
    }

    @HandlebarsTest
    void testPartialBlockWithLambdaClosure() {
        expectTemplate("""
            {{#each users}}
            {{#> layout layoutTitle="Employee File"}}
              <p>Name: {{name}}</p>
              <p>Role: {{role}}</p>
            {{/layout}}

            {{/each}}\
            """)
                .withPartial("layout", """
            <div class="card">
              <h2>{{layoutTitle}}</h2>
              <div class="content">
              {{> @partial-block }}
              </div>
            </div>\
            """)
                .withInput(Map.of(
                        "users",
                        List.of(
                                Map.of("name", "Alice", "role", "Engineer"),
                                Map.of("name", "Bob", "role", "Designer"))))
                .rendersTo("""
            <div class="card">
              <h2>Employee File</h2>
              <div class="content">
                <p>Name: Alice</p>
                <p>Role: Engineer</p>
              </div>
            </div>
            <div class="card">
              <h2>Employee File</h2>
              <div class="content">
                <p>Name: Bob</p>
                <p>Role: Designer</p>
              </div>
            </div>
            """);
    }

    @HandlebarsTest
    void testPartialBlockFallback() {
        expectTemplate("{{#> missing_layout}}Fallback Content Generated!{{/missing_layout}}")
                .rendersTo("Fallback Content Generated!");
    }

    @HandlebarsTest
    void testBasicPartialContextInheritance() {
        // The main template calls the partial with no context argument, meaning it inherits 'this'
        expectTemplate("""
            {{#with currentProject}}
              {{> shared/info}}
            {{/with}}\
            """)
                .withInput(Map.of("currentProject", Map.of("name", "Stembars Compiler", "status", "Active")))
                .withPartial("shared/info", "Project: {{name}} | Status: {{status}}")
                .rendersTo("  Project: Stembars Compiler | Status: Active");
    }

    @HandlebarsTest
    void testDynamicPartialContextInheritance() {
        // The main template calls the partial with no context argument, meaning it inherits 'this'
        expectTemplate("""
            {{#with currentProject}}
              {{> (../sharedVar)}}
            {{/with}}\
            """)
                .withPartial("shared/info", "Project: {{name}} | Status: {{status}}")
                .withInput(Map.of(
                        "sharedVar",
                        "shared/info",
                        "currentProject",
                        Map.of("name", "Stembars Compiler", "status", "Active")))
                .rendersTo("  Project: Stembars Compiler | Status: Active");
    }

    @HandlebarsTest
    void testPartialWithExplicitContextShift() {
        // Main template explicitly passes a nested property as the partial's localized scope
        expectTemplate("Active Assignment: {{> shared/projectCard primaryProject}}")
                .withPartial("shared/projectCard", "[{{name}} Max-Status: {{status}}]")
                .withInput(Map.of("primaryProject", Map.of("name", "Stembars", "status", "Deploying")))
                .rendersTo("Active Assignment: [Stembars Max-Status: Deploying]");
    }

    @HandlebarsTest
    void testPartialWithHashArguments() {
        // Hash arguments are exposed as local context variables within the partial's execution scope
        expectTemplate("{{> shared/themedBox value=project.name theme=\"dark\"}}")
                .withPartial("shared/themedBox", "Theme: {{theme}} -> Data: {{value}}")
                .withInput(Map.of("project", Map.of("name", "Jooby Web Framework")))
                .rendersTo("Theme: dark -> Data: Jooby Web Framework");
    }

    public record Developer(String name, Project primaryProject) {}

    public class Project {
        private String name;
        private String status;

        public Project(String name, String status) {
            this.name = name;
            this.status = status;
        }

        public Project(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        public String getStatus() {
            if (status == null) {
                throw new IllegalStateException("No status");
            }
            return status;
        }
    }

    @HandlebarsTest
    void testStaticTypeBindingWithPartialFallbacks() {
        // Main template uses strong type declarations
        expectTemplate("""
            {{@model dev.handlebarsjava.FeatureTest$Developer}}
            {{> shared/devCard}}\
            """)
                .withPartial("shared/devCard", """
            {{@model dev.handlebarsjava.FeatureTest$Developer}}
            Dev: {{name}} (Works on: {{primaryProject.name}}) {{missingField}}\
            """)
                .withInput(new Developer("Edgar", new Project("Stembars Engine", "Beta")))
                .rendersTo("Dev: Edgar (Works on: Stembars Engine) ");
    }

    @HandlebarsTest
    void testRecursivePartialResolution() {
        expectTemplate("{{> node}}")
                .withInput(Map.of(
                        "name",
                        "Root",
                        "children",
                        List.of(
                                Map.of("name", "Child A", "children", List.of()),
                                Map.of(
                                        "name",
                                        "Child B",
                                        "children",
                                        List.of(Map.of("name", "Grandchild B1", "children", List.of()))))))
                .withPartial("node", """
            {{name}}
            {{#if children}}
              <ul>
              {{#each children}}
                <li>{{> node}}</li>
              {{/each}}
              </ul>
            {{/if}}
            """)
                .rendersTo("""
            Root
              <ul>
                <li>Child A
            </li>
                <li>Child B
              <ul>
                <li>Grandchild B1
            </li>
              </ul>
            </li>
              </ul>\

            """);
    }

    @HandlebarsTest
    void testLogicalSubexpressionsInDynamicMode() {
        var template = """
        Test 1: {{#if (and user.active (gt user.score 100))}}Super User{{else}}Normal User{{/if}}
        Test 2: {{#if (not (eq user.role "BANNED"))}}Welcome{{else}}Go Away{{/if}}
        Test 3: {{#if (or (lte user.age 12) (gte user.age 65))}}Discount{{else}}No Discount{{/if}}\
        """;
        expectTemplate(template)
                .withInput(Map.of("user", Map.of("active", true, "score", 500, "role", "ADMIN", "age", 30)))
                .rendersTo("""
            Test 1: Super User
            Test 2: Welcome
            Test 3: No Discount\
            """);

        expectTemplate(template)
                .withInput(Map.of("user", Map.of("active", false, "score", 50, "role", "BANNED", "age", 10)))
                .rendersTo("""
            Test 1: Normal User
            Test 2: Go Away
            Test 3: Discount\
            """);
    }

    @HandlebarsTest
    void testDeeplyNestedSubexpressions() {
        var template = "{{#if (not (or (not a) (not b)))}}Both True{{else}}Not Both True{{/if}}";

        expectTemplate(template).withInput(Map.of("a", true, "b", true)).rendersTo("Both True");

        expectTemplate(template).withInput(Map.of("a", true, "b", false)).rendersTo("Not Both True");

        expectTemplate(template).withInput(Map.of("a", false, "b", false)).rendersTo("Not Both True");
    }

    public record Shopper(int age, boolean member, String status, int points) {}

    @HandlebarsTest
    void testSubexpressionsWithStaticTypes() {
        var template = """
        {{@model dev.handlebarsjava.FeatureTest$Shopper}}
        {{#if (and member (gte points 500))}}
          <p>VIP Access Granted</p>
        {{else}}
          {{#if (not (eq status "BLACKLISTED"))}}
          <p>Standard Access</p>
          {{else}}
          <p>Access Denied</p>
          {{/if}}
        {{/if}}
        """;

        var vip = new Shopper(45, true, "ACTIVE", 600);
        expectTemplate(template).withInput(vip).rendersTo("  <p>VIP Access Granted</p>\n");

        var standard = new Shopper(30, true, "ACTIVE", 100);
        expectTemplate(template).withInput(standard).rendersTo("  <p>Standard Access</p>\n");

        var banned = new Shopper(50, false, "BLACKLISTED", 0);
        expectTemplate(template).withInput(banned).rendersTo("  <p>Access Denied</p>\n");
    }

    @HandlebarsTest
    void testSubexpressionsWithStaticTypesElseChain() {

        var template = """
        {{@model dev.handlebarsjava.FeatureTest$Shopper}}
        {{#if (and member (gte points 500))}}
          <p>VIP Access Granted</p>
        {{else if (not (eq status "BLACKLISTED"))}}
          <p>Standard Access</p>
        {{else}}
          <p>Access Denied</p>
        {{/if}}
        """;

        // VIP Shopper
        var vip = new Shopper(45, true, "ACTIVE", 600);
        expectTemplate(template).withInput(vip).rendersTo("  <p>VIP Access Granted</p>\n");

        // Standard Shopper (Not enough points)
        var standard = new Shopper(30, true, "ACTIVE", 100);
        expectTemplate(template).withInput(standard).rendersTo("  <p>Standard Access</p>\n");

        // Blacklisted Shopper
        var banned = new Shopper(50, false, "BLACKLISTED", 0);
        expectTemplate(template).withInput(banned).rendersTo("  <p>Access Denied</p>\n");
    }

    @HandlebarsTest
    void testUnlessBlockDynamicMap() {
        var template = """
        {{#unless locked}}
        Access Granted!
        {{else}}
        System Locked. Please wait.
        {{/unless}}

        {{#unless missingProperty}}Fallback Triggered{{/unless}}\
        """;

        expectTemplate(template).withInput(Map.of("locked", true)).rendersTo("""
            System Locked. Please wait.

            Fallback Triggered\
            """);

        expectTemplate(template).withInput(Map.of("locked", false)).rendersTo("""
            Access Granted!

            Fallback Triggered\
            """);
    }

    public record SecurityConfig(boolean locked, String overrideCode) {}

    @HandlebarsTest
    void testUnlessBlockStaticJavaBean() {
        var template = """
        {{@model dev.handlebarsjava.FeatureTest$SecurityConfig}}
        {{#unless locked}}
        Access Granted!
        {{else}}
        System Locked. Code required: {{overrideCode}}
        {{/unless}}

        {{#unless missingProperty}}Fallback Triggered{{/unless}}\
        """;

        expectTemplate(template).withInput(new SecurityConfig(true, "ALPHA-99")).rendersTo("""
            System Locked. Code required: ALPHA-99

            Fallback Triggered\
            """);

        expectTemplate(template).withInput(new SecurityConfig(false, "")).rendersTo("""
            Access Granted!

            Fallback Triggered\
            """);
    }

    @HandlebarsTest
    void testWithBlockDynamicMap() {

        expectTemplate("""
            Company: {{companyName}}
            {{#with ceo}}
            CEO: {{name}}
              {{#with contact as |c|}}
              Email: {{c.email}} | Phone: {{phone}} | Boss of: {{../name}} | Co: {{../../companyName}}
              {{/with}}
            {{else}}
            No CEO found.
            {{/with}}

            {{#with missingData}}Should not print{{else}}Missing Data Handled{{/with}}\
            """)
                .withInput(Map.of(
                        "companyName",
                        "TechCorp",
                        "ceo",
                        Map.of("name", "Alice", "contact", Map.of("email", "alice@tech.corp", "phone", "555-0199"))))
                .rendersTo("""
            Company: TechCorp
            CEO: Alice
              Email: alice@tech.corp | Phone: 555-0199 | Boss of: Alice | Co: TechCorp

            Missing Data Handled\
            """);
    }

    public record CompanyModel(String companyName, Employee ceo) {}

    public record Employee(String name, Contact contact, Employee manager) {}

    public record Contact(String email, String phone) {}

    @HandlebarsTest
    void testWithBlockStaticJavaBean() {
        expectTemplate("""
            {{@model dev.handlebarsjava.FeatureTest$CompanyModel}}
            Company: {{companyName}}
            {{#with ceo}}
            CEO: {{name}}
              {{#with contact as |c|}}
              Email: {{c.email}} | Phone: {{phone}} | Boss of: {{../name}} | Co: {{../../companyName}}
              {{/with}}
            {{else}}
            No CEO found.
            {{/with}}

            {{#with ceo.manager}}Should not print{{else}}No Manager Found{{/with}}\
            """)
                .withInput(new CompanyModel(
                        "StaticCorp",
                        new Employee(
                                "Bob",
                                new Contact("bob@static.corp", "555-0200"),
                                null // CEO has no manager, triggering the else block
                                )))
                .rendersTo("""
            Company: StaticCorp
            CEO: Bob
              Email: bob@static.corp | Phone: 555-0200 | Boss of: Bob | Co: StaticCorp

            No Manager Found\
            """);
    }

    @HandlebarsTest
    void testBlockAndPartialInheritance() {
        var template = """
            {{! 1. Child defines the overrides }}
            {{~#partial "title"}}Stembars V1 Released!{{/partial~}}
            {{~#partial "content"~}}
              <p>Template inheritance is working perfectly.</p>
            {{~/partial~}}
            {{! 2. The Base Layout executes }}
            <html>
              <head>
                <title>{{#block "title"}}Default Title{{/block}}</title>
              </head>
              <body>
                <header>
                  {{#block "header"}}<h2>Default Header</h2>{{/block}}
                </header>
                <main>
                  {{#block "content"}}Default Content{{/block}}
                </main>
              </body>
            </html>
            """;

        expectTemplate(template)
                .withHelper("partial", (options) -> {
                    var blockName = options.argument(0);

                    // Materialize within the active scope before saving output for the layout.
                    options.setData(
                            "@layout_block_" + blockName,
                            RenderSequence.builder().append(options.fn()).build());
                    return null;
                })
                .withHelper("block", new Helper() {
                    @Override
                    public Object apply(Options options) throws Exception {
                        var blockName = options.argument(0);

                        // Read from the frame stack.
                        // (Context will naturally search up the stack if nested in an #if or #with)
                        RenderSequence injectedPartial = options.data("@layout_block_" + blockName);

                        if (injectedPartial != null) {
                            return injectedPartial;
                        } else {
                            // Fallback to layout's default content
                            return options.fn();
                        }
                    }
                })
                .rendersTo("""
                    <html>
                      <head>
                        <title>Stembars V1 Released!</title>
                      </head>
                      <body>
                        <header>
                          <h2>Default Header</h2>
                        </header>
                        <main>
                          <p>Template inheritance is working perfectly.</p>
                        </main>
                      </body>
                    </html>
                    """);
    }
}
