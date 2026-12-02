package com.owlinsight.owlinsight_api_gateway.filters;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.servlet.function.ServerRequest;

import java.util.function.Function;

/**
 * Sets X-User-Id from the authenticated user's token subject (sub), so downstream services
 * know who is calling. Any X-User-Id sent by the client is discarded, so it cannot be spoofed.
 */
public final class UserIdHeaderFilter {
    public static final String USER_ID_HEADER = "X-User-Id";

    private UserIdHeaderFilter() {
    }

    public static Function<ServerRequest, ServerRequest> userIdFromToken() {
        return request -> {
            String userId = currentUserId();
            return ServerRequest.from(request)
                    .headers(headers -> {
                        headers.remove(USER_ID_HEADER);
                        if (userId != null) {
                            headers.set(USER_ID_HEADER, userId);
                        }
                    })
                    .build();
        };
    }

    private static String currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
            return jwtAuthentication.getToken().getSubject();
        }
        return null;
    }
}
