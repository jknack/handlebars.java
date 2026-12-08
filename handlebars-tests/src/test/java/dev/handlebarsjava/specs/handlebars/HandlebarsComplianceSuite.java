/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.specs.handlebars;

import org.junit.platform.suite.api.SelectClasses;
import org.junit.platform.suite.api.Suite;

@Suite
@SelectClasses({
    BasicTest.class,
    BlockTest.class,
    BuiltinHelpersTest.class,
    DataTest.class,
    HelpersTest.class,
    PartialsTest.class,
    RegressionsTest.class,
    StrictTest.class,
    SubexpressionsTest.class,
    WhitespaceControlTest.class
})
public class HandlebarsComplianceSuite {}
