package com.frugaltesting.common;

import com.microsoft.playwright.*;

import java.util.Map;

public class BrowserFactory {

    public static Playwright createPlaywright() {

        return Playwright.create(
                new Playwright.CreateOptions()
                        .setEnv(Map.of(
                                "PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1"
                        ))
        );
    }

    public static Browser launchBrowser(Playwright playwright) {

        return playwright.chromium().launch(
                new BrowserType.LaunchOptions()
                        .setHeadless(false)
        );
    }
}