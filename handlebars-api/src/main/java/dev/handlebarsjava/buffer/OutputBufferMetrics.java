/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.buffer;

/** Storage metrics used by buffer factories and composite buffers. */
interface OutputBufferMetrics {
    int byteLength();

    int capacity();
}
