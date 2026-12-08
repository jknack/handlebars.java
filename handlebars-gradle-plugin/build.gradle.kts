plugins {
    `java-gradle-plugin`
    id("com.gradle.plugin-publish") version "2.0.0"
}

group = "dev.handlebarsjava"
version = providers.gradleProperty("handlebarsVersion").getOrElse("5.0.0-SNAPSHOT")

repositories {
    mavenLocal()
    mavenCentral()
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
}

dependencies {
    implementation("dev.handlebarsjava:handlebars-lint:$version")

    testImplementation(gradleTestKit())
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

gradlePlugin {
    website = "https://handlebarsjava.dev"
    vcsUrl = "https://github.com/jknack/handlebars.java.git"
    plugins {
        create("handlebars") {
            id = "dev.handlebarsjava.lint"
            implementationClass = "dev.handlebarsjava.lint.gradle.HandlebarsLintPlugin"
            displayName = "Handlebars.java template linter"
            description = "Lints Handlebars templates during the Gradle build."
            tags = listOf("handlebars", "templates", "lint")
        }
    }
}

tasks.test {
    useJUnitPlatform()
}

publishing {
    publications.withType<MavenPublication>().configureEach {
        pom {
            name = "Handlebars.java Gradle Plugin"
            description = "Lints Handlebars templates during the Gradle build."
            url = "https://github.com/jknack/handlebars.java"
            licenses {
                license {
                    name = "Apache License, Version 2.0"
                    url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                }
            }
            developers {
                developer {
                    id = "jknack"
                    name = "Edgar Espina"
                }
            }
            scm {
                connection = "scm:git:https://github.com/jknack/handlebars.java.git"
                developerConnection = "scm:git:git@github.com:jknack/handlebars.java.git"
                url = "https://github.com/jknack/handlebars.java"
            }
        }
    }
}
