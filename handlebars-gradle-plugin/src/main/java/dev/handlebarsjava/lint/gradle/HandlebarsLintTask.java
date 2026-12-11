package dev.handlebarsjava.lint.gradle;

import dev.handlebarsjava.lint.Diagnostic;
import dev.handlebarsjava.lint.LintConfig;
import dev.handlebarsjava.lint.Linter;
import dev.handlebarsjava.lint.Reports;
import dev.handlebarsjava.lint.Severity;
import dev.handlebarsjava.parser.TemplateExtensions;
import dev.handlebarsjava.parser.TemplatePolicy;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Locale;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.MapProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;

/** Lints Handlebars templates and fails the build on findings. */
@DisableCachingByDefault(because = "Lint output is reported to the console and not cached")
public abstract class HandlebarsLintTask extends DefaultTask {
    /** Creates a Handlebars lint task. */
    public HandlebarsLintTask() {}

    /**
     * Template root directories to scan.
     *
     * @return template root directories
     */
    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getTemplateDirectories();

    /**
     * Helper names registered by the application.
     *
     * @return list property of known helper names
     */
    @Input
    @Optional
    public abstract ListProperty<String> getKnownHelpers();

    /**
     * Template capability policy name ({@code trusted}, {@code placeholders}, {@code mustache}, or {@code builtins}).
     *
     * @return policy name property
     */
    @Input
    public abstract Property<String> getPolicy();

    /**
     * Initial opening delimiter.
     *
     * @return start delimiter property
     */
    @Input
    public abstract Property<String> getStartDelimiter();

    /**
     * Initial closing delimiter.
     *
     * @return end delimiter property
     */
    @Input
    public abstract Property<String> getEndDelimiter();

    /**
     * Template file extensions to lint.
     *
     * @return template extensions property
     */
    @Input
    @Optional
    public abstract ListProperty<String> getTemplateExtensions();

    /**
     * Rule identifiers to disable.
     *
     * @return disabled rule ids property
     */
    @Input
    @Optional
    public abstract ListProperty<String> getDisabledRules();

    /**
     * Rule severity overrides keyed by rule identifier.
     *
     * @return severity override map property
     */
    @Input
    @Optional
    public abstract MapProperty<String, String> getSeverities();

    /**
     * Whether lint errors fail the build.
     *
     * @return fail-on-error flag property
     */
    @Input
    public abstract Property<Boolean> getFailOnError();

    /**
     * Whether lint warnings fail the build.
     *
     * @return fail-on-warning flag property
     */
    @Input
    public abstract Property<Boolean> getFailOnWarning();

    /**
     * Optional output file for a JSON diagnostic report.
     *
     * @return optional JSON report file property
     */
    @OutputFile
    @Optional
    public abstract RegularFileProperty getJsonReport();

    /**
     * Marker file written on success so Gradle can treat the task as up to date while inputs are unchanged.
     *
     * @return marker output file property
     */
    @OutputFile
    public abstract RegularFileProperty getMarker();

    /**
     * Lints all configured template directories, writes an optional JSON report, and fails if error or warning
     * thresholds are exceeded.
     *
     * @throws IOException if scanning directories, reading templates, or writing reports fails
     */
    @TaskAction
    public void lint() throws IOException {
        var config = LintConfig.builder()
                .policy(policy())
                .delimiters(getStartDelimiter().get(), getEndDelimiter().get());
        var extensions = getTemplateExtensions().getOrElse(java.util.List.of());
        if (!extensions.isEmpty()) {
            try {
                config.extensions(TemplateExtensions.of(extensions));
            } catch (IllegalArgumentException e) {
                throw new GradleException(e.getMessage(), e);
            }
        }
        if (getKnownHelpers().isPresent()) {
            config.knownHelpers(getKnownHelpers().get());
        }
        getDisabledRules().getOrElse(java.util.List.of()).forEach(config::disable);
        getSeverities()
                .getOrElse(java.util.Map.of())
                .forEach((rule, level) -> config.severity(rule, Severity.valueOf(level.toUpperCase(Locale.ROOT))));
        var linter = new Linter(config.build());
        var marker = getMarker().get().getAsFile().toPath();
        Files.deleteIfExists(marker);

        var all = new ArrayList<Diagnostic>();
        for (File root : getTemplateDirectories()) {
            if (root.isDirectory()) {
                all.addAll(linter.lintDirectory(root.toPath()));
            }
        }
        if (getJsonReport().isPresent()) {
            var report = getJsonReport().get().getAsFile().toPath();
            Files.createDirectories(report.toAbsolutePath().getParent());
            Files.writeString(report, Reports.json(all));
        }

        long errors = 0;
        long warnings = 0;
        for (var d : all) {
            switch (d.severity()) {
                case ERROR -> {
                    errors++;
                    getLogger().error(d.toString());
                }
                case WARNING -> {
                    warnings++;
                    getLogger().warn(d.toString());
                }
                case INFO -> getLogger().lifecycle(d.toString());
            }
        }
        getLogger().lifecycle("Handlebars lint: " + errors + " error(s), " + warnings + " warning(s)");
        if (!((getFailOnError().get() && errors > 0) || (getFailOnWarning().get() && warnings > 0))) {
            Files.createDirectories(marker.getParent());
            Files.writeString(marker, "ok");
        }
        if ((getFailOnError().get() && errors > 0) || (getFailOnWarning().get() && warnings > 0)) {
            throw new GradleException(
                    "Handlebars lint failed with " + errors + " error(s) and " + warnings + " warning(s)");
        }
    }

    private TemplatePolicy policy() {
        return switch (getPolicy().get().toLowerCase(Locale.ROOT)) {
            case "trusted" -> TemplatePolicy.trusted();
            case "placeholders" -> TemplatePolicy.placeholders();
            case "mustache" -> TemplatePolicy.mustache();
            case "builtins" -> TemplatePolicy.builtinsOnly();
            default -> throw new GradleException(
                    "Unknown policy '" + getPolicy().get() + "'; use trusted, placeholders, mustache or builtins");
        };
    }
}
