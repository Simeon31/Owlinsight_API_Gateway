package com.owlinsight.owlinsight_api_gateway.routes;

import com.owlinsight.owlinsight_api_gateway.filters.UserIdHeaderFilter;
import org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions;
import org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions;
import org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.function.*;

@Configuration
public class Route {
    @Bean
    public RouterFunction<ServerResponse> englishLanguageSuggestionRouteService() {
        return GatewayRouterFunctions.route("english_language_service").
                before(BeforeFilterFunctions.uri("http://localhost:8081")).
                before(UserIdHeaderFilter.userIdFromToken()).
                route(RequestPredicates.path("/api/analyses/**"), HandlerFunctions.http()).build();
    }
    @Bean
    public RouterFunction<ServerResponse> analysisProfileRouteService() {
        return GatewayRouterFunctions.route("analysis-profile_service").
                before(BeforeFilterFunctions.uri("http://localhost:8080")).
                route(RequestPredicates.path("/api/analysis-profile"), HandlerFunctions.http()).build();
    }
}
