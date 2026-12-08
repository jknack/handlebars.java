/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.buffer;

import java.nio.ByteBuffer;

interface OutputBufferAppender {
    void append(ByteBuffer source);

    void append(CharSequence source, int start, int end);
}
