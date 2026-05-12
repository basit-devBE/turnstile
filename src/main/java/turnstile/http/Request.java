package turnstile.http;

import java.util.Map;
import java.util.Optional;

public record Request(String method, String path, Map<String, String> pathParams, Map<String, String> headers, String body) {

    public String param(String name) {
        String v = pathParams.get(name);
        if (v == null) throw new IllegalStateException("no path parameter " + name);
        return v;
    }

    public Optional<String> header(String name) {
        return Optional.ofNullable(headers.get(name.toLowerCase()));
    }
}
