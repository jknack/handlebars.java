/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.ast;

/**
 * Whether a tag carries {@code ~} on its left and/or right side.
 *
 * @param left {@code true} if whitespace trimming ({@code ~}) is present on the left delimiter
 * @param right {@code true} if whitespace trimming ({@code ~}) is present on the right delimiter
 */
public record WhitespaceControl(boolean left, boolean right) {
    /** Whitespace control with neither left nor right trimming enabled. */
    public static final WhitespaceControl NONE = new WhitespaceControl(false, false);
}
