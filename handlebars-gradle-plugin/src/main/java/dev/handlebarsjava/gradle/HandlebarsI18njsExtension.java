/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.gradle;

import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.Property;

/** Configuration of the {@code handlebarsI18njs} task, exposed as the {@code handlebarsI18njs} extension. */
public interface HandlebarsI18njsExtension {
    /**
     * Bundle name: {@code messages}, {@code com.acme.messages} or {@code i18n/messages}. Defaults to {@code messages}.
     *
     * @return bundle name property
     */
    Property<String> getBundle();

    /**
     * Directories holding the bundles. Defaults to the processed resources of the {@code main} source set, or
     * {@code src/main/resources} without the Java plugin.
     *
     * @return configurable bundle directories
     */
    ConfigurableFileCollection getResourceDirectories();

    /**
     * Directory where files are saved. Defaults to {@code build/handlebars/i18njs}.
     *
     * @return output directory property
     */
    DirectoryProperty getOutputDirectory();

    /**
     * Whether all locales are merged into a single file named after the bundle. With the json format, an i18next resources object. Defaults to {@code false}.
     *
     * @return merge flag property
     */
    Property<Boolean> getMerge();

    /**
     * Encoding of generated files. Defaults to {@code UTF-8}.
     *
     * @return encoding property
     */
    Property<String> getEncoding();

    /**
     * {@code json} for plain JSON files, or {@code script} for {@code i18next.addResourceBundle(...)} files. Defaults
     * to {@code json}.
     *
     * @return format property
     */
    Property<String> getFormat();

    /**
     * The i18next namespace, used by the {@code script} format. Defaults to {@code translation}.
     *
     * @return namespace property
     */
    Property<String> getNamespace();

    /**
     * Whether dotted keys become nested objects. Defaults to {@code true}.
     *
     * @return nested flag property
     */
    Property<Boolean> getNested();

    /**
     * The language the root bundle ({@code messages.properties}) is registered under. Defaults to {@code en}.
     *
     * @return root language property
     */
    Property<String> getRootLanguage();
}
