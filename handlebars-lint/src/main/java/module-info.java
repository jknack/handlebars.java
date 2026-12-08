/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
/** Static analysis linter and built-in rules for Handlebars templates. */
module dev.handlebarsjava.lint {
    requires transitive dev.handlebarsjava.parser;
    requires transitive org.jspecify;

    exports dev.handlebarsjava.lint;
}
