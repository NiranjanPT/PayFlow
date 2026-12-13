package com.payflow.config;

import com.payflow.interceptor.AdminInterceptor;
import com.payflow.interceptor.AuthInterceptor;
import com.payflow.interceptor.CsrfInterceptor;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.support.ResourceBundleMessageSource;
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

    /**
     * Error texts for errors Spring creates itself, read from
     * src/main/resources/messages.properties. The bean MUST be named
     * "messageSource" (the method name) for Spring to find it.
     */
    @Bean
    public MessageSource messageSource() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        return messageSource;
    }

    /** A controller returns "login" -> Spring renders /WEB-INF/views/login.jsp */
    @Override
    public void configureViewResolvers(ViewResolverRegistry registry) {
        registry.jsp("/WEB-INF/views/", ".jsp");
    }

    /** /static/css/payflow.css is served straight from src/main/webapp/static/ */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/static/**").addResourceLocations("/static/");
    }

    /**
     * Interceptors run in the order they are added:
     *   1. AuthInterceptor:  every page needs a logged-in user, except login,
     *                        register and static files
     *   2. CsrfInterceptor: requests that change state need a valid session token
     *   3. AdminInterceptor: /admin/** additionally needs the ADMIN role
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AuthInterceptor())
                .addPathPatterns("/**")
                .excludePathPatterns("/login", "/register", "/static/**");
        registry.addInterceptor(new CsrfInterceptor())
                .addPathPatterns("/**")
                .excludePathPatterns("/static/**");
        registry.addInterceptor(new AdminInterceptor())
                .addPathPatterns("/admin/**");
    }
}
