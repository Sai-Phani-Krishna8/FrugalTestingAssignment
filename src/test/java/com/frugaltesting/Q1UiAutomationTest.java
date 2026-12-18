package com.frugaltesting;

import com.frugaltesting.common.BrowserFactory;
import com.frugaltesting.q1.*;

import com.microsoft.playwright.*;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Paths;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class Q1UiAutomationTest {

    @Test
    void testDynamicMarketplace() throws Exception {

        System.out.println(
                "========== Q1 AUTOMATION START =========="
        );

        try (
                MarketplaceServer server = new MarketplaceServer();
                Playwright playwright = BrowserFactory.createPlaywright();
                Browser browser = BrowserFactory.launchBrowser(playwright)
        ) {

            Page page = browser.newPage();

            List<String> browserLogs = new ArrayList<>();

            page.onConsoleMessage(message -> {

                browserLogs.add(message.text());

                System.out.println(
                        "[BROWSER] " + message.text()
                );
            });

            NetworkInterceptor interceptor =
                    new NetworkInterceptor();

            interceptor.register(page);

            StatePoller poller = new StatePoller();

            poller.install(page);

            // 1. Open marketplace.
            page.navigate(server.getBaseUrl());

            // 2. Wait for asynchronous state transitions.
            Map<?, ?> probe = poller.waitForCompletion(page);

            assertTrue(interceptor.isListingsIntercepted());

            assertTrue(
                    interceptor.getInjectedDelay() >= 3000 &&
                            interceptor.getInjectedDelay() <= 6000
            );

            assertTrue(
                    interceptor.getActualDelay() >=
                            interceptor.getInjectedDelay()
            );

            assertEquals(
                    List.of("BUSY", "SKELETON", "READY"),
                    probe.get("phases")
            );

            System.out.println(
                    "[PASS] Network delay and state transitions"
            );

            // 3. Validate rapid double-click.
            double firstClickMs =
                    ((Number) probe.get("readyToClickMs"))
                            .doubleValue();

            double intervalMs =
                    ((Number) probe.get("doubleClickIntervalMs"))
                            .doubleValue();

            assertTrue(
                    firstClickMs >= 0 &&
                            intervalMs >= 0 &&
                            firstClickMs + intervalMs <= 100,
                    "Double-click exceeded 100 ms window"
            );

            assertEquals(
                    Boolean.TRUE,
                    probe.get("detachedAfterClick")
            );

            System.out.println(
                    "[PASS] Double-click executed within 100 ms"
            );

            // 4. Recover from stale element.
            ClickCircuitBreaker circuitBreaker =
                    new ClickCircuitBreaker();

            assertTrue(circuitBreaker.recover(page));

            assertEquals(
                    "true",
                    page.locator("#size-m")
                            .getAttribute("aria-pressed")
            );

            System.out.println(
                    "[PASS] Stale element recovery successful"
            );

            Files.createDirectories(
                    Paths.get("evidence/q1")
            );

            page.screenshot(
                    new Page.ScreenshotOptions()
                            .setPath(
                                    Paths.get("evidence/q1/catalogue.png")
                            )
            );

            // 5. Add product and navigate to cart.
            page.locator("#add-to-cart").click();

            page.waitForURL("**/cart");

            assertEquals(
                    "Premium Cotton T-Shirt",
                    page.locator("#product-name").innerText()
            );

            assertEquals(
                    "M",
                    page.locator("#size").innerText()
            );

            assertEquals(
                    "1",
                    page.locator("#quantity").innerText()
            );

            // 6. Trigger corrupted API response.
            page.locator("#update-quantity").click();

            // 7. Wait for explicit client-side error state.
            page.waitForFunction("""
                () => document.querySelector("#cart")
                    ?.dataset.state === "error"
                """,
                    null,
                    new Page.WaitForFunctionOptions()
                            .setTimeout(10000)
            );

            assertTrue(interceptor.isCartCorrupted());

            assertTrue(
                    page.locator("#error-boundary").isVisible()
            );

            assertTrue(
                    page.locator("#error-boundary")
                            .innerText()
                            .contains("Invalid cart response detected")
            );

            // 8. Ensure previous valid state is preserved.
            assertEquals(
                    "1",
                    page.locator("#quantity").innerText()
            );

            assertEquals(
                    "799",
                    page.locator("#price").innerText()
            );

            // 9. Confirm corrupted payload reached browser.
            assertTrue(
                    browserLogs.stream().anyMatch(
                            log -> log.contains("CART RESPONSE RECEIVED")
                                    && log.contains("1.5")
                                    && log.contains("INVALID")
                                    && log.contains("fault=cart-corruption")
                    )
            );

            assertTrue(
                    browserLogs.stream().anyMatch(
                            log -> log.contains("ERROR BOUNDARY MOUNTED")
                    )
            );

            page.screenshot(
                    new Page.ScreenshotOptions()
                            .setPath(
                                    Paths.get("evidence/q1/cart-error.png")
                            )
            );

            System.out.println(
                    "[PASS] Corrupted payload injection confirmed"
            );

            System.out.println(
                    "[PASS] Error boundary rendered successfully"
            );

            System.out.println(
                    "[PASS] Previous valid cart state preserved"
            );

            System.out.println(
                    "========== ALL Q1 ASSERTIONS PASSED =========="
            );
        }
    }
}