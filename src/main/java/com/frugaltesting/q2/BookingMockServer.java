
package com.frugaltesting.q2;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class BookingMockServer implements AutoCloseable {

    private final HttpServer server;

    private final ObjectMapper mapper = new ObjectMapper();

    private final Map<Integer, JsonNode> bookings =
            new HashMap<>();

    private final Map<String, CachedUpdate> idempotencyCache =
            new HashMap<>();

    private final String authToken =
            UUID.randomUUID().toString();

    private int nextId = 1;
    private int updateCount = 0;

    private volatile long replayArrivalNanos;
    private volatile String replayBody;
    private volatile String replayKey;

    private volatile boolean replayAuthMissing;

    private record CachedUpdate(
            String requestBody,
            String responseBody
    ) {}

    public BookingMockServer() throws IOException {

        server = HttpServer.create(
                new InetSocketAddress("127.0.0.1", 0), 0
        );

        server.createContext("/booking", this::handleRequest);

        server.start();

        System.out.println(
                "[SERVER] Booking API running at " + getBaseUrl()
        );
    }

    private synchronized void handleRequest(
            HttpExchange exchange
    ) throws IOException {

        long arrivalTime = System.nanoTime();

        String method = exchange.getRequestMethod();

        String path = exchange.getRequestURI().getPath();

        String authorization = exchange.getRequestHeaders()
                .getFirst("Authorization");

        String idempotencyKey = exchange.getRequestHeaders()
                .getFirst("X-Idempotency-Key");

        String body = new String(
                exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8
        );

        // SECURITY RULE:
        // Authentication must precede idempotency cache lookup.

        if (!("Bearer " + authToken).equals(authorization)) {

            if ("PUT".equals(method)) {

                replayArrivalNanos = arrivalTime;
                replayBody = body;
                replayKey = idempotencyKey;
                replayAuthMissing = authorization == null;
            }

            System.out.println(
                    "[AUTH] Unauthorized request blocked"
            );

            send(exchange, 401, """
                {
                    "error": "Unauthorized",
                    "message": "Valid authentication required"
                }
                """);

            return;
        }

        // POST: Create a booking.
        if ("POST".equals(method) && "/booking".equals(path)) {

            JsonNode booking = mapper.readTree(body);

            int id = nextId++;

            bookings.put(id, booking);

            String response = mapper.writeValueAsString(
                    Map.of(
                            "bookingId", id,
                            "booking", booking
                    )
            );

            System.out.println(
                    "[BOOKING] Created booking ID: " + id
            );

            send(exchange, 201, response);

            return;
        }

        // PUT: Update an existing booking.
        if ("PUT".equals(method) &&
                path.matches("/booking/\\d+")) {

            int id = Integer.parseInt(
                    path.substring("/booking/".length())
            );

            if (!bookings.containsKey(id)) {

                send(exchange, 404, """
                    {"error": "Booking not found"}
                    """);

                return;
            }

            if (
                    idempotencyKey == null ||
                            !idempotencyKey.matches("[a-f0-9]{64}")
            ) {

                send(exchange, 400, """
                    {"error": "Invalid idempotency key"}
                    """);

                return;
            }

            // Scope cache entries to principal and resource.
            String cacheKey =
                    "demo-user:" + id + ":" + idempotencyKey;

            CachedUpdate cached =
                    idempotencyCache.get(cacheKey);

            if (cached != null) {

                // Same key with a different body is a conflict.
                if (!cached.requestBody().equals(body)) {

                    send(exchange, 409, """
                        {
                            "error": "Idempotency key conflict"
                        }
                        """);

                    return;
                }

                System.out.println(
                        "[CACHE] Authenticated duplicate detected"
                );

                send(exchange, 200, cached.responseBody());

                return;
            }

            JsonNode updatedBooking = mapper.readTree(body);

            bookings.put(id, updatedBooking);

            updateCount++;

            String response = mapper.writeValueAsString(
                    Map.of(
                            "bookingId", id,
                            "status", "UPDATED",
                            "booking", updatedBooking
                    )
            );

            idempotencyCache.put(
                    cacheKey,
                    new CachedUpdate(body, response)
            );

            System.out.println(
                    "[BOOKING] Booking updated successfully"
            );

            System.out.println(
                    "[CACHE] Idempotency response stored"
            );

            send(exchange, 200, response);

            return;
        }

        send(exchange, 404, """
            {"error": "Endpoint not found"}
            """);
    }

    private void send(
            HttpExchange exchange,
            int statusCode,
            String body
    ) throws IOException {

        byte[] bytes = body.getBytes(
                StandardCharsets.UTF_8
        );

        exchange.getResponseHeaders().set(
                "Content-Type", "application/json"
        );

        exchange.sendResponseHeaders(
                statusCode, bytes.length
        );

        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    public String getBaseUrl() {

        return "http://127.0.0.1:"
                + server.getAddress().getPort();
    }

    public String getAuthToken() {
        return authToken;
    }

    public synchronized int getUpdateCount() {
        return updateCount;
    }

    public long getReplayArrivalNanos() {
        return replayArrivalNanos;
    }

    public String getReplayBody() {
        return replayBody;
    }

    public String getReplayKey() {
        return replayKey;
    }

    public boolean isReplayAuthMissing() {
        return replayAuthMissing;
    }

    @Override
    public void close() {

        server.stop(0);

        System.out.println(
                "[SERVER] Booking API stopped"
        );
    }
}
