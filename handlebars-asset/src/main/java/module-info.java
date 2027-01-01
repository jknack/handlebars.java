/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
/**
 * Asset manifest resolvers and template helpers.
 *
 * <p>For example, configure a Vite manifest with an application-supplied JSON mapper and register
 * the helpers with the runtime engine:
 *
 * <pre>{@code
 * AssetResolver assets = AssetResolver.vite(Path.of("dist/.vite/manifest.json"), mapper::readValue)
 *     .baseUrl("/static")
 *     .build();
 * var handlebars = RuntimeHandlebars.builder()
 *     .withHelpers(new AssetHelpers(assets))
 *     .build();
 * }</pre>
 *
 * <p>Templates can render the resolved stylesheets and scripts with
 * {@code {{asset-tags "src/main.ts"}}}.
 */
module dev.handlebarsjava.asset {
    requires transitive dev.handlebarsjava.api;
    requires transitive org.jspecify;

    exports dev.handlebarsjava.asset;
}
