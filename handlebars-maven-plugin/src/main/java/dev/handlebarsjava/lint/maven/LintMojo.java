/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.lint.maven;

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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/** Lints Handlebars templates and fails the build on findings. */
@Mojo(name = "lint", defaultPhase = LifecyclePhase.PROCESS_RESOURCES, threadSafe = true)
public class LintMojo extends AbstractMojo {
    /** Creates a lint mojo instance. */
    public LintMojo() {}

    /** Template roots. Defaults to {@code src/main/resources/templates}. */
    @Parameter
    private List<File> templateDirectories;

    /** Default template directory used when {@code templateDirectories} is empty. */
    @Parameter(defaultValue = "${project.basedir}/src/main/resources/templates", readonly = true)
    private File defaultDirectory;

    /** Helper names the application registers. When set, unknown helper calls are errors. */
    @Parameter
    private List<String> knownHelpers;

    /**
     * Policy restricting allowed template constructs: {@code trusted}, {@code placeholders}, {@code mustache}, or
     * {@code builtins}.
     */
    @Parameter(defaultValue = "trusted")
    private String policy;

    /** Initial opening delimiter. */
    @Parameter(defaultValue = "{{")
    private String startDelimiter;

    /** Initial closing delimiter. */
    @Parameter(defaultValue = "}}")
    private String endDelimiter;

    /** Template file extensions to lint. Defaults to {@code .hbs} and {@code .hbs.html}. */
    @Parameter
    private List<String> templateExtensions;

    /** Rule ids to turn off. */
    @Parameter
    private List<String> disabledRules;

    /** Rule id to severity ({@code error}, {@code warning}, {@code info}). */
    @Parameter
    private Map<String, String> severities;

    /** Whether lint errors fail the Maven build. */
    @Parameter(defaultValue = "true", property = "handlebars.lint.failOnError")
    private boolean failOnError;

    /** Whether lint warnings fail the Maven build. */
    @Parameter(defaultValue = "false", property = "handlebars.lint.failOnWarning")
    private boolean failOnWarning;

    /** Whether to skip template linting execution. */
    @Parameter(defaultValue = "false", property = "handlebars.lint.skip")
    private boolean skip;

    /** Optional output file path for a JSON report of all diagnostics. */
    @Parameter
    private File jsonReport;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            return;
        }
        var config = LintConfig.builder().policy(policy()).delimiters(startDelimiter, endDelimiter);
        if (templateExtensions != null && !templateExtensions.isEmpty()) {
            try {
                config.extensions(TemplateExtensions.of(templateExtensions));
            } catch (IllegalArgumentException e) {
                throw new MojoExecutionException(e.getMessage(), e);
            }
        }
        if (knownHelpers != null) {
            config.knownHelpers(knownHelpers);
        }
        if (disabledRules != null) {
            disabledRules.forEach(config::disable);
        }
        if (severities != null) {
            severities.forEach(
                    (rule, level) -> config.severity(rule, Severity.valueOf(level.toUpperCase(Locale.ROOT))));
        }
        var linter = new Linter(config.build());

        var roots = templateDirectories == null || templateDirectories.isEmpty()
                ? List.of(defaultDirectory)
                : templateDirectories;
        var all = new ArrayList<Diagnostic>();
        try {
            for (var root : roots) {
                if (root.isDirectory()) {
                    all.addAll(linter.lintDirectory(root.toPath()));
                } else {
                    getLog().debug("Skipping missing template directory: " + root);
                }
            }
            if (jsonReport != null) {
                var parent = jsonReport.toPath().toAbsolutePath().getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                Files.writeString(jsonReport.toPath(), Reports.json(all));
            }
        } catch (IOException e) {
            throw new MojoExecutionException("Cannot lint templates", e);
        }

        long errors = 0;
        long warnings = 0;
        for (var d : all) {
            switch (d.severity()) {
                case ERROR -> {
                    errors++;
                    getLog().error(d.toString());
                }
                case WARNING -> {
                    warnings++;
                    getLog().warn(d.toString());
                }
                case INFO -> getLog().info(d.toString());
            }
        }
        getLog().info("Handlebars lint: " + errors + " error(s), " + warnings + " warning(s)");
        if ((failOnError && errors > 0) || (failOnWarning && warnings > 0)) {
            throw new MojoFailureException(
                    "Handlebars lint failed with " + errors + " error(s) and " + warnings + " warning(s)");
        }
    }

    private TemplatePolicy policy() throws MojoExecutionException {
        return switch (policy.toLowerCase(Locale.ROOT)) {
            case "trusted" -> TemplatePolicy.trusted();
            case "placeholders" -> TemplatePolicy.placeholders();
            case "mustache" -> TemplatePolicy.mustache();
            case "builtins" -> TemplatePolicy.builtinsOnly();
            default ->
                throw new MojoExecutionException(
                        "Unknown policy '" + policy + "'; use trusted, placeholders, mustache or builtins");
        };
    }
}
