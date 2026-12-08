/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
/**
 * Runtime Handlebars template loader, cache, lambda contracts, and interpreter environment.
 */
module dev.handlebarsjava.runtime {
    requires transitive dev.handlebarsjava.api;
    requires transitive dev.handlebarsjava.parser;
    requires transitive org.jspecify;

    exports dev.handlebarsjava.runtime;
}
