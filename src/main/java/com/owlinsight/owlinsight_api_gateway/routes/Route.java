package com.owlinsight.owlinsight_api_gateway.routes;

import com.owlinsight.owlinsight_api_gateway.filters.SubmissionLimiter;
import com.owlinsight.owlinsight_api_gateway.filters.UserIdHeaderFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions;
import org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions;
import org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.function.RequestPredicate;
import org.springframework.web.servlet.function.RequestPredicates;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

import java.time.Clock;

/**
 * Routes to the services behind the gateway. Analyses run in the background there, so these calls return
 * quickly and the client polls. The user id always comes from the token, never from the client.
 */
@Configuration
public class Route {
    @Bean
    public SubmissionLimiter submissionLimiter(@Value("${owlinsight.limits.analyses-per-minute}") int perMinute,
                                               @Value("${owlinsight.limits.analyses-per-day}") int perDay) {
        return new SubmissionLimiter(perMinute, perDay, Clock.systemUTC());
    }

    @Bean
    public RouterFunction<ServerResponse> englishLanguageSuggestionRouteService(
            @Value("${owlinsight.services.english-analysis-url}") String url, SubmissionLimiter limiter) {
        return route("english_language_service", pathAndBelow("/api/analyses"), url, limiter);
    }

    @Bean
    public RouterFunction<ServerResponse> javaAnalysisRouteService(
            @Value("${owlinsight.services.java-analysis-url}") String url, SubmissionLimiter limiter) {
        return route("java_analysis_service", pathAndBelow("/api/java-analyses"), url, limiter);
    }

    @Bean
    public RouterFunction<ServerResponse> analysisProfileRouteService(
            @Value("${owlinsight.services.analysis-profile-url}") String url) {
        return GatewayRouterFunctions.route("analysis-profile_service")
                .before(BeforeFilterFunctions.uri(url))
                .before(UserIdHeaderFilter.userIdFromToken())
                .route(pathAndBelow("/api/analysis-profile"), HandlerFunctions.http())
                .build();
    }

    private static RouterFunction<ServerResponse> route(String id, RequestPredicate path, String url,
                                                        SubmissionLimiter limiter) {
        return GatewayRouterFunctions.route(id)
                .filter(limiter.filter())
                .before(BeforeFilterFunctions.uri(url))
                .before(UserIdHeaderFilter.userIdFromToken())
                .route(path, HandlerFunctions.http())
                .build();
    }

    private static RequestPredicate pathAndBelow(String path) {
        return RequestPredicates.path(path).or(RequestPredicates.path(path + "/**"));
    }
}
