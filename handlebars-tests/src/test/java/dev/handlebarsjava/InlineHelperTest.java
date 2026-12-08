/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import static dev.handlebarsjava.test.HandlebarsAssertions.expectTemplate;

import dev.handlebarsjava.test.HandlebarsTest;
import java.util.Map;

public class InlineHelperTest {
    public class User {
        private String name;
        private String lang;
        private boolean active;
        private String defaultText;

        // Default constructor is great for frameworks
        public User() {
            this.active = true; // Default to true
        }

        // Convenience constructor for tests
        public User(String name, String lang) {
            this.name = name;
            this.lang = lang;
            this.active = true;
        }

        // --- Standard Getters & Setters ---

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getLang() {
            return lang;
        }

        public void setLang(String lang) {
            this.lang = lang;
        }

        public boolean isActive() {
            return active;
        }

        public void setActive(boolean active) {
            this.active = active;
        }

        public String getDefaultText() {
            return defaultText;
        }

        public void setDefaultText(String defaultText) {
            this.defaultText = defaultText;
        }
    }

    @HandlebarsTest
    public void testComplexInlineHelperExecution() {
        var user = new User("Han Solo", "es");
        user.setDefaultText("Hello");
        Map<String, Object> model = Map.of("user", user);

        expectTemplate("{{translate 'greeting' locale='es' fallback=user.defaultText}}, {{uppercase user.name}}!")
                .withInput(model)
                .withHelper("uppercase", (args) -> {
                    return args.argument(0, "").toUpperCase();
                })
                .withHelper("translate", (args) -> {
                    var key = args.argument(0);
                    var locale = args.hash("locale");
                    var fallback = args.hash("fallback");

                    if ("greeting".equals(key) && "es".equals(locale)) {
                        return "Hola";
                    }
                    return fallback;
                })
                .rendersTo("Hola, HAN SOLO!");
    }
}
