// License: GPL. For details, see LICENSE file.
package org.openstreetmap.josm.plugins.stravaheatmap;

import java.io.Closeable;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.StringReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.json.Json;
import jakarta.json.JsonException;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonReader;

/**
 * Minimal client for the Chrome DevTools protocol.
 */
final class DevTools implements Closeable, WebSocket.Listener {

    private static final int TIMEOUT_SECONDS = 10;

    private final Map<Integer, CompletableFuture<JsonObject>> pending = new ConcurrentHashMap<>();
    private final AtomicInteger lastId = new AtomicInteger();
    private final StringBuilder buffer = new StringBuilder();
    private volatile boolean closed;
    private WebSocket socket;

    private DevTools() {
        // Use connect
    }

    /**
     * Connects to a browser on this computer.
     * @param port debugging port
     * @return the connection
     * @throws IOException if the browser doesn't answer (yet)
     */
    static DevTools connect(int port) throws IOException {
        // The browser is local, never use a proxy
        HttpClient client = HttpClient.newBuilder()
                .proxy(HttpClient.Builder.NO_PROXY).connectTimeout(Duration.ofSeconds(2)).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/json/version"))
                .timeout(Duration.ofSeconds(5)).build();
        DevTools result = new DevTools();
        String body = await(client.sendAsync(request, HttpResponse.BodyHandlers.ofString())).body();
        URI address = URI.create(parse(body).getString("webSocketDebuggerUrl"));
        result.socket = await(client.newWebSocketBuilder().buildAsync(address, result));
        return result;
    }

    /**
     * Calls a method and waits for the result.
     * @param sessionId session of the tab, or {@code null} for the browser itself
     * @param method method name
     * @param params parameters
     * @return the result
     * @throws IOException if the call fails or the browser is gone
     */
    JsonObject call(String sessionId, String method, JsonObjectBuilder params) throws IOException {
        int id = lastId.incrementAndGet();
        CompletableFuture<JsonObject> future = new CompletableFuture<>();
        pending.put(id, future);
        try {
            // Checked after the future is registered, so that closing the connection can't be missed
            if (closed) {
                throw new IOException("Browser connection closed");
            }
            JsonObjectBuilder message = Json.createObjectBuilder().add("id", id).add("method", method).add("params", params);
            if (sessionId != null) {
                message.add("sessionId", sessionId);
            }
            await(socket.sendText(message.build().toString(), true));
            JsonObject answer = await(future);
            if (answer.containsKey("error")) {
                throw new IOException(method + ": " + answer.getJsonObject("error").getString("message", "?"));
            }
            return answer.getJsonObject("result");
        } finally {
            pending.remove(id);
        }
    }

    boolean isClosed() {
        return closed;
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        buffer.append(data);
        if (last) {
            String text = buffer.toString();
            buffer.setLength(0);
            try {
                JsonObject message = parse(text);
                // Messages without id are events
                CompletableFuture<JsonObject> future = message.containsKey("id") ? pending.get(message.getInt("id")) : null;
                if (future != null) {
                    future.complete(message);
                }
            } catch (IOException e) {
                fail(e);
            }
        }
        webSocket.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
        fail(new IOException("Browser connection closed"));
        return null;
    }

    @Override
    public void onError(WebSocket webSocket, Throwable error) {
        fail(error);
    }

    private void fail(Throwable error) {
        closed = true;
        pending.values().forEach(f -> f.completeExceptionally(error));
    }

    @Override
    public void close() {
        closed = true;
        socket.abort();
    }

    private static JsonObject parse(String text) throws IOException {
        try (JsonReader reader = Json.createReader(new StringReader(text))) {
            return reader.readObject();
        } catch (JsonException e) {
            throw new IOException("Unexpected answer of the browser", e);
        }
    }

    private static <T> T await(Future<T> future) throws IOException {
        try {
            return future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw (IOException) new InterruptedIOException().initCause(e);
        } catch (ExecutionException e) {
            throw new IOException(e.getCause());
        } catch (TimeoutException e) {
            throw new IOException("The browser did not answer in time", e);
        }
    }
}
