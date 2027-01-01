/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.asset;

import java.util.Map;

/** Converts JSON into standard Java maps, lists, and scalar values. */
@FunctionalInterface
public interface JsonDecoder {
    /**
     * Decodes a JSON object.
     * @param json the JSON text
     * @return the decoded object
     * @throws Exception if decoding fails
     */
    Map<String, ?> decode(String json) throws Exception;
}
