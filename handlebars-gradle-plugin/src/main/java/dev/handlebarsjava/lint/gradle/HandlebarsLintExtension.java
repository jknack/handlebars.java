package dev.handlebarsjava.lint.gradle;

import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.MapProperty;
import org.gradle.api.provider.Property;

/** Configuration of the {@code handlebarsLint} task, exposed as the {@code handlebarsLint} extension. */
public interface HandlebarsLintExtension {
    /**
     * Template root directories to scan. Defaults to {@code src/main/resources/templates}.
     *
     * @return configurable template root directories
     */
    ConfigurableFileCollection getTemplateDirectories();

    /**
     * Helper names registered by the application. When set, calls to unknown helpers are reported as errors.
     *
     * @return list property of known helper names
     */
    ListProperty<String> getKnownHelpers();

    /**
     * Template capability policy name: {@code trusted}, {@code placeholders}, {@code mustache}, or {@code builtins}.
     *
     * @return policy name property
     */
    Property<String> getPolicy();

    /**
     * Initial opening delimiter. Defaults to <code>&#123;&#123;</code>.
     *
     * @return start delimiter property
     */
    Property<String> getStartDelimiter();

    /**
     * Initial closing delimiter. Defaults to <code>&#125;&#125;</code>.
     *
     * @return end delimiter property
     */
    Property<String> getEndDelimiter();

    /**
     * Template file extensions to lint. Defaults to {@code .hbs} and {@code .hbs.html}.
     *
     * @return template extensions property
     */
    ListProperty<String> getTemplateExtensions();

    /**
     * Rule identifiers to turn off.
     *
     * @return disabled rule ids property
     */
    ListProperty<String> getDisabledRules();

    /**
     * Overrides mapping rule identifiers to severities ({@code error}, {@code warning}, {@code info}).
     *
     * @return rule severity override map property
     */
    MapProperty<String, String> getSeverities();

    /**
     * Whether lint errors fail the build. Defaults to {@code true}.
     *
     * @return fail-on-error flag property
     */
    Property<Boolean> getFailOnError();

    /**
     * Whether lint warnings fail the build. Defaults to {@code false}.
     *
     * @return fail-on-warning flag property
     */
    Property<Boolean> getFailOnWarning();

    /**
     * Optional output file location for a JSON diagnostic report.
     *
     * @return optional JSON report file property
     */
    RegularFileProperty getJsonReport();
}
