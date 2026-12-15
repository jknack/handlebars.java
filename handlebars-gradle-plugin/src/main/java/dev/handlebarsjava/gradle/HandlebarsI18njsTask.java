/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.gradle;

import dev.handlebarsjava.helper.i18n.I18nJs;
import dev.handlebarsjava.helper.i18n.I18nJsGenerator;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/** Converts {@code ResourceBundle}s to i18next resources, one file per locale or a single merged file. */
@CacheableTask
public abstract class HandlebarsI18njsTask extends DefaultTask {
    /** Creates an i18njs task. */
    public HandlebarsI18njsTask() {}

    /**
     * Bundle name.
     *
     * @return bundle name property
     */
    @Input
    public abstract Property<String> getBundle();

    /**
     * Directories holding the bundles.
     *
     * @return bundle directories
     */
    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getResourceDirectories();

    /**
     * Directory where files are saved.
     *
     * @return output directory property
     */
    @OutputDirectory
    public abstract DirectoryProperty getOutputDirectory();

    /**
     * Whether all locales are merged into a single file.
     *
     * @return merge flag property
     */
    @Input
    public abstract Property<Boolean> getMerge();

    /**
     * Encoding of generated files.
     *
     * @return encoding property
     */
    @Input
    public abstract Property<String> getEncoding();

    /**
     * Output format, {@code script} or {@code json}.
     *
     * @return format property
     */
    @Input
    public abstract Property<String> getFormat();

    /**
     * The i18next namespace.
     *
     * @return namespace property
     */
    @Input
    public abstract Property<String> getNamespace();

    /**
     * Whether dotted keys become nested objects.
     *
     * @return nested flag property
     */
    @Input
    public abstract Property<Boolean> getNested();

    /**
     * The language the root bundle is registered under.
     *
     * @return root language property
     */
    @Input
    public abstract Property<String> getRootLanguage();

    /**
     * Converts the bundles.
     *
     * @throws IOException if a bundle cannot be read or a file cannot be written
     */
    @TaskAction
    public void convert() throws IOException {
        var classpath = new ArrayList<java.nio.file.Path>();
        getResourceDirectories().forEach(dir -> {
            if (dir.isDirectory()) classpath.add(dir.toPath());
        });
        var output = getOutputDirectory().get().getAsFile().toPath();
        try {
            var options = new I18nJsGenerator.Options(
                    getBundle().get(),
                    classpath,
                    output,
                    getMerge().get(),
                    Charset.forName(getEncoding().get()),
                    getRootLanguage().get(),
                    new I18nJs.Settings("i18next", getFormat().get(), getNamespace().get(), getNested().get(), true));
            var files = I18nJsGenerator.generate(options);
            if (files.isEmpty()) {
                getLogger().warn("No '" + getBundle().get() + "' bundles found in " + classpath);
            }
            files.forEach(file -> getLogger().info("  => " + file));
        } catch (IllegalArgumentException e) {
            throw new GradleException("Cannot convert bundle '" + getBundle().get() + "': " + e.getMessage(), e);
        }
    }
}
