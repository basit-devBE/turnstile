package turnstile.auth;

import static turnstile.testkit.Assert.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Random;
import turnstile.App;
import turnstile.config.Config;
import turnstile.http.HttpApi;
import turnstile.json.Json;
import turnstile.testkit.Test;
import turnstile.time.Ids;
import turnstile.time.ManualClock;

public class AuthHttpTest {
    private final HttpClient client = HttpClient.newHttpClient();
    private final ManualClock clock = new ManualClock(Instant.parse("2026-05-08T12:00:00Z"));

    private HttpApi start() throws Exception {
        Config config = Config.load(null, Map.of(), new String[] {
                "--auth.secret=" + "k".repeat(32), "--auth.password.iterations=1000", "--auth.token.ttl.seconds=900"});
        return HttpApi.start("127.0.0.1", 0, App.create(config, clock, new Ids(new Random(4))).router());
    }

    private HttpResponse<String> send(HttpApi api, String method, String path, String body, String token) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + api.port() + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) b.header("Authorization", "Bearer " + token);
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static Map<String, Object> json(HttpResponse<String> r) {
        return Json.parseObject(r.body());
    }

    @Test
    public void registerLoginAndMe() throws Exception {
        try (HttpApi api = start()) {
            HttpResponse<String> reg = send(api, "POST", "/auth/register",
                    "{\"email\":\"Esi@Example.com\",\"password\":\"long-enough-pw\",\"name\":\"Esi\",\"role\":\"host\"}", null);
            equal(201, reg.statusCode());
            Map<String, Object> user = json(reg);
            equal("esi@example.com", user.get("email"));
            equal("HOST", user.get("role"));
            isFalse(reg.body().contains("password"));

            HttpResponse<String> login = send(api, "POST", "/auth/login",
                    "{\"email\":\"esi@example.com\",\"password\":\"long-enough-pw\"}", null);
            equal(200, login.statusCode());
            equal("Bearer", json(login).get("token_type"));
            equal("2026-05-08T12:15:00Z", json(login).get("expires_at"));
            String token = (String) json(login).get("token");

            HttpResponse<String> me = send(api, "GET", "/me", null, token);
            equal(200, me.statusCode());
            equal(user.get("id"), json(me).get("id"));

            clock.advance(Duration.ofMinutes(15));
            HttpResponse<String> expired = send(api, "GET", "/me", null, token);
            equal(401, expired.statusCode());
            equal("token_expired", json(expired).get("error"));
        }
    }

    @Test
    public void roleDefaultsToBuyer() throws Exception {
        try (HttpApi api = start()) {
            HttpResponse<String> reg = send(api, "POST", "/auth/register",
                    "{\"email\":\"yaw@example.com\",\"password\":\"long-enough-pw\",\"name\":\"Yaw\"}", null);
            equal("BUYER", json(reg).get("role"));
        }
    }

    @Test
    public void errorsHaveTheRightStatusAndCode() throws Exception {
        try (HttpApi api = start()) {
            String body = "{\"email\":\"abena@example.com\",\"password\":\"long-enough-pw\",\"name\":\"Abena\"}";
            equal(201, send(api, "POST", "/auth/register", body, null).statusCode());

            HttpResponse<String> dup = send(api, "POST", "/auth/register", body, null);
            equal(409, dup.statusCode());
            equal("email_taken", json(dup).get("error"));

            HttpResponse<String> weak = send(api, "POST", "/auth/register",
                    "{\"email\":\"x@example.com\",\"password\":\"short\",\"name\":\"X\"}", null);
            equal(422, weak.statusCode());
            equal("invalid_input", json(weak).get("error"));

            equal(422, send(api, "POST", "/auth/register", "{\"email\":\"x@example.com\",\"name\":\"X\"}", null).statusCode());
            equal(422, send(api, "POST", "/auth/register",
                    "{\"email\":5,\"password\":\"long-enough-pw\",\"name\":\"X\"}", null).statusCode());
            equal(422, send(api, "POST", "/auth/register",
                    "{\"email\":\"z@example.com\",\"password\":\"long-enough-pw\",\"name\":\"Z\",\"role\":\"ADMIN\"}", null).statusCode());
            equal(400, send(api, "POST", "/auth/register", "not json", null).statusCode());

            HttpResponse<String> wrong = send(api, "POST", "/auth/login",
                    "{\"email\":\"abena@example.com\",\"password\":\"not-the-password\"}", null);
            equal(401, wrong.statusCode());
            equal("bad_credentials", json(wrong).get("error"));

            HttpResponse<String> noToken = send(api, "GET", "/me", null, null);
            equal(401, noToken.statusCode());
            equal("unauthorized", json(noToken).get("error"));
            equal(401, send(api, "GET", "/me", null, "garbage").statusCode());
        }
    }
}
