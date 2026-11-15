package com.payflow.config;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewResolverRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * The SERVLET (web) context: controllers, view resolver, static files.
 * It is a child of the root context, so controllers can use services,
 * but services can never see controllers.
 */
@Configuration
@EnableWebMvc
@ComponentScan(basePackages = "com.payflow.controller")
public class WebConfig implements WebMvcConfigurer {

    /** A controller returns "home" -> Spring renders /WEB-INF/views/home.jsp */
    @Override
    public void configureViewResolvers(ViewResolverRegistry registry) {
        registry.jsp("/WEB-INF/views/", ".jsp");
    }

    /** /static/css/payflow.css is served straight from src/main/webapp/static/ */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/static/**").addResourceLocations("/static/");
    }
}
