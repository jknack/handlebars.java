/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
/** Precompilation helper and JavaScript engine integrations for Handlebars templates. */
module dev.handlebarsjava.precompile {
    requires transitive dev.handlebarsjava.api;
    requires transitive dev.handlebarsjava.runtime;
    requires transitive org.jspecify;
    // Only RhinoPrecompiler needs Rhino; other JsPrecompiler implementations don't.
    requires static org.mozilla.rhino;

    exports dev.handlebarsjava.precompile;
}
