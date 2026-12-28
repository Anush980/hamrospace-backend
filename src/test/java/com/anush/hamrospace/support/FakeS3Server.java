package com.anush.hamrospace.support;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** Tiny path-style S3 stand-in for integration tests: PUT, GET, HEAD, DELETE and server-side copy. */
public final class FakeS3Server implements AutoCloseable {

    private final HttpServer server;
    private final Map<String, byte[]> objects = new ConcurrentHashMap<>();
    private final Map<String, String> contentTypes = new ConcurrentHashMap<>();
    private final String bucket;

    public FakeS3Server(String bucket) throws IOException {
        this.bucket = bucket;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    public int port() {
        return server.getAddress().getPort();
    }

    public String endpoint() {
        return "http://127.0.0.1:" + port();
    }

    public String publicDomain() {
        return endpoint() + "/" + bucket;
    }

    public byte[] get(String key) {
        return objects.get(key);
    }

    private void handle(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod();
        String path = ex.getRequestURI().getPath();
        String prefix = "/" + bucket + "/";
        String key = path.startsWith(prefix) ? URLDecoder.decode(path.substring(prefix.length()), StandardCharsets.UTF_8) : "";
        String query = ex.getRequestURI().getRawQuery();
        if (query != null && query.contains("x-id=DeleteObjects")) {
            send(ex, 200, new byte[0], null);
            return;
        }
        switch (method) {
            case "PUT" -> handlePut(ex, key);
            case "GET" -> {
                byte[] data = objects.get(key);
                if (data == null) sendNotFound(ex);
                else send(ex, 200, data, contentTypes.get(key));
            }
            case "HEAD" -> {
                byte[] data = objects.get(key);
                if (data == null) {
                    ex.sendResponseHeaders(404, -1);
                    ex.close();
                } else {
                    ex.getResponseHeaders().add("Content-Type", contentTypes.getOrDefault(key, "application/octet-stream"));
                    ex.getResponseHeaders().add("ETag", "\"fake\"");
                    ex.getResponseHeaders().add("Content-Length", String.valueOf(data.length));
                    ex.sendResponseHeaders(200, -1);
                    ex.close();
                }
            }
            case "DELETE" -> {
                objects.remove(key);
                contentTypes.remove(key);
                ex.sendResponseHeaders(204, -1);
                ex.close();
            }
            default -> send(ex, 405, new byte[0], null);
        }
    }

    private void handlePut(HttpExchange ex, String key) throws IOException {
        String copySource = ex.getRequestHeaders().getFirst("x-amz-copy-source");
        if (copySource != null) {
            String decoded = URLDecoder.decode(copySource, StandardCharsets.UTF_8);
            if (decoded.startsWith("/")) decoded = decoded.substring(1);
            String srcPrefix = bucket + "/";
            String srcKey = decoded.startsWith(srcPrefix) ? decoded.substring(srcPrefix.length()) : decoded;
            byte[] data = objects.get(srcKey);
            if (data == null) {
                sendNotFound(ex);
                return;
            }
            objects.put(key, data);
            String ct = ex.getRequestHeaders().getFirst("Content-Type");
            contentTypes.put(key, ct != null ? ct : "application/vnd.android.package-archive");
            String xml = "<CopyObjectResult><ETag>\"fake\"</ETag><LastModified>2026-01-01T00:00:00Z</LastModified></CopyObjectResult>";
            send(ex, 200, xml.getBytes(StandardCharsets.UTF_8), "application/xml");
            return;
        }
        byte[] body = ex.getRequestBody().readAllBytes();
        objects.put(key, body);
        contentTypes.put(key, ex.getRequestHeaders().getFirst("Content-Type"));
        ex.getResponseHeaders().add("ETag", "\"fake\"");
        ex.sendResponseHeaders(200, -1);
        ex.close();
    }

    private static void sendNotFound(HttpExchange ex) throws IOException {
        String xml = "<Error><Code>NoSuchKey</Code><Message>Not found</Message></Error>";
        send(ex, 404, xml.getBytes(StandardCharsets.UTF_8), "application/xml");
    }

    private static void send(HttpExchange ex, int status, byte[] body, String contentType) throws IOException {
        if (contentType != null) ex.getResponseHeaders().add("Content-Type", contentType);
        ex.sendResponseHeaders(status, body.length);
        ex.getResponseBody().write(body);
        ex.close();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
