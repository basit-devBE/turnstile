package turnstile.http;

import static turnstile.testkit.Assert.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import turnstile.json.Json;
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
                .get("/health", r -> Response.ok(Map.of("status", "ok")))
                .get("/items/{id}", r -> Response.ok(Map.of("id", r.param("id"))))
                .post("/echo", r -> Response.created(Map.of("got", r.json(), "key", r.header("Idempotency-Key").orElse(""))))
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
    public void jsonBodiesAndHeadersReachTheHandler() throws Exception {
        try (HttpApi api = HttpApi.start("127.0.0.1", 0, router())) {
            HttpResponse<String> r = call(api, "POST", "/echo", "{\"qty\":2}");
            equal(201, r.statusCode());
            Map<String, Object> body = Json.parseObject(r.body());
            equal(Map.of("qty", 2L), body.get("got"));
            equal("k-1", body.get("key"));
        }
    }

    @Test
    public void errorsAreJson() throws Exception {
        try (HttpApi api = HttpApi.start("127.0.0.1", 0, router())) {
            HttpResponse<String> notFound = call(api, "GET", "/nope", null);
            equal(404, notFound.statusCode());
            equal("not_found", Json.parseObject(notFound.body()).get("error"));

            HttpResponse<String> wrongMethod = call(api, "POST", "/health", "{}");
            equal(405, wrongMethod.statusCode());
            equal("GET", wrongMethod.headers().firstValue("Allow").orElse(""));

            HttpResponse<String> badJson = call(api, "POST", "/echo", "{qty:2}");
            equal(400, badJson.statusCode());
            contains(Json.parseObject(badJson.body()).get("message").toString(), "invalid JSON");

            equal(400, call(api, "POST", "/echo", "").statusCode());

            HttpResponse<String> conflict = call(api, "GET", "/conflict", null);
            equal(409, conflict.statusCode());
            equal("sold_out", Json.parseObject(conflict.body()).get("error"));

            HttpResponse<String> boom = call(api, "GET", "/boom", null);
            equal(500, boom.statusCode());
            equal("internal error", Json.parseObject(boom.body()).get("message"));
        }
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
