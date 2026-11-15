package com.payflow.config;

import jakarta.servlet.Filter;
import org.springframework.web.filter.CharacterEncodingFilter;
import org.springframework.web.servlet.support.AbstractAnnotationConfigDispatcherServletInitializer;

/**
 * Replaces web.xml. Tomcat finds this class automatically at startup
 * (via Spring's SpringServletContainerInitializer) and calls it to:
 *   1. create the ROOT context    (services, DAOs, database)  from RootConfig
 *   2. create the SERVLET context (controllers, views)        from WebConfig
 *   3. register the DispatcherServlet and map it to "/"
 */
public class WebAppInitializer extends AbstractAnnotationConfigDispatcherServletInitializer {

    @Override
    protected Class<?>[] getRootConfigClasses() {
        return new Class<?>[] { RootConfig.class };
    }

    @Override
    protected Class<?>[] getServletConfigClasses() {
        return new Class<?>[] { WebConfig.class };
    }

    @Override
    protected String[] getServletMappings() {
        // "/" makes DispatcherServlet the default servlet: it receives every
        // request except *.jsp, which Tomcat's own JSP servlet still handles.
        return new String[] { "/" };
    }

    @Override
    protected Filter[] getServletFilters() {
        // Read form input and write pages as UTF-8, so names and the ₹ sign
        // are not garbled.
        return new Filter[] { new CharacterEncodingFilter("UTF-8", true) };
    }
}
