package com.owlinsight.owlinsight_api_gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

/** Real HTTP requests through the gateway to a stand-in service. The token's text is used as the user id. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"owlinsight.limits.analyses-per-minute=2", "owlinsight.limits.analyses-per-day=100"})
class GatewayTests {
    private static final HttpServer SERVICE = startService();
    private static final List<String> RECEIVED = new CopyOnWriteArrayList<>();

    @LocalServerPort
    private int port;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private final HttpClient http = HttpClient.newHttpClient();

    private static HttpServer startService() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                RECEIVED.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " "
                        + exchange.getRequestHeaders().get("X-User-Id"));
                exchange.sendResponseHeaders(202, -1);
                exchange.close();
            });
            server.start();
            return server;
        } catch (java.io.IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }

    @DynamicPropertySource
    static void serviceAddresses(DynamicPropertyRegistry registry) {
        String url = "http://localhost:" + SERVICE.getAddress().getPort();
        registry.add("owlinsight.services.english-analysis-url", () -> url);
        registry.add("owlinsight.services.java-analysis-url", () -> url);
        registry.add("owlinsight.services.analysis-profile-url", () -> url);
    }

    @AfterAll
    static void stopService() {
        SERVICE.stop(0);
    }

    @BeforeEach
    void acceptTokens() {
        RECEIVED.clear();
        given(jwtDecoder.decode(anyString())).willAnswer(invocation -> Jwt.withTokenValue(invocation.getArgument(0))
                .header("alg", "none").subject(invocation.getArgument(0)).build());
    }

    private HttpResponse<String> send(String method, String path, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .header("X-User-Id", "someone-else");
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void onlyHealthIsPublic() throws Exception {
        assertThat(send("GET", "/actuator/health/readiness", null).statusCode()).isEqualTo(200);
        assertThat(send("GET", "/actuator/health", null).body()).doesNotContain("components");
        assertThat(send("GET", "/actuator/info", null).statusCode()).isEqualTo(401);
        assertThat(send("GET", "/api/analyses", null).statusCode()).isEqualTo(401);
        assertThat(RECEIVED).isEmpty();
    }

    @Test
    void forwardsToEveryServiceWithTheUserFromTheToken() throws Exception {
        for (String path : List.of("/api/analyses", "/api/analyses/1", "/api/java-analyses", "/api/java-analyses/1",
                "/api/analysis-profile/programming-analysis-start")) {
            assertThat(send("GET", path, "reader").statusCode()).as(path).isEqualTo(202);
            assertThat(RECEIVED).last().isEqualTo("GET " + path + " [reader]");
        }
    }

    @Test
    void limitsHowManyAnalysesAUserStartsButNotPolling() throws Exception {
        assertThat(send("POST", "/api/analyses", "writer").statusCode()).isEqualTo(202);
        assertThat(send("POST", "/api/java-analyses", "writer").statusCode()).isEqualTo(202);

        HttpResponse<String> limited = send("POST", "/api/analyses", "writer");
        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(limited.headers().firstValue("Retry-After")).isPresent();
        assertThat(limited.body()).contains("too many analyses");

        assertThat(send("GET", "/api/analyses/1", "writer").statusCode()).isEqualTo(202);
        assertThat(send("POST", "/api/analyses", "another").statusCode()).isEqualTo(202);
    }
}
