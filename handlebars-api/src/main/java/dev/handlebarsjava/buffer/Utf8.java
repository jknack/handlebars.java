/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.buffer;

import java.nio.ByteBuffer;

final class Utf8 {
    private Utf8() {}

    static int requiredCapacity(int current, int additional) {
        long capacity = (long) current + additional;
        if (capacity > Integer.MAX_VALUE) {
            throw new OutOfMemoryError("UTF-8 output is too large");
        }
        return (int) capacity;
    }

    static int encodedLength(char value) {
        if (value < 0x80 || Character.isSurrogate(value)) return 1;
        return value < 0x800 ? 2 : 3;
    }

    static int encodedLength(CharSequence value) {
        return encodedLength(value, 0, value.length());
    }

    static int encodedLength(CharSequence value, int start, int end) {
        long length = 0;
        for (int i = start; i < end; i++) {
            char c = value.charAt(i);
            if (c < 0x80) {
                length++;
            } else if (c < 0x800) {
                length += 2;
            } else if (Character.isHighSurrogate(c) && i + 1 < end && Character.isLowSurrogate(value.charAt(i + 1))) {
                length += 4;
                i++;
            } else if (Character.isSurrogate(c)) {
                length++;
            } else {
                length += 3;
            }
            if (length > Integer.MAX_VALUE) {
                throw new OutOfMemoryError("UTF-8 output is too large");
            }
        }
        return (int) length;
    }

    static int encode(CharSequence value, byte[] destination, int offset) {
        return encode(value, 0, value.length(), destination, offset);
    }

    static int encode(CharSequence value, int start, int end, byte[] destination, int offset) {
        int outputStart = offset;
        for (int i = start; i < end; i++) {
            char c = value.charAt(i);
            if (c < 0x80) {
                destination[offset++] = (byte) c;
            } else if (c < 0x800) {
                destination[offset++] = (byte) (0xc0 | (c >>> 6));
                destination[offset++] = (byte) (0x80 | (c & 0x3f));
            } else if (Character.isHighSurrogate(c) && i + 1 < end && Character.isLowSurrogate(value.charAt(i + 1))) {
                int codePoint = Character.toCodePoint(c, value.charAt(++i));
                destination[offset++] = (byte) (0xf0 | (codePoint >>> 18));
                destination[offset++] = (byte) (0x80 | ((codePoint >>> 12) & 0x3f));
                destination[offset++] = (byte) (0x80 | ((codePoint >>> 6) & 0x3f));
                destination[offset++] = (byte) (0x80 | (codePoint & 0x3f));
            } else if (Character.isSurrogate(c)) {
                destination[offset++] = (byte) '?';
            } else {
                destination[offset++] = (byte) (0xe0 | (c >>> 12));
                destination[offset++] = (byte) (0x80 | ((c >>> 6) & 0x3f));
                destination[offset++] = (byte) (0x80 | (c & 0x3f));
            }
        }
        return offset - outputStart;
    }

    static void encode(CharSequence value, ByteBuffer destination) {
        encode(value, 0, value.length(), destination);
    }

    static void encode(CharSequence value, int start, int end, ByteBuffer destination) {
        for (int i = start; i < end; i++) {
            char c = value.charAt(i);
            if (c < 0x80) {
                destination.put((byte) c);
            } else if (c < 0x800) {
                destination.put((byte) (0xc0 | (c >>> 6)));
                destination.put((byte) (0x80 | (c & 0x3f)));
            } else if (Character.isHighSurrogate(c) && i + 1 < end && Character.isLowSurrogate(value.charAt(i + 1))) {
                int codePoint = Character.toCodePoint(c, value.charAt(++i));
                destination.put((byte) (0xf0 | (codePoint >>> 18)));
                destination.put((byte) (0x80 | ((codePoint >>> 12) & 0x3f)));
                destination.put((byte) (0x80 | ((codePoint >>> 6) & 0x3f)));
                destination.put((byte) (0x80 | (codePoint & 0x3f)));
            } else if (Character.isSurrogate(c)) {
                destination.put((byte) '?');
            } else {
                destination.put((byte) (0xe0 | (c >>> 12)));
                destination.put((byte) (0x80 | ((c >>> 6) & 0x3f)));
                destination.put((byte) (0x80 | (c & 0x3f)));
            }
        }
    }

    static byte[] encode(CharSequence value) {
        var result = new byte[encodedLength(value)];
        encode(value, result, 0);
        return result;
    }
}
