package turnstile.http;

import java.util.Map;
import java.util.Optional;
import turnstile.json.Json;
import turnstile.json.JsonException;

public record Request(String method, String path, Map<String, String> pathParams, Map<String, String> headers, String body) {

    public String param(String name) {
        String v = pathParams.get(name);
        if (v == null) throw new IllegalStateException("no path parameter " + name);
        return v;
    }

    public Optional<String> header(String name) {
        return Optional.ofNullable(headers.get(name.toLowerCase()));
    }

    public Map<String, Object> json() {
        if (body == null || body.isBlank()) throw ApiException.badRequest("request body is empty");
        try {
            return Json.parseObject(body);
        } catch (JsonException e) {
            throw ApiException.badRequest("invalid JSON: " + e.getMessage());
        }
    }
}
