package com.elicitsoftware.e2e;

import com.elicitsoftware.e2e.admin.KeycloakLoginHelper;
import com.elicitsoftware.e2e.author.AccessSurveysPage;
import com.elicitsoftware.e2e.author.SurveysPage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Per-survey access in Author, across two accounts (Author #96, #201): a survey one author creates
 * is hidden from a second until an author administrator grants it, and then opens for them.
 *
 * <p>The realm's {@code author} holds {@code elicit_author}; its {@code admin} holds both
 * {@code elicit_author} and {@code elicit_author_admin}, so it plays the second author and the
 * author administrator. Both are added to Author's users when they sign in (UC-055 A1). Every run
 * creates a survey with a unique name and leaves it behind, as {@link AuthorToRespondentE2ETest}
 * does.</p>
 *
 * <p>Traceability: Author UC-003 (create survey) and UC-054 A2 (the creator is granted on it),
 * UC-053 (a survey is hidden from an author not granted on it: not listed, its address not
 * found), UC-054 steps 1-5 (an author administrator grants it), UC-006 (the grantee opens it).</p>
 */
class AuthorSurveyAccessE2ETest extends E2ETestBase {

    @Test
    void surveyIsHiddenFromASecondAuthorUntilGranted() {
        String surveyName = "E2E Access " + System.nanoTime();

        // 1. UC-003 / UC-054 A2: the author creates a survey and is its author.
        openAuthor("/");
        new KeycloakLoginHelper(page).login(AUTHOR_USERNAME, AUTHOR_PASSWORD);
        SurveysPage authorsList = new SurveysPage(page);
        authorsList.waitUntilLoaded();
        authorsList.createSurvey(surveyName, "E2E Access");
        int surveyId = authorsList.openSurvey(surveyName);

        // 2. A second author, in a browser of their own so the author's sign-in does not carry over.
        resetBrowserContext();
        openAuthor("/");
        new KeycloakLoginHelper(page).login(ADMIN_USERNAME, ADMIN_PASSWORD);
        SurveysPage secondList = new SurveysPage(page);
        secondList.waitUntilLoaded();

        // 3. UC-053: not granted, the survey is not in their list and its address finds nothing.
        assertFalse(secondList.hasSurvey(surveyName), "UC-053: an ungranted survey is not listed");
        openAuthor("/survey/" + surveyId);
        assertTrue(surveyNotFound(), "UC-053: an ungranted survey's address answers not found, but shows:\n"
                + page.locator("body").innerText());

        // 4. UC-054: as author administrator, Survey access lists the survey with its creator only.
        openAuthor("/access/surveys");
        AccessSurveysPage access = new AccessSurveysPage(page);
        access.waitUntilLoaded();
        assertEquals(AUTHOR_USERNAME, access.authorsOf(surveyName), "UC-054 A2: the creator is the survey's author");

        // 5. UC-054 steps 3-5: grant it to the second author; the list shows both.
        access.addAuthor(surveyName, ADMIN_USERNAME);
        String authors = access.authorsOf(surveyName);
        assertTrue(authors.contains(AUTHOR_USERNAME) && authors.contains(ADMIN_USERNAME),
                "UC-054 step 5: both authors are listed, got " + authors);

        // 6. UC-053 / UC-006: granted now, the second author finds the survey and opens it.
        openAuthor("/");
        secondList.waitUntilLoaded();
        assertTrue(secondList.hasSurvey(surveyName), "UC-053: a granted survey is listed");
        assertEquals(surveyId, secondList.openSurvey(surveyName), "UC-006: the granted survey opens");

        openAuthor("/logout");
    }

    /**
     * Whether Author answered the survey's address as not found (SurveyEditorView reroutes to
     * Vaadin's not-found error), rather than opening the survey's overview.
     */
    private boolean surveyNotFound() {
        page.waitForLoadState();
        page.waitForTimeout(1500);
        String body = page.locator("body").innerText();
        return body.contains("Could not navigate") || body.contains("No survey with id");
    }
}
