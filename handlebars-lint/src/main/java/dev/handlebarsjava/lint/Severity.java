/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lint;

/** How serious a finding is. Build integrations fail on {@link #ERROR}, and optionally on {@link #WARNING}. */
public enum Severity {
    /** Fatal finding that fails the build by default. */
    ERROR,
    /** Non-fatal finding reported as a warning and failing the build only when configured. */
    WARNING,
    /** Informational finding that does not fail the build. */
    INFO
}
