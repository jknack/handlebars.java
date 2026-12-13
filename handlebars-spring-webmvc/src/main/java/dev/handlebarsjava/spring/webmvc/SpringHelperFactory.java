/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.webmvc;

import static java.util.Objects.requireNonNull;

import dev.handlebarsjava.HelperFactory;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;

/**
 * Creates helper providers through Spring: a bean of the provider type is used when the context has one, otherwise
 * a new instance is created and autowired, so providers can take constructor-injected dependencies.
 *
 * <pre>{@code
 * RuntimeHandlebars.builder()
 *     .withHelperFactory(new SpringHelperFactory(applicationContext.getAutowireCapableBeanFactory()))
 *     .withHelpers(MyHelpers.class);
 * }</pre>
 */
public final class SpringHelperFactory implements HelperFactory {
    private final AutowireCapableBeanFactory beanFactory;

    /**
     * Creates a helper factory backed by the given Spring bean factory.
     *
     * @param beanFactory Spring bean factory used to look up or instantiate helper providers
     */
    public SpringHelperFactory(AutowireCapableBeanFactory beanFactory) {
        this.beanFactory = requireNonNull(beanFactory, "The bean factory is required.");
    }

    @Override
    public <T> T create(Class<T> type) {
        return beanFactory.getBeanProvider(type).getIfUnique(() -> beanFactory.createBean(type));
    }
}
