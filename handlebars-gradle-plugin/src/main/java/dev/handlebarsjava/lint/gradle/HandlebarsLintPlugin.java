package dev.handlebarsjava.lint.gradle;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.plugins.JavaBasePlugin;

/** Registers the {@code handlebarsLint} extension and task, and wires the task into {@code check}. */
public class HandlebarsLintPlugin implements Plugin<Project> {
    /** Creates the Handlebars lint Gradle plugin. */
    public HandlebarsLintPlugin() {}

    @Override
    public void apply(Project project) {
        var extension = project.getExtensions().create("handlebarsLint", HandlebarsLintExtension.class);
        extension.getTemplateDirectories().from(project.getLayout().getProjectDirectory().dir("src/main/resources/templates"));
        extension.getPolicy().convention("trusted");
        extension.getStartDelimiter().convention("{{");
        extension.getEndDelimiter().convention("}}");
        extension.getFailOnError().convention(true);
        extension.getFailOnWarning().convention(false);

        var task = project.getTasks().register("handlebarsLint", HandlebarsLintTask.class, t -> {
            t.setGroup("verification");
            t.setDescription("Lints Handlebars templates.");
            t.getTemplateDirectories().from(extension.getTemplateDirectories());
            t.getKnownHelpers().convention(extension.getKnownHelpers());
            t.getPolicy().convention(extension.getPolicy());
            t.getStartDelimiter().convention(extension.getStartDelimiter());
            t.getEndDelimiter().convention(extension.getEndDelimiter());
            t.getTemplateExtensions().convention(extension.getTemplateExtensions());
            t.getDisabledRules().convention(extension.getDisabledRules());
            t.getSeverities().convention(extension.getSeverities());
            t.getFailOnError().convention(extension.getFailOnError());
            t.getFailOnWarning().convention(extension.getFailOnWarning());
            t.getJsonReport().convention(extension.getJsonReport());
            t.getMarker().convention(project.getLayout().getBuildDirectory().file("handlebars-lint/passed"));
        });
        project.getPlugins().withType(JavaBasePlugin.class, p -> project.getTasks()
                .matching(t -> t.getName().equals(JavaBasePlugin.CHECK_TASK_NAME))
                .configureEach(check -> check.dependsOn(task)));
        project.getTasks()
                .matching(t -> t.getName().equals("processResources"))
                .configureEach(processResources -> processResources.dependsOn(task));
    }
}
