/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.spring.boot;

import static org.assertj.core.api.Assertions.assertThat;

import dev.handlebarsjava.Handlebars;
import dev.handlebarsjava.Helper;
import dev.handlebarsjava.HelperFactory;
import dev.handlebarsjava.runtime.RuntimeHandlebars;
import dev.handlebarsjava.runtime.TemplateCache;
import dev.handlebarsjava.spring.webmvc.HandlebarsViewResolver;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.DispatcherServlet;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class HandlebarsAutoConfigurationTest {
    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(HandlebarsAutoConfiguration.class));

    @Test
    void definesEngineAndResolver() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(Handlebars.class).hasSingleBean(HandlebarsViewResolver.class);
            var resolver = context.getBean(HandlebarsViewResolver.class);
            assertThat(resolver.getOrder()).isEqualTo(Ordered.LOWEST_PRECEDENCE - 5);
            assertThat(resolver.isCache()).isFalse();
        });
    }

    @Test
    void rendersFromDefaultLocation() {
        runner.run(context -> {
            var resolver = context.getBean(HandlebarsViewResolver.class);
            var view = resolver.resolveViewName("hello", Locale.ROOT);
            assertThat(view).isNotNull();
            var request = new MockHttpServletRequest();
            request.setAttribute(DispatcherServlet.WEB_APPLICATION_CONTEXT_ATTRIBUTE, context);
            var response = new MockHttpServletResponse();
            view.render(Map.of("name", "Boot"), request, response);
            assertThat(response.getContentAsString()).isEqualTo("Hello Boot!\n");
            assertThat(response.getContentType()).isEqualTo("text/html;charset=UTF-8");
        });
    }

    @Test
    void unknownTemplateResolvesToNull() {
        runner.run(context -> assertThat(
                        context.getBean(HandlebarsViewResolver.class).resolveViewName("missing", Locale.ROOT))
                .isNull());
    }

    @Test
    void bindsProperties() {
        runner.withPropertyValues(
                        "spring.handlebars.dev-mode=true",
                        "spring.handlebars.content-type=text/plain",
                        "spring.handlebars.expose-request-attributes=true",
                        "spring.handlebars.order=3")
                .run(context -> {
                    var resolver = context.getBean(HandlebarsViewResolver.class);
                    assertThat(resolver.getOrder()).isEqualTo(3);
                });
    }

    @Test
    void usesNoopTemplateCacheWhenCacheDisabled() {
        runner.withPropertyValues("spring.handlebars.cache=false")
                .run(context -> assertThat(((RuntimeHandlebars) context.getBean(Handlebars.class)).cache())
                        .isSameAs(TemplateCache.NOOP));
    }

    @Test
    void cachesTemplatesByDefault() {
        runner.run(context -> assertThat(((RuntimeHandlebars) context.getBean(Handlebars.class)).cache())
                .isNotSameAs(TemplateCache.NOOP));
    }

    @Test
    void backsOffWhenDisabled() {
        runner.withPropertyValues("spring.handlebars.enabled=false")
                .run(context -> assertThat(context)
                        .doesNotHaveBean(Handlebars.class)
                        .doesNotHaveBean(HandlebarsViewResolver.class));
    }

    @Test
    void backsOffWithoutServletWebApplication() {
        new org.springframework.boot.test.context.runner.ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(HandlebarsAutoConfiguration.class))
                .run(context -> assertThat(context).doesNotHaveBean(Handlebars.class));
    }

    @Test
    void backsOffWhenRuntimeIsMissing() {
        runner.withClassLoader(new FilteredClassLoader(RuntimeHandlebars.class))
                .run(context -> assertThat(context).doesNotHaveBean(HandlebarsViewResolver.class));
    }

    @Test
    void buildsCompiledEngineFromRegistryBeansWithoutRuntime() {
        runner.withClassLoader(new FilteredClassLoader(RuntimeHandlebars.class))
                .withUserConfiguration(RegistryBeans.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(Handlebars.class).hasSingleBean(HandlebarsViewResolver.class);
                    assertThat(context.getBean(Handlebars.class)).isNotInstanceOf(RuntimeHandlebars.class);
                    assertThat(context.getBean(Handlebars.class).<Object>getTemplate("page"))
                            .isSameAs(RegistryBeans.PAGE);
                    assertThat(context.getBean(HandlebarsViewResolver.class).resolveViewName("page", Locale.ROOT))
                            .isNotNull();
                });
    }

    @Test
    void runtimeEngineAlsoUsesRegistryBeans() {
        runner.withUserConfiguration(RegistryBeans.class).run(context -> {
            assertThat(context.getBean(Handlebars.class)).isInstanceOf(RuntimeHandlebars.class);
            assertThat(context.getBean(Handlebars.class).<Object>getTemplate("page"))
                    .isSameAs(RegistryBeans.PAGE);
            assertThat(context.getBean(Handlebars.class).render("hello", Map.of("name", "x")))
                    .isEqualTo("Hello x!\n");
        });
    }

    @Test
    void usesUserBeans() {
        runner.withUserConfiguration(UserBeans.class).run(context -> {
            assertThat(context).hasSingleBean(Handlebars.class).hasSingleBean(HandlebarsViewResolver.class);
            assertThat(context.getBean(Handlebars.class)).isSameAs(UserBeans.ENGINE);
            assertThat(context.getBean(HandlebarsViewResolver.class).getOrder()).isEqualTo(1);
        });
    }

    @Test
    void registersHelperBeansAndCustomizers() {
        runner.withUserConfiguration(HelperBeans.class).run(context -> {
            var handlebars = context.getBean(RuntimeHandlebars.class);
            assertThat(handlebars.render(handlebars.getInlineTemplate("{{shout 'a'}}-{{custom}}"), Map.of()))
                    .isEqualTo("A-ok");
        });
    }

    @Test
    void createsInstanceHelperProvidersThroughSpring() {
        runner.withUserConfiguration(ProviderBeans.class).run(context -> {
            var handlebars = context.getBean(RuntimeHandlebars.class);
            assertThat(handlebars.render(handlebars.getInlineTemplate("{{greet 'a'}}"), Map.of()))
                    .isEqualTo("hi a");
            assertThat(handlebars.render(handlebars.getInlineTemplate("{{bean}}"), Map.of()))
                    .isEqualTo("shared");
        });
    }

    @Test
    void usesUserHelperFactory() {
        runner.withUserConfiguration(CustomFactory.class).run(context -> {
            assertThat(context).hasSingleBean(HelperFactory.class);
            assertThat(context.getBean(HelperFactory.class)).isSameAs(CustomFactory.FACTORY);
        });
    }

    @Test
    void registersJsonHelpersWithApplicationMapper() {
        runner.withUserConfiguration(JacksonBeans.class).run(context -> {
            var handlebars = context.getBean(RuntimeHandlebars.class);
            assertThat(handlebars.render(handlebars.getInlineTemplate("{{{json this}}}"), Map.of("a", 1)))
                    .isEqualTo("{\"a\":1}");
        });
    }

    @Test
    void skipsJsonHelpersWithoutMapperBean() {
        runner.run(context -> {
            var handlebars = context.getBean(Handlebars.class);
            assertThat(context).doesNotHaveBean("jsonHelpersCustomizer");
            assertThat(handlebars).isNotNull();
        });
    }

    @Test
    void skipsJsonHelpersWhenHandlebarsJacksonIsMissing() {
        runner.withUserConfiguration(JacksonBeans.class)
                .withClassLoader(new FilteredClassLoader(dev.handlebarsjava.jackson.JsonHelpers.class))
                .run(context ->
                        assertThat(context).hasSingleBean(Handlebars.class).doesNotHaveBean("jsonHelpersCustomizer"));
    }

    @Configuration(proxyBeanMethods = false)
    static class RegistryBeans {
        static final dev.handlebarsjava.ExecutableTemplate<?> PAGE =
                (dev.handlebarsjava.ExecutableTemplate<?>) java.lang.reflect.Proxy.newProxyInstance(
                        RegistryBeans.class.getClassLoader(),
                        new Class<?>[] {dev.handlebarsjava.ExecutableTemplate.class},
                        (proxy, method, args) -> null);

        @Bean
        dev.handlebarsjava.TemplateRegistry pages() {
            return name -> "page".equals(name) ? PAGE : null;
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class UserBeans {
        static final Handlebars ENGINE = RuntimeHandlebars.builder().build();

        @Bean
        Handlebars handlebars() {
            return ENGINE;
        }

        @Bean
        HandlebarsViewResolver handlebarsViewResolver(Handlebars handlebars) {
            var resolver = new HandlebarsViewResolver(handlebars);
            resolver.setOrder(1);
            return resolver;
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class HelperBeans {
        @Bean
        Helper shout() {
            return options -> options.argument(0).toString().toUpperCase(Locale.ROOT);
        }

        @Bean
        HandlebarsBuilderCustomizer customHelper() {
            return builder -> builder.withHelper("custom", options -> "ok");
        }
    }

    public static class Greeter {
        final String greeting;

        public Greeter(String greeting) {
            this.greeting = greeting;
        }
    }

    public static class AutowiredHelpers {
        private final Greeter greeter;

        public AutowiredHelpers(Greeter greeter) {
            this.greeter = greeter;
        }

        @Helper.Method("greet")
        public String greet(String name) {
            return greeter.greeting + " " + name;
        }
    }

    public static class BeanHelpers {
        @Helper.Method("bean")
        public String bean() {
            return "shared";
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class ProviderBeans {
        @Bean
        Greeter greeter() {
            return new Greeter("hi");
        }

        @Bean
        BeanHelpers beanHelpers() {
            return new BeanHelpers();
        }

        @Bean
        HandlebarsBuilderCustomizer providers() {
            return builder -> builder.withHelpers(AutowiredHelpers.class).withHelpers(BeanHelpers.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomFactory {
        static final HelperFactory FACTORY = HelperFactory.DEFAULT;

        @Bean
        HelperFactory helperFactory() {
            return FACTORY;
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class JacksonBeans {
        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builder().build();
        }
    }
}
