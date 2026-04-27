package turnstile.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import turnstile.log.Log;

public final class HttpApi implements AutoCloseable {
    private static final Log LOG = Log.get(HttpApi.class);
    private static final int MAX_BODY = 1024 * 1024;

    private final HttpServer server;
    private final ExecutorService executor;
    private final Router router;

    private HttpApi(HttpServer server, ExecutorService executor, Router router) {
        this.server = server;
        this.executor = executor;
        this.router = router;
    }

    public static HttpApi start(String host, int port, Router router) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(host, port), 0);
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        HttpApi api = new HttpApi(server, executor, router);
        server.createContext("/", api::serve);
        server.setExecutor(executor);
        server.start();
        LOG.info("listening", "address", host + ":" + api.port());
        return api;
    }

    public int port() {
        return server.getAddress().getPort();
    }

    private void serve(HttpExchange ex) {
        long started = System.nanoTime();
        String method = ex.getRequestMethod();
        String path = ex.getRequestURI().getPath();
        Response response;
        try {
            response = dispatch(ex, method, path);
        } catch (ApiException e) {
            response = Response.error(e.status(), e.code(), e.getMessage());
        } catch (IOException e) {
            response = Response.error(400, "bad_request", "could not read request");
        } catch (RuntimeException e) {
            LOG.error("handler failed", "method", method, "path", path, "error", e.toString());
            response = Response.error(500, "internal", "internal error");
        }
        try {
            send(ex, response);
        } catch (IOException e) {
            LOG.warn("could not send response", "path", path, "error", e.toString());
        } finally {
            ex.close();
        }
        LOG.debug("request", "method", method, "path", path, "status", response.status(),
                "ms", (System.nanoTime() - started) / 1_000_000);
    }

    private Response dispatch(HttpExchange ex, String method, String path) throws IOException {
        return switch (router.match(method, path)) {
            case Router.Match.NotFound n -> Response.error(404, "not_found", "no route for " + path);
            case Router.Match.MethodNotAllowed m -> {
                ex.getResponseHeaders().set("Allow", String.join(", ", m.allowed()));
                yield Response.error(405, "method_not_allowed", method + " is not allowed on " + path);
            }
            case Router.Match.Found f -> {
                String body = readBody(ex.getRequestBody());
                Map<String, String> headers = new HashMap<>();
                for (Map.Entry<String, List<String>> h : ex.getRequestHeaders().entrySet()) {
                    if (!h.getValue().isEmpty()) headers.put(h.getKey().toLowerCase(), h.getValue().get(0));
                }
                yield f.handler().handle(new Request(method, path, f.params(), headers, body));
            }
        };
    }

    private static String readBody(InputStream in) throws IOException {
        byte[] bytes = in.readNBytes(MAX_BODY + 1);
        if (bytes.length > MAX_BODY) throw new ApiException(413, "too_large", "request body over " + MAX_BODY + " bytes");
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static void send(HttpExchange ex, Response r) throws IOException {
        byte[] body = r.body().getBytes(StandardCharsets.UTF_8);
        if (body.length > 0) ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(r.status(), body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            try (OutputStream out = ex.getResponseBody()) {
                out.write(body);
            }
        }
    }

    @Override
    public void close() {
        server.stop(0);
        executor.close();
    }
}
