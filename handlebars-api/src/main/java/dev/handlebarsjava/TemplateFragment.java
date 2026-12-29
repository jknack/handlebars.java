/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

/** Identifies a named template fragment. */
public interface TemplateFragment {
    /**
     * Returns the fragment name as declared in the template.
     *
     * @return the fragment name
     */
    String fragmentName();
}
