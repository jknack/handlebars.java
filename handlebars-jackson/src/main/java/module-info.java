/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
/** Jackson 3 integration providing JSON template helpers. */
module dev.handlebarsjava.jackson {
    requires transitive dev.handlebarsjava.api;
    // ObjectMapper is part of the public API; databind already re-exports jackson-core.
    requires transitive tools.jackson.databind;

    exports dev.handlebarsjava.jackson;
}
