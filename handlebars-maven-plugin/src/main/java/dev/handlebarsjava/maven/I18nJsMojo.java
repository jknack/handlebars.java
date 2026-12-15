/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.maven;

import dev.handlebarsjava.helper.i18n.I18nJs;
import dev.handlebarsjava.helper.i18n.I18nJsGenerator;
import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;

/**
 * Converts {@code ResourceBundle}s to <a href="https://www.i18next.com/">i18next</a> resources: one file per locale,
 * or a single merged file.
 */
@Mojo(
        name = "i18njs",
        defaultPhase = LifecyclePhase.PREPARE_PACKAGE,
        requiresDependencyResolution = ResolutionScope.COMPILE,
        threadSafe = true)
public class I18nJsMojo extends AbstractMojo {
    /** Creates an i18njs mojo instance. */
    public I18nJsMojo() {}

    /** Bundle name: {@code messages}, {@code com.acme.messages} or {@code i18n/messages}. */
    @Parameter(defaultValue = "messages", property = "handlebars.i18njs.bundle")
    private String bundle;

    /** Directory where files are saved. */
    @Parameter(
            defaultValue = "${project.build.directory}/${project.build.finalName}/i18n",
            property = "handlebars.i18njs.output")
    private File output;

    /** Whether all locales are merged into a single file named after the bundle. With the json format, an i18next resources object. */
    @Parameter(defaultValue = "false", property = "handlebars.i18njs.merge")
    private boolean merge;

    /** Encoding of generated files. */
    @Parameter(defaultValue = "UTF-8", property = "handlebars.i18njs.encoding")
    private String encoding;

    /** {@code json} for plain JSON files, or {@code script} for {@code i18next.addResourceBundle(...)} files. */
    @Parameter(defaultValue = "json", property = "handlebars.i18njs.format")
    private String format;

    /** The i18next namespace, used by the {@code script} format. */
    @Parameter(defaultValue = "translation", property = "handlebars.i18njs.namespace")
    private String namespace;

    /** Whether dotted keys become nested objects. */
    @Parameter(defaultValue = "true", property = "handlebars.i18njs.nested")
    private boolean nested;

    /** The language the root bundle ({@code messages.properties}) is registered under. */
    @Parameter(defaultValue = "en", property = "handlebars.i18njs.rootLanguage")
    private String rootLanguage;

    /** Whether to skip the goal. */
    @Parameter(defaultValue = "false", property = "handlebars.i18njs.skip")
    private boolean skip;

    @Parameter(defaultValue = "${project.compileClasspathElements}", readonly = true, required = true)
    private List<String> classpathElements;

    @Override
    public void execute() throws MojoExecutionException {
        if (skip) {
            return;
        }
        var classpath = new ArrayList<Path>();
        for (var element : classpathElements) {
            var path = Path.of(element);
            if (Files.isDirectory(path)) {
                classpath.add(path);
            }
        }
        try {
            var options = new I18nJsGenerator.Options(
                    bundle,
                    classpath,
                    output.toPath(),
                    merge,
                    Charset.forName(encoding),
                    rootLanguage,
                    new I18nJs.Settings("i18next", format, namespace, nested, true));
            getLog().info("Converting bundle '" + bundle + "'...");
            var files = I18nJsGenerator.generate(options);
            if (files.isEmpty()) {
                getLog().warn("No '" + bundle + "' bundles found in " + classpath);
            }
            files.forEach(file -> getLog().info("  => " + file));
        } catch (IOException | IllegalArgumentException e) {
            throw new MojoExecutionException("Cannot convert bundle '" + bundle + "': " + e.getMessage(), e);
        }
    }
}
