package tn.campusride.gateway;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayTest {
    static HttpServer partner;
    @org.springframework.beans.factory.annotation.Value("${local.server.port}") int port;

    @DynamicPropertySource
    static void partners(DynamicPropertyRegistry p) throws Exception {
        partner = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        partner.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            byte[] body = (path.equals("/v3/api-docs") ? """
                    {"servers":[{"url":"http://172.18.0.9:8083"}],"paths":{"/api/rides":{},"/internal/rides/{id}":{}},"info":{"title":"Été"}}
                    """ : path).getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        partner.start();
        String url = "http://127.0.0.1:" + partner.getAddress().getPort();
        p.add("eureka.client.enabled", () -> "false");
        p.add("campusride.frontend-url", () -> url);
        p.add("spring.cloud.discovery.client.simple.instances.ride-service[0].uri", () -> url);
    }

    @AfterAll static void stop() { partner.stop(0); }

    private HttpResponse<String> get(String path, String... headers) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (headers.length > 0) request.headers(headers);
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test void routesApiDocsAndSite() throws Exception {
        assertThat(get("/api/rides").body()).isEqualTo("/api/rides");
        assertThat(get("/api/rides/6/full").body()).isEqualTo("/api/rides/6/full");
        assertThat(get("/swagger-ui/index.html").body()).contains("swagger-ui");   // et non le site
        assertThat(get("/ride-service/v3/api-docs").body()).contains("\"url\":\"/\"", "bearerAuth", "/api/rides", "Été")
                .doesNotContain("172.18", "/internal");
        assertThat(get("/").body()).isEqualTo("/");
        assertThat(get("/app.js").body()).isEqualTo("/app.js");
    }

    @Test void internalPathsAreNeverRouted() throws Exception {
        assertThat(get("/internal/rides/1").statusCode()).isEqualTo(404);
        assertThat(get("/ride-service/internal/rides/1").statusCode()).isEqualTo(404);
        assertThat(get("/api/inconnu").statusCode()).isEqualTo(404);
    }

    @Test void stoppedServiceGivesTheFallback() throws Exception {
        for (int i = 0; i < 4; i++) {
            var response = get("/api/payments/hello");
            assertThat(response.statusCode()).isEqualTo(503);
            assertThat(response.headers().firstValue("X-Fallback")).contains("payment-service");
        }
    }

    @Test void adminNeedsAValidToken() throws Exception {
        assertThat(get("/api/admin/users").statusCode()).isEqualTo(401);
        assertThat(get("/dev/bookings").statusCode()).isEqualTo(401);
        assertThat(get("/api/rides", "Authorization", "Bearer faux").statusCode()).isEqualTo(401);
    }
}
