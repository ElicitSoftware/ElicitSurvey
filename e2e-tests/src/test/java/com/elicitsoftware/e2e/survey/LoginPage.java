package com.elicitsoftware.e2e.survey;

import com.elicitsoftware.e2e.PageObject;
import com.microsoft.playwright.Page;

/**
 * MainView (Survey UC-001). A survey's login is at its own address, {@code /<survey path>}, and an
 * invitation link is {@code /<survey path>/<access code>} (BR-022); the page shows the access
 * code field and nothing about which surveys are installed. Tests open a survey through
 * {@link #addressOf(String, String)}.
 */
public class LoginPage extends PageObject {

    public LoginPage(Page page) {
        super(page);
    }

    /**
     * The path a survey gets from its name where none was entered: Author makes it when the
     * survey is created, and Admin's import makes the same one for a definition file that
     * carries none (Author UC-004 BR-006, Admin UC-014 BR-202). Lower case, every run of other
     * characters as one {@code -}.
     */
    public static String pathOf(String surveyName) {
        return surveyName.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
    }

    /** The invitation link of a respondent, relative to the Survey application's root. */
    public static String addressOf(String surveyName, String accessCode) {
        return "/" + pathOf(surveyName) + "/" + accessCode;
    }

    /** Waits until Vaadin has rendered the login form (the access-code field is its fixed anchor). */
    public void waitUntilLoaded() {
        input("login-access-code-field").waitFor();
    }

    /** Logs in on the page that is open: a survey's own address, or the root. */
    public void loginWithAccessCode(String accessCode) {
        // Vaadin renders the form after page load, and an invitation link fills the field on
        // the server: wait for the field, then type the code over whatever it holds.
        input("login-access-code-field").waitFor();
        input("login-access-code-field").fill(accessCode);
        submit();
    }

    private void submit() {
        clickAfterFill(byId("login-button"));
        // A valid access code triggers a server round trip that navigates to /section or
        // /report -- wait for it rather than letting the caller read page.url() before it happens.
        page.waitForURL(url -> url.matches(".*/(section|report)([?#].*)?"));
    }
}
