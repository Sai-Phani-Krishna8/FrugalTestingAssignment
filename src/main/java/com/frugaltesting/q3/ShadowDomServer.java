package com.frugaltesting.q3;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;

public class ShadowDomServer implements AutoCloseable {

    private final HttpServer server;

    public ShadowDomServer() throws IOException {

        server = HttpServer.create(
                new InetSocketAddress("127.0.0.1", 0), 0
        );

        server.createContext("/", exchange -> {

            try (InputStream input =
                         getClass().getResourceAsStream(
                                 "/q3/shadow-demo.html"
                         )) {

                if (input == null) {

                    exchange.sendResponseHeaders(404, -1);
                    exchange.close();

                    return;
                }

                byte[] content = input.readAllBytes();

                exchange.getResponseHeaders().set(
                        "Content-Type",
                        "text/html; charset=UTF-8"
                );

                exchange.sendResponseHeaders(
                        200, content.length
                );

                try (var output =
                             exchange.getResponseBody()) {

                    output.write(content);
                }
            }
        });

        server.start();

        System.out.println(
                "[SERVER] Shadow DOM sandbox running at "
                        + getBaseUrl()
        );
    }

    public String getBaseUrl() {

        return "http://127.0.0.1:"
                + server.getAddress().getPort();
    }

    @Override
    public void close() {

        server.stop(0);

        System.out.println("[SERVER] Shadow DOM server stopped");
    }
}