
() => {

    const visited = new Set();

    const candidates = [];

    function walk(root, path) {

        if (!root || visited.has(root)) {
            return;
        }

        visited.add(root);

        // Enumerate DOM elements without relying on
        // IDs, classes or absolute XPath expressions.

        for (const element of root.querySelectorAll("*")) {

            const role =
                element.getAttribute("role");

            const accessibleName =
                element.getAttribute("aria-label");

            // Match only stable accessibility semantics.

            if (
                role === "button" &&
                accessibleName === "Authorize Ledger" &&
                element.getAttribute("aria-pressed") === "false"
            ) {

                candidates.push({
                    element,
                    path: [...path]
                });
            }

            // Traverse an open Shadow DOM.

            if (element.shadowRoot) {

                walk(
                    element.shadowRoot,
                    [
                        ...path,
                        "open shadow: " + element.localName
                    ]
                );

            } else {

                // Retrieve explicitly instrumented closed root.

                const getClosedRoot =
                    element.ownerDocument.defaultView
                        ?.__testGetClosedRoot;

                const closedRoot =
                    getClosedRoot?.(element);

                if (closedRoot) {

                    walk(
                        closedRoot,
                        [
                            ...path,
                            "closed shadow: " + element.localName
                        ]
                    );
                }
            }

            // Traverse accessible same-origin iframe documents.

            if (element.tagName === "IFRAME") {

                try {

                    const frameDocument =
                        element.contentDocument;

                    if (frameDocument) {

                        walk(
                            frameDocument,
                            [...path, "same-origin iframe"]
                        );
                    }

                } catch (error) {

                    console.warn(
                        "Inaccessible iframe skipped"
                    );
                }
            }
        }
    }

    // Begin recursive traversal at the main document.

    walk(document, ["document"]);

    // Fail safely on missing or ambiguous targets.

    if (candidates.length !== 1) {

        throw new Error(
            "Expected one semantic target; found "
            + candidates.length
        );
    }

    const match = candidates[0];

    const target = match.element;

    const statusRegion =
        target.ownerDocument.querySelector(
            '[role="status"][aria-live="polite"]'
        );

    if (!statusRegion) {

        throw new Error(
            "Accessible status region not found"
        );
    }

    const before = statusRegion.textContent.trim();

    // IDs are captured only as test evidence,
    // never used to locate the element.

    const targetId = target.id;

    const dynamicQa = target.getAttribute("data-qa");

    console.log(
        "SEMANTIC TARGET FOUND: "
        + target.getAttribute("aria-label")
    );

    console.log(
        "TRAVERSAL PATH: "
        + match.path.join(" -> ")
    );

    // Simulate interaction with the sandbox button.

    target.click();

    const after = statusRegion.textContent.trim();

    return {
        found: true,
        candidateCount: candidates.length,
        targetId: targetId,
        dynamicQa: dynamicQa,
        role: target.getAttribute("role"),
        accessibleName: target.getAttribute("aria-label"),
        traversalPath: match.path,
        statusBefore: before,
        statusAfter: after,
        pressedAfter: target.getAttribute("aria-pressed")
    };
}
