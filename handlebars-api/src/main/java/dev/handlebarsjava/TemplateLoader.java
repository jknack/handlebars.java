/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** Resolves a logical template name to its UTF-8 source, or returns {@code null} if it is absent. */
@FunctionalInterface
public interface TemplateLoader {
    /**
     * Loads the UTF-8 source text for {@code name}.
     *
     * @param name logical template name
     * @return template source text, or {@code null} if not found
     * @throws IOException if reading the template fails
     */
    @Nullable
    String load(String name) throws IOException;

    /**
     * Combines loaders in order: the first one that returns a source for a name wins. A single
     * loader is returned as is.
     *
     * @param loaders ordered candidate loaders
     * @return combined template loader
     * @throws IllegalArgumentException if {@code loaders} is empty
     */
    static TemplateLoader composite(TemplateLoader... loaders) {
        var copy = java.util.List.of(Objects.requireNonNull(loaders, "Template loaders"));
        if (copy.isEmpty()) {
            throw new IllegalArgumentException("At least one template loader is required");
        }
        if (copy.size() == 1) {
            return copy.getFirst();
        }
        return name -> {
            for (var loader : copy) {
                var source = loader.load(name);
                if (source != null) return source;
            }
            return null;
        };
    }

    /**
     * Loads templates beneath a filesystem root. The root and its parent directories must not be
     * modifiable by untrusted users, since path-based access cannot prevent all parent-directory
     * races on filesystems without secure directory streams.
     *
     * @param root base directory containing template files
     * @param extension file extension appended when resolving names (for example {@code ".hbs"})
     * @return filesystem template loader
     */
    static TemplateLoader filesystem(Path root, String extension) {
        var base =
                Objects.requireNonNull(root, "Template root").toAbsolutePath().normalize();
        Objects.requireNonNull(extension, "Template extension");
        return name -> {
            var rawName = withoutExtension(name.replace('\\', '/'), extension);
            Path relative;
            try {
                relative = Path.of(rawName);
            } catch (java.nio.file.InvalidPathException e) {
                if (rawName.indexOf('\0') >= 0) {
                    throw new IllegalArgumentException("Invalid template name: " + name, e);
                }
                return null;
            }
            if (relative.isAbsolute()
                    || rawName.startsWith("/")
                    || java.util.Arrays.asList(rawName.split("/")).contains("..")) {
                throw new IllegalArgumentException("Invalid filesystem template name: " + name);
            }
            var file = base.resolve(relative + extension).normalize();
            if (!file.startsWith(base)) {
                throw new IllegalArgumentException("Template name escapes the configured root: " + name);
            }
            try {
                var realBase = base.toRealPath();
                var realFile = file.toRealPath();
                if (!realFile.startsWith(realBase)) {
                    throw new IllegalArgumentException("Template name escapes the configured root: " + name);
                }
                try (var channel = Files.newByteChannel(
                                realFile, Set.<OpenOption>of(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS));
                        var input = Channels.newInputStream(channel)) {
                    return new String(input.readAllBytes(), StandardCharsets.UTF_8);
                }
            } catch (NoSuchFileException e) {
                return null;
            }
        };
    }

    /**
     * Loads templates from classpath resources beneath {@code root} using the thread context class loader
     * (falling back to {@link TemplateLoader}'s class loader).
     *
     * @param root classpath base directory (e.g., {@code "/templates"})
     * @param extension file extension appended when resolving names (for example {@code ".hbs"})
     * @return classpath template loader
     */
    static TemplateLoader classpath(String root, String extension) {
        var classLoader = Thread.currentThread().getContextClassLoader();
        return classpath(classLoader == null ? TemplateLoader.class.getClassLoader() : classLoader, root, extension);
    }

    /**
     * Loads templates from classpath resources beneath {@code root} using {@code classLoader}.
     *
     * @param classLoader class loader used to open template resources
     * @param root classpath base directory (e.g., {@code "/templates"})
     * @param extension file extension appended when resolving names (for example {@code ".hbs"})
     * @return classpath template loader
     * @throws IllegalArgumentException if both {@code root} and {@code extension} are empty
     */
    static TemplateLoader classpath(ClassLoader classLoader, String root, String extension) {
        Objects.requireNonNull(classLoader, "Class loader");
        Objects.requireNonNull(root, "Template root");
        Objects.requireNonNull(extension, "Template extension");
        var base = root.replace('\\', '/').replaceAll("^/+", "").replaceAll("/+$", "");
        if (base.isEmpty() && extension.isEmpty()) {
            throw new IllegalArgumentException(
                    "A classpath template loader requires a root or an extension to scope resources");
        }
        return name -> {
            var rawName = withoutExtension(name.replace('\\', '/'), extension);
            Path relative;
            try {
                relative = Path.of(rawName).normalize();
            } catch (java.nio.file.InvalidPathException e) {
                if (rawName.indexOf('\0') >= 0) {
                    throw new IllegalArgumentException("Invalid template name: " + name, e);
                }
                return null;
            }
            if (relative.isAbsolute()
                    || rawName.startsWith("/")
                    || relative.startsWith("..")
                    || java.util.Arrays.asList(rawName.split("/")).contains("..")) {
                throw new IllegalArgumentException("Invalid classpath template name: " + name);
            }
            var resource =
                    (base.isEmpty() ? "" : base + "/") + relative.toString().replace('\\', '/') + extension;
            try (InputStream input = classLoader.getResourceAsStream(resource)) {
                return input == null ? null : new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
        };
    }

    /** Lets {@code index} and {@code index.hbs} resolve to the same template for an {@code .hbs} loader. */
    private static String withoutExtension(String name, String extension) {
        return !extension.isEmpty() && name.length() > extension.length() && name.endsWith(extension)
                ? name.substring(0, name.length() - extension.length())
                : name;
    }
}
