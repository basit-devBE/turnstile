package turnstile.http;

import static turnstile.testkit.Assert.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import turnstile.testkit.Test;

public class HttpApiTest {
    private final HttpClient client = HttpClient.newHttpClient();

    private HttpResponse<String> call(HttpApi api, String method, String path, String body) throws Exception {
        HttpRequest.BodyPublisher pub = body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body);
        HttpRequest req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + api.port() + path))
                .method(method, pub).header("Idempotency-Key", "k-1").build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static Router router() {
        return new Router()
                .get("/health", r -> Response.ok("{\"status\":\"ok\"}"))
                .get("/items/{id}", r -> Response.ok("{\"id\":" + Response.quote(r.param("id")) + "}"))
                .post("/echo", r -> Response.created("{\"got\":" + r.body() + ",\"key\":"
                        + Response.quote(r.header("Idempotency-Key").orElse("")) + "}"))
                .delete("/items/{id}", r -> Response.noContent())
                .get("/boom", r -> {
                    throw new IllegalStateException("bug");
                })
                .get("/conflict", r -> {
                    throw ApiException.conflict("sold_out", "no seats left");
                });
    }

    @Test
    public void routesAndPathParameters() throws Exception {
        try (HttpApi api = HttpApi.start("127.0.0.1", 0, router())) {
            HttpResponse<String> health = call(api, "GET", "/health", null);
            equal(200, health.statusCode());
            equal("{\"status\":\"ok\"}", health.body());
            equal("application/json; charset=utf-8", health.headers().firstValue("Content-Type").orElse(""));
            equal("{\"id\":\"42\"}", call(api, "GET", "/items/42", null).body());
            equal(204, call(api, "DELETE", "/items/42", null).statusCode());
        }
    }

    @Test
    public void bodiesAndHeadersReachTheHandler() throws Exception {
        try (HttpApi api = HttpApi.start("127.0.0.1", 0, router())) {
            HttpResponse<String> r = call(api, "POST", "/echo", "{\"qty\":2}");
            equal(201, r.statusCode());
            equal("{\"got\":{\"qty\":2},\"key\":\"k-1\"}", r.body());
        }
    }

    @Test
    public void errorsAreJson() throws Exception {
        try (HttpApi api = HttpApi.start("127.0.0.1", 0, router())) {
            HttpResponse<String> notFound = call(api, "GET", "/nope", null);
            equal(404, notFound.statusCode());
            equal("{\"error\":\"not_found\",\"message\":\"no route for /nope\"}", notFound.body());

            HttpResponse<String> wrongMethod = call(api, "POST", "/health", "{}");
            equal(405, wrongMethod.statusCode());
            equal("GET", wrongMethod.headers().firstValue("Allow").orElse(""));

            HttpResponse<String> conflict = call(api, "GET", "/conflict", null);
            equal(409, conflict.statusCode());
            equal("{\"error\":\"sold_out\",\"message\":\"no seats left\"}", conflict.body());

            HttpResponse<String> boom = call(api, "GET", "/boom", null);
            equal(500, boom.statusCode());
            equal("{\"error\":\"internal\",\"message\":\"internal error\"}", boom.body());
        }
    }

    @Test
    public void errorMessagesAreEscaped() {
        equal("{\"error\":\"x\",\"message\":\"a \\\"b\\\" \\\\ c\\n\"}", Response.error(400, "x", "a \"b\" \\ c\n").body());
    }

    @Test
    public void routerMatching() {
        Router r = router();
        isTrue(r.match("GET", "/items/7/") instanceof Router.Match.Found);
        isTrue(r.match("GET", "/items/") instanceof Router.Match.NotFound);
        isTrue(r.match("GET", "/items/7/extra") instanceof Router.Match.NotFound);
        isTrue(r.match("PUT", "/items/7") instanceof Router.Match.MethodNotAllowed);
    }
}
