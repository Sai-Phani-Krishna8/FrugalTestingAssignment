package com.frugaltesting.q1;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public class MarketplaceServer implements AutoCloseable {

    private final HttpServer server;

    public MarketplaceServer() throws IOException {

        server = HttpServer.create(
                new InetSocketAddress("127.0.0.1", 0), 0
        );

        server.createContext("/", exchange ->
                serveFile(exchange, "/q1/marketplace.html")
        );

        server.createContext("/cart", exchange ->
                serveFile(exchange, "/q1/cart.html")
        );

        server.createContext("/api/products", exchange -> {

            String products = """
                [
                    {
                        "id": 101,
                        "name": "Premium Cotton T-Shirt",
                        "price": 799
                    },
                    {
                        "id": 102,
                        "name": "Classic Denim Jacket",
                        "price": 1499
                    },
                    {
                        "id": 103,
                        "name": "Running Sneakers",
                        "price": 2499
                    }
                ]
                """;

            respond(exchange, products, "application/json");
        });

        server.createContext("/api/cart/update", exchange -> {

            exchange.getRequestBody().readAllBytes();

            String response = """
                {
                    "quantity": 2,
                    "price": 1598
                }
                """;

            respond(exchange, response, "application/json");
        });

        server.start();

        System.out.println(
                "[SERVER] Marketplace running at " + getBaseUrl()
        );
    }

    public String getBaseUrl() {

        return "http://127.0.0.1:"
                + server.getAddress().getPort();
    }

    private void serveFile(
            HttpExchange exchange,
            String resource
    ) throws IOException {

        try (InputStream input =
                     getClass().getResourceAsStream(resource)) {

            if (input == null) {
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
                return;
            }

            String html = new String(
                    input.readAllBytes(),
                    StandardCharsets.UTF_8
            );

            respond(exchange, html, "text/html; charset=UTF-8");
        }
    }

    private void respond(
            HttpExchange exchange,
            String body,
            String contentType
    ) throws IOException {

        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type", contentType
        );

        exchange.sendResponseHeaders(200, bytes.length);

        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    @Override
    public void close() {

        server.stop(0);

        System.out.println("[SERVER] Marketplace stopped");
    }
}