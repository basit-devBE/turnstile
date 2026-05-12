package turnstile.http;

public record Response(int status, String body) {

    public static Response ok(String json) {
        return new Response(200, json);
    }

    public static Response created(String json) {
        return new Response(201, json);
    }

    public static Response noContent() {
        return new Response(204, "");
    }

    public static Response error(int status, String code, String message) {
        return new Response(status, "{\"error\":" + quote(code) + ",\"message\":" + quote(message) + "}");
    }

    static String quote(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 2).append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }
}
