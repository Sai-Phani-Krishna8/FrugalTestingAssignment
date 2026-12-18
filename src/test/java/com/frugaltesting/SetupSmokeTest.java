package com.frugaltesting;

import com.microsoft.playwright.*;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class SetupSmokeTest {

    @Test
    void verifyPlaywright() {

        Playwright.CreateOptions options =
                new Playwright.CreateOptions()
                        .setEnv(Map.of(
                                "PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1"
                        ));

        try (Playwright playwright = Playwright.create(options)) {

            Browser browser = playwright.chromium()
                    .launch(new BrowserType.LaunchOptions()
                            .setHeadless(false));

            Page page = browser.newPage();

            page.setContent("""
                    <html>
                        <head>
                            <title>Setup Successful</title>
                        </head>
                        <body>
                            <h1>Playwright is working!</h1>
                        </body>
                    </html>
                    """);

            assertEquals("Setup Successful", page.title());

            System.out.println("PASS: Playwright configured");

            browser.close();
        }
    }
}