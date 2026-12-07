package org.example.backend.openapi;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springdoc.core.properties.SwaggerUiOAuthProperties;
import org.springdoc.core.providers.ObjectMapperProvider;
import org.springdoc.webmvc.ui.SwaggerIndexPageTransformer;
import org.springdoc.webmvc.ui.SwaggerWelcomeCommon;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.resource.ResourceTransformerChain;
import org.springframework.web.servlet.resource.TransformedResource;

/**
 * Makes Swagger UI send the JWT of the user logged into the React app (same origin, stored in
 * localStorage under "token" by AuthProvider / api.ts). The spec itself can then be ADMIN-only
 * in production, and "Try it out" calls are authenticated without pasting a token.
 * A token entered through the Authorize button still wins.
 */
public class SwaggerTokenIndexTransformer extends SwaggerIndexPageTransformer {

    static final String MARKER = "SwaggerUIBundle({";

    static final String REQUEST_INTERCEPTOR = """
            SwaggerUIBundle({
                requestInterceptor: (req) => {
                  const token = window.localStorage.getItem('token');
                  if (token && !req.headers.Authorization) {
                    req.headers.Authorization = 'Bearer ' + token;
                  }
                  return req;
                },""";

    public SwaggerTokenIndexTransformer(SwaggerUiConfigProperties swaggerUiConfig,
                                        SwaggerUiOAuthProperties swaggerUiOAuthProperties,
                                        SwaggerWelcomeCommon swaggerWelcomeCommon,
                                        ObjectMapperProvider objectMapperProvider) {
        super(swaggerUiConfig, swaggerUiOAuthProperties, swaggerWelcomeCommon, objectMapperProvider);
    }

    @Override
    public Resource transform(HttpServletRequest request, Resource resource,
                              ResourceTransformerChain transformerChain) throws IOException {
        Resource transformed = super.transform(request, resource, transformerChain);
        if (!request.getRequestURI().endsWith("/swagger-initializer.js")) {
            return transformed;
        }
        String js = new String(transformed.getContentAsByteArray(), StandardCharsets.UTF_8);
        if (!js.contains(MARKER) || js.contains("requestInterceptor")) {
            return transformed;
        }
        return new TransformedResource(transformed,
                js.replace(MARKER, REQUEST_INTERCEPTOR).getBytes(StandardCharsets.UTF_8));
    }
}
