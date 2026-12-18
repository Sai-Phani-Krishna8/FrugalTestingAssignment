package com.frugaltesting.q1;

import com.microsoft.playwright.*;

public class ClickCircuitBreaker {

    private static final int MAX_RETRIES = 3;

    public boolean recover(Page page) {

        ElementHandle staleHandle =
                page.evaluateHandle(
                        "() => window.__staleSize"
                ).asElement();

        if (staleHandle == null) {

            throw new IllegalStateException(
                    "No stale size-selector handle captured"
            );
        }

        try {

            staleHandle.dblclick(
                    new ElementHandle.DblclickOptions()
                            .setTimeout(500)
            );

            throw new AssertionError(
                    "Expected a detached-element exception"
            );

        } catch (PlaywrightException e) {

            boolean detached = (Boolean) page.evaluate(
                    "() => !window.__staleSize.isConnected"
            );

            if (!detached) {
                throw e;
            }

            System.out.println(
                    "[CIRCUIT BREAKER] CLOSED -> OPEN"
            );

            System.out.println(
                    "[RACE DETECTED] " + e.getMessage()
            );

        } finally {
            staleHandle.dispose();
        }

        for (int attempt = 1;
             attempt <= MAX_RETRIES;
             attempt++) {

            try {

                System.out.println(
                        "[CIRCUIT BREAKER] HALF_OPEN - Attempt "
                                + attempt
                );

                // Reacquire the element from the current DOM.
                Locator fresh = page.locator("#size-m");

                fresh.click(
                        new Locator.ClickOptions()
                                .setTimeout(1000)
                );

                if (
                        "true".equals(
                                fresh.getAttribute("aria-pressed")
                        )
                ) {

                    System.out.println(
                            "[CIRCUIT BREAKER] CLOSED - Recovered"
                    );

                    return true;
                }

            } catch (PlaywrightException e) {

                System.out.println(
                        "[RETRY FAILED] " + e.getMessage()
                );
            }
        }

        System.err.println(
                "[CIRCUIT BREAKER] OPEN - Retry budget exhausted"
        );

        return false;
    }
}