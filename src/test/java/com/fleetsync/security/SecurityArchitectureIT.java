package com.fleetsync.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import com.fleetsync.support.AbstractWebIntegrationTest;

/**
 * PRD-01 caso de prueba 9 / CLAUDE.md §6.3: todo endpoint propio tiene
 * {@code @PreAuthorize} o está en la lista pública cerrada de {@link SecurityConfig}.
 */
class SecurityArchitectureIT extends AbstractWebIntegrationTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    void everyEndpoint_isProtectedOrExplicitlyPublic() {
        List<String> publicPaths = new ArrayList<>(Arrays.asList(SecurityConfig.PUBLIC_AUTH_ENDPOINTS));
        publicPaths.addAll(Arrays.asList(SecurityConfig.DEVICE_ENDPOINTS));
        List<String> violations = new ArrayList<>();

        handlerMapping.getHandlerMethods().forEach((info, method) -> {
            if (!method.getBeanType().getPackageName().startsWith("com.fleetsync")) {
                return;
            }
            if (hasPreAuthorize(method)) {
                return;
            }
            boolean allPublic = info.getPatternValues().stream().allMatch(publicPaths::contains);
            if (!allPublic) {
                violations.add(info.toString());
            }
        });

        assertThat(violations).as("Endpoints sin @PreAuthorize ni en la lista pública").isEmpty();
    }

    @Test
    void publicAuthEndpoints_haveNoPreAuthorize() {
        handlerMapping.getHandlerMethods().forEach((info, method) -> {
            boolean isPublic = info.getPatternValues().stream()
                    .anyMatch(Arrays.asList(SecurityConfig.PUBLIC_AUTH_ENDPOINTS)::contains);
            if (isPublic) {
                assertThat(hasPreAuthorize(method)).as(info.toString()).isFalse();
            }
        });
    }

    private static boolean hasPreAuthorize(HandlerMethod method) {
        return AnnotatedElementUtils.hasAnnotation(method.getMethod(), PreAuthorize.class)
                || AnnotatedElementUtils.hasAnnotation(method.getBeanType(), PreAuthorize.class);
    }
}
