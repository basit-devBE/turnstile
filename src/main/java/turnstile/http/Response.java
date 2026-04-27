package turnstile.http;

import java.util.Map;
import turnstile.json.Json;

public record Response(int status, String body) {

    public static Response ok(Object json) {
        return new Response(200, Json.write(json));
    }

    public static Response created(Object json) {
        return new Response(201, Json.write(json));
    }

    public static Response noContent() {
        return new Response(204, "");
    }

    public static Response error(int status, String code, String message) {
        return new Response(status, Json.write(Map.of("error", code, "message", message)));
    }
}
