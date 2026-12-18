package com.frugaltesting.q1;

import com.microsoft.playwright.Page;

import java.util.Map;

public class StatePoller {

    public void install(Page page) {

        page.addInitScript("""
            (() => {

                if (location.pathname !== "/") return;

                window.__probe = {
                    phases: [],
                    readyToClickMs: null,
                    doubleClickIntervalMs: null,
                    detachedAfterClick: false,
                    complete: false
                };

                const probe = window.__probe;

                function record(phase) {

                    if (!probe.phases.includes(phase)) {

                        probe.phases.push(phase);

                        console.log("STATE POLL: " + phase);
                    }
                }

                function poll() {

                    const grid =
                        document.getElementById("products");

                    if (grid) {

                        const busy =
                            grid.getAttribute("aria-busy");

                        const skeletonExists =
                            grid.querySelector(".skeleton")
                            !== null;

                        if (busy === "true") {
                            record("BUSY");
                        }

                        if (busy === "true" && skeletonExists) {
                            record("SKELETON");
                        }

                        if (
                            busy === "false" &&
                            !skeletonExists &&
                            probe.phases.includes("SKELETON")
                        ) {

                            record("READY");

                            const target =
                                document.getElementById("size-m");

                            if (target) {

                                window.__staleSize = target;

                                const firstClick =
                                    performance.now();

                                probe.readyToClickMs =
                                    firstClick -
                                    window.skeletonRemovedAt;

                                target.dispatchEvent(
                                    new MouseEvent("click", {
                                        bubbles: true,
                                        detail: 1
                                    })
                                );

                                probe.detachedAfterClick =
                                    !target.isConnected;

                                const secondClick =
                                    performance.now();

                                target.dispatchEvent(
                                    new MouseEvent("click", {
                                        bubbles: true,
                                        detail: 2
                                    })
                                );

                                target.dispatchEvent(
                                    new MouseEvent("dblclick", {
                                        bubbles: true,
                                        detail: 2
                                    })
                                );

                                probe.doubleClickIntervalMs =
                                    secondClick - firstClick;

                                console.log(
                                    "RACE: first click after "
                                    + probe.readyToClickMs
                                    + " ms"
                                );

                                console.log(
                                    "RACE: click interval "
                                    + probe.doubleClickIntervalMs
                                    + " ms"
                                );

                                probe.complete = true;

                                return;
                            }
                        }
                    }

                    requestAnimationFrame(poll);
                }

                requestAnimationFrame(poll);

            })();
            """);
    }

    public Map<?, ?> waitForCompletion(Page page) {

        page.waitForFunction(
                "() => window.__probe?.complete === true",
                null,
                new Page.WaitForFunctionOptions()
                        .setTimeout(15000)
        );

        return (Map<?, ?>) page.evaluate(
                "() => window.__probe"
        );
    }
}