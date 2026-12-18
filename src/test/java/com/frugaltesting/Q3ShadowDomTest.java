package com.frugaltesting;

import com.frugaltesting.common.BrowserFactory;
import com.frugaltesting.q3.ShadowDomServer;

import com.microsoft.playwright.*;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import java.nio.file.Files;
import java.nio.file.Paths;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class Q3ShadowDomTest {

    @Test
    void testDynamicShadowDomTraversal() throws Exception {

        System.out.println(
                "========== Q3 SHADOW DOM TEST START =========="
        );

        try (
                ShadowDomServer server = new ShadowDomServer();
                Playwright playwright =
                        BrowserFactory.createPlaywright();
                Browser browser =
                        BrowserFactory.launchBrowser(playwright)
        ) {

            Page page = browser.newPage();

            page.onConsoleMessage(message -> {

                System.out.println(
                        "[BROWSER] " + message.text()
                );
            });

            String bootstrap = readResource(
                    "/q3/shadow-bootstrap.js"
            );

            String locator = readResource(
                    "/q3/shadow-locator.js"
            );

            // Install instrumentation BEFORE application scripts.

            page.addInitScript(bootstrap);

            page.navigate(server.getBaseUrl());

            waitForSandbox(page);

            // Verify the outer shadow root really is closed.

            boolean closedRootVerified =
                    (Boolean) page.evaluate("""
                    () => document
                        .querySelector("main-application")
                        .shadowRoot === null
                    """);

            assertTrue(
                    closedRootVerified,
                    "Outer shadow root must remain closed"
            );

            System.out.println(
                    "[PASS] Closed shadow-root boundary verified"
            );

            // FIRST EXECUTION

            Map<?, ?> firstResult =
                    executeLocator(page, locator);

            validateResult(firstResult);

            String firstId =
                    firstResult.get("targetId").toString();

            String firstQa =
                    firstResult.get("dynamicQa").toString();

            System.out.println(
                    "[RUN 1] Dynamic ID: " + firstId
            );

            System.out.println(
                    "[RUN 1] Dynamic data-qa: " + firstQa
            );

            System.out.println(
                    "[RUN 1] Status: "
                            + firstResult.get("statusAfter")
            );

            Files.createDirectories(
                    Paths.get("evidence/q3")
            );

            page.screenshot(
                    new Page.ScreenshotOptions()
                            .setPath(
                                    Paths.get("evidence/q3/first-run.png")
                            )
            );

            // SECOND EXECUTION AFTER PAGE RELOAD

            page.reload();

            waitForSandbox(page);

            Map<?, ?> secondResult =
                    executeLocator(page, locator);

            validateResult(secondResult);

            String secondId =
                    secondResult.get("targetId").toString();

            String secondQa =
                    secondResult.get("dynamicQa").toString();

            System.out.println(
                    "[RUN 2] Dynamic ID: " + secondId
            );

            System.out.println(
                    "[RUN 2] Dynamic data-qa: " + secondQa
            );

            System.out.println(
                    "[RUN 2] Status: "
                            + secondResult.get("statusAfter")
            );

            // Verify that the identifiers genuinely changed.

            assertNotEquals(firstId, secondId);

            assertNotEquals(firstQa, secondQa);

            assertEquals(
                    firstResult.get("accessibleName"),
                    secondResult.get("accessibleName")
            );

            assertEquals(
                    firstResult.get("traversalPath"),
                    secondResult.get("traversalPath")
            );

            System.out.println(
                    "[PASS] IDs changed after page refresh"
            );

            System.out.println(
                    "[PASS] Same semantic locator worked again"
            );

            page.screenshot(
                    new Page.ScreenshotOptions()
                            .setPath(
                                    Paths.get("evidence/q3/second-run.png")
                            )
            );

            System.out.println(
                    "========== ALL Q3 ASSERTIONS PASSED =========="
            );
        }
    }

    private void waitForSandbox(Page page) {

        page.waitForFunction(
                "() => window.__fixtureReady === true",
                null,
                new Page.WaitForFunctionOptions()
                        .setTimeout(10000)
        );
    }

    private Map<?, ?> executeLocator(
            Page page,
            String locator
    ) {

        return (Map<?, ?>) page.evaluate(locator);
    }

    private void validateResult(Map<?, ?> result) {

        assertEquals(
                Boolean.TRUE,
                result.get("found")
        );

        assertEquals(
                1,
                ((Number) result.get("candidateCount")).intValue()
        );

        assertEquals(
                "button",
                result.get("role")
        );

        assertEquals(
                "Authorize Ledger",
                result.get("accessibleName")
        );

        assertEquals(
                List.of(
                        "document",
                        "closed shadow: main-application",
                        "open shadow: payment-gateway",
                        "same-origin iframe"
                ),
                result.get("traversalPath")
        );

        assertEquals(
                "Awaiting authorization",
                result.get("statusBefore")
        );

        assertEquals(
                "Ledger authorized successfully",
                result.get("statusAfter")
        );

        assertEquals(
                "true",
                result.get("pressedAfter")
        );

        System.out.println(
                "[PASS] Unique accessibility target validated"
        );

        System.out.println(
                "[PASS] Closed root, open root and iframe traversed"
        );

        System.out.println(
                "[PASS] ARIA live-region state transition verified"
        );
    }

    private String readResource(String path) throws Exception {

        try (InputStream input =
                     getClass().getResourceAsStream(path)) {

            if (input == null) {

                throw new IllegalStateException(
                        "Resource not found: " + path
                );
            }

            return new String(
                    input.readAllBytes(),
                    StandardCharsets.UTF_8
            );
        }
    }
}
