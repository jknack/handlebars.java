/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

/**
 * An opening, closing or branch tag including its delimiters.
 *
 * @param span source span covering the tag and its delimiters
 * @param whitespace whitespace control markers on the tag
 */
public record Tag(SourceSpan span, WhitespaceControl whitespace) {}
