package com.sescam.radiodiagnostics.client.demo;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/** Wires the demo actors and their filter (#188). Not loaded by {@code @WebMvcTest} slices. */
@Configuration(proxyBeanMethods = false)
public class DemoActorConfig {

    @Bean
    public DemoActors demoActors(@Value("${sescam.client.demo-actors:}") String spec,
                                 @Value("${sescam.client.default-actor:}") String defaultActor) {
        return new DemoActors(spec, defaultActor);
    }

    @Bean
    public FilterRegistrationBean<DemoActorFilter> demoActorFilter(DemoActors actors) {
        FilterRegistrationBean<DemoActorFilter> registration = new FilterRegistrationBean<>(new DemoActorFilter(actors));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        return registration;
    }
}
