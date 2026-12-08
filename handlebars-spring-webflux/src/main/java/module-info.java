/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
/** Spring WebFlux integration providing Handlebars views and view resolution. */
module dev.handlebarsjava.spring.webflux {
    requires transitive dev.handlebarsjava.api;
    requires static dev.handlebarsjava.runtime;
    requires static spring.webflux;
    requires static spring.web;
    requires static spring.context;
    requires static spring.core;
    requires static spring.beans;
    requires static reactor.core;

    exports dev.handlebarsjava.spring.webflux;
}
