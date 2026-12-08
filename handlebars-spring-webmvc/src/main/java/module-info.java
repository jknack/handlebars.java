/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
/** Spring WebMVC integration providing Handlebars views, view resolution, helper wiring, and message sources. */
module dev.handlebarsjava.spring.webmvc {
    requires transitive dev.handlebarsjava.api;
    requires static dev.handlebarsjava.runtime;
    requires static spring.webmvc;
    requires static spring.web;
    requires static spring.context;
    requires static spring.core;
    requires static spring.beans;
    requires static jakarta.servlet;

    exports dev.handlebarsjava.spring.webmvc;
}
