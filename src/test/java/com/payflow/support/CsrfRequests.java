package com.payflow.support;

import com.payflow.interceptor.CsrfInterceptor;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

public final class CsrfRequests {

    private CsrfRequests() {
    }

    public static RequestPostProcessor withCsrf() {
        return request -> {
            request.addParameter(CsrfInterceptor.PARAMETER, CsrfInterceptor.tokenFor(request.getSession()));
            return request;
        };
    }
}
