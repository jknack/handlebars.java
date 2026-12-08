/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
/**
 * Handlebars template lexer, parser, opcode representation, error reporting, and template policies.
 */
module dev.handlebarsjava.parser {
    requires transitive dev.handlebarsjava.ast;
    requires transitive dev.handlebarsjava.api;
    requires org.antlr.antlr4.runtime;
    requires transitive org.jspecify;

    exports dev.handlebarsjava.parser;
}
