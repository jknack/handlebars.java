/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.gradle;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.plugins.JavaPlugin;
import org.gradle.api.tasks.SourceSetContainer;

/** Registers the {@code handlebarsI18njs} extension and task. */
public class HandlebarsI18njsPlugin implements Plugin<Project> {
    /** Creates the Handlebars i18njs Gradle plugin. */
    public HandlebarsI18njsPlugin() {}

    @Override
    public void apply(Project project) {
        var extension = project.getExtensions().create("handlebarsI18njs", HandlebarsI18njsExtension.class);
        extension.getBundle().convention("messages");
        extension.getOutputDirectory().convention(project.getLayout().getBuildDirectory().dir("handlebars/i18njs"));
        extension.getMerge().convention(false);
        extension.getEncoding().convention("UTF-8");
        extension.getFormat().convention("json");
        extension.getNamespace().convention("translation");
        extension.getNested().convention(true);
        extension.getRootLanguage().convention("en");

        var task = project.getTasks().register("handlebarsI18njs", HandlebarsI18njsTask.class, t -> {
            t.setGroup("build");
            t.setDescription("Converts resource bundles to i18next resources.");
            t.getBundle().convention(extension.getBundle());
            t.getResourceDirectories().from(extension.getResourceDirectories());
            t.getOutputDirectory().convention(extension.getOutputDirectory());
            t.getMerge().convention(extension.getMerge());
            t.getEncoding().convention(extension.getEncoding());
            t.getFormat().convention(extension.getFormat());
            t.getNamespace().convention(extension.getNamespace());
            t.getNested().convention(extension.getNested());
            t.getRootLanguage().convention(extension.getRootLanguage());
        });
        project.getPlugins().withType(JavaPlugin.class, plugin -> {
            var main = project.getExtensions().getByType(SourceSetContainer.class).getByName("main");
            extension.getResourceDirectories().from(project.provider(() -> main.getOutput().getResourcesDir()));
            task.configure(t -> t.dependsOn(project.getTasks().named("processResources")));
        });
        if (!project.getPlugins().hasPlugin(JavaPlugin.class)) {
            project.afterEvaluate(p -> {
                if (extension.getResourceDirectories().isEmpty()) {
                    extension.getResourceDirectories().from(p.file("src/main/resources"));
                }
            });
        }
    }
}
