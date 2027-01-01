/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.asset;

import java.util.Map;

/** JSON map decoder compatible with Jackson and Gson method references. */
@FunctionalInterface
public interface JsonMapDecoder {
    /**
     * Decodes a JSON object into a map with string keys.
     * @param json the JSON text
     * @param type the requested map class
     * @return the decoded object
     * @throws Exception if decoding fails
     */
    @SuppressWarnings("rawtypes")
    Map<?, ?> decode(String json, Class<Map> type) throws Exception;
}
