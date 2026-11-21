package com.payflow.config;

import com.payflow.interceptor.AuthInterceptor;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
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

    /** Every page needs a logged-in user, except login, register and static files. */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AuthInterceptor())
                .addPathPatterns("/**")
                .excludePathPatterns("/login", "/register", "/static/**");
    }
}
