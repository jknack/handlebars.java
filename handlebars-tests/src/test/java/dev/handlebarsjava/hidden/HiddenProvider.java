/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.hidden;

public class HiddenProvider {
    static class Hidden {
        public static String hello() {
            return "hello";
        }
    }

    public static Class<?> type() {
        return Hidden.class;
    }
}
