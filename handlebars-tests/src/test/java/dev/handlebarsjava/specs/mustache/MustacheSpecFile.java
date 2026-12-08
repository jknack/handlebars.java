/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.specs.mustache;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

public record MustacheSpecFile(
        @JsonProperty("overview") String overview,
        @JsonProperty("tests") List<MustacheTestCase> tests) {}

record MustacheTestCase(
        @JsonProperty("name") String name,
        @JsonProperty("desc") String desc,
        @JsonProperty("data") Object data,
        @JsonProperty("template") String template,
        @JsonProperty("partials") Map<String, String> partials,
        @JsonProperty("expected") String expected) {}
