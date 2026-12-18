package com.frugaltesting.q1;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import com.microsoft.playwright.*;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

public class NetworkInterceptor {

    private int injectedDelay;
    private long actualDelay;

    private boolean listingsIntercepted;
    private boolean cartCorrupted;

    public void register(Page page) {

        page.route("**/api/products", route -> {

            APIResponse original = route.fetch();

            injectedDelay = ThreadLocalRandom.current()
                    .nextInt(3000, 6001);

            System.out.println(
                    "[NETWORK] Product listing response intercepted"
            );

            System.out.println(
                    "[NETWORK] Injecting delay: "
                            + injectedDelay + " ms"
            );

            long start = System.nanoTime();

            // Deliberate network fault injection,
            // not a UI synchronization wait.
            CompletableFuture.runAsync(
                    () -> {},
                    CompletableFuture.delayedExecutor(
                            injectedDelay,
                            TimeUnit.MILLISECONDS
                    )
            ).join();

            actualDelay = TimeUnit.NANOSECONDS.toMillis(
                    System.nanoTime() - start
            );

            route.fulfill(
                    new Route.FulfillOptions()
                            .setResponse(original)
            );

            listingsIntercepted = true;

            System.out.println(
                    "[NETWORK] Response fulfilled after "
                            + actualDelay + " ms"
            );
        });

        page.route("**/api/cart/update", route -> {

            APIResponse original = route.fetch();

            String originalBody = original.text();

            try {

                ObjectMapper mapper = new ObjectMapper();

                ObjectNode modified =
                        (ObjectNode) mapper.readTree(originalBody);

                modified.put("quantity", 1.5);
                modified.put("price", "INVALID");

                String corruptedBody = modified.toString();

                System.out.println(
                        "[MUTATION] Original: " + originalBody
                );

                System.out.println(
                        "[MUTATION] Injected: " + corruptedBody
                );

                route.fulfill(
                        new Route.FulfillOptions()
                                .setResponse(original)
                                .setHeaders(Map.of(
                                        "content-type", "application/json",
                                        "x-test-fault", "cart-corruption"
                                ))
                                .setBody(corruptedBody)
                );

                cartCorrupted = true;

                System.out.println(
                        "[MUTATION] Corrupted response fulfilled"
                );

            } catch (Exception e) {

                throw new RuntimeException(
                        "Payload mutation failed", e
                );
            }
        });
    }

    public int getInjectedDelay() {
        return injectedDelay;
    }

    public long getActualDelay() {
        return actualDelay;
    }

    public boolean isListingsIntercepted() {
        return listingsIntercepted;
    }

    public boolean isCartCorrupted() {
        return cartCorrupted;
    }
}