/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
/**
 * Core Handlebars API, helper contracts, AST, output buffers, and property lookup abstractions.
 */
module dev.handlebarsjava.api {
    requires transitive org.jspecify;

    exports dev.handlebarsjava;
    exports dev.handlebarsjava.ast;
    exports dev.handlebarsjava.helper;
    exports dev.handlebarsjava.helper.i18n;
    exports dev.handlebarsjava.buffer;
    exports dev.handlebarsjava.lookup;
}
