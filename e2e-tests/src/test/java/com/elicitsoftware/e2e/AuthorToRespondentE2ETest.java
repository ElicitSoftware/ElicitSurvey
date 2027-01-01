package com.elicitsoftware.e2e;

import com.elicitsoftware.e2e.admin.KeycloakLoginHelper;
import com.elicitsoftware.e2e.admin.DepartmentsPage;
import com.elicitsoftware.e2e.admin.RegisterPage;
import com.elicitsoftware.e2e.admin.SearchPage;
import com.elicitsoftware.e2e.admin.SurveyApplyPage;
import com.elicitsoftware.e2e.author.DesignerPage;
import com.elicitsoftware.e2e.author.ReportsPage;
import com.elicitsoftware.e2e.author.SurveyEditorPage;
import com.elicitsoftware.e2e.author.SurveysPage;
import com.elicitsoftware.e2e.survey.LoginPage;
import com.elicitsoftware.e2e.survey.ReportPage;
import com.elicitsoftware.e2e.survey.ReviewPage;
import com.elicitsoftware.e2e.survey.SectionPage;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The full authoring-to-respondent story across all three apps: an author designs a brand-new
 * survey in Author and exports it as a {@code .esurvey} file; an administrator applies that file
 * in Admin and registers a respondent against the new survey; the respondent enters Survey with
 * the generated access code, answers and finishes; and Admin shows them as Finished.
 *
 * <p>The survey is the smallest one that can be exported and completed: one step, one section,
 * one required-free TEXT question, no reports, no rules. Every run creates a survey with a
 * unique name (Author's and Admin's survey names are unique), so the test is repeatable against
 * the same stack; it leaves those surveys behind, since neither app offers a delete.</p>
 *
 * <p>Traceability: Author UC-001 (sign in), UC-003 (create survey), UC-006 (open), UC-016 (add
 * step), UC-015 (add section), UC-011 (add question), UC-004 (edit details -- initial display
 * key), UC-007 (validation), UC-008 (export). Admin UC-001, UC-018 (apply survey definition),
 * UC-003 (register a subject, on the newly applied survey), UC-002 (search, twice). Survey
 * UC-001 (enter via access code, choosing the survey), UC-002, UC-003, UC-004, UC-005, UC-006.</p>
 */
class AuthorToRespondentE2ETest extends E2ETestBase {

    private static final String PREVIEW_BASE_URL = System.getProperty("preview.baseUrl", "http://localhost:8085");

    private static final Pattern SURVEY_KEY_LINE = Pattern.compile("(?m)^# survey_key: (\\S+)$");

    @Test
    void authoredSurveyIsAppliedRegisteredAndTaken() throws IOException {
        String uniqueSuffix = String.valueOf(System.nanoTime());
        String surveyName = "E2E Survey " + uniqueSuffix;
        String surveyTitle = "E2E Survey";

        // --- Author -------------------------------------------------------------------------
        // 1. Author UC-001: sign in through Keycloak as the author user (client role survey_author).
        openAuthor("/");
        new KeycloakLoginHelper(page).login(AUTHOR_USERNAME, AUTHOR_PASSWORD);
        SurveysPage surveysPage = new SurveysPage(page);
        surveysPage.waitUntilLoaded();

        // 2. Author UC-003 / UC-006: create the survey and open it to learn its id.
        surveysPage.createSurvey(surveyName, surveyTitle);
        int authorSurveyId = surveysPage.openSurvey(surveyName);

        // 3. Author UC-016 / UC-015 / UC-011: one step, one section, one text question.
        openAuthor("/survey/" + authorSurveyId + "/design");
        DesignerPage designer = new DesignerPage(page);
        designer.addStep("Welcome");
        designer.addSectionToFirstStep("Basics");
        designer.addTextQuestionToFirstSection("What is your favorite color?");

        // 3b. Author UC-016: the board's insertion bars must be droppable. The steps above went in
        //     through the menus, which is what the rest of this suite does, and that hides a whole
        //     class of breakage: a bar the board's layout has collapsed to zero width swallows
        //     every palette drag silently, and the server-side view test cannot see it because it
        //     calls the drop listener directly. Measure the bars instead.
        List<DesignerPage.DropZoneBox> stepZones = designer.dropZones("step");
        assertEquals(2, stepZones.size(), "expected an insertion bar above and below the one step, got " + stepZones);
        assertTrue(designer.dropZones().stream().allMatch(DesignerPage.DropZoneBox::droppable),
                "every insertion bar on the board must be a real drop target, but it shows " + designer.dropZones());

        // 3c. Author UC-019: a rule is dropped on the question it reads from, so a rule drag must
        //     light the question rows -- and must not light the insertion bars, which turn it away.
        DesignerPage.DragHighlight ruleDrag = designer.highlightWhileDraggingRule("SHOW");
        assertTrue(ruleDrag.questionRowsLit(), "dragging a rule glyph must light the question rows");
        assertFalse(ruleDrag.insertionBarsLit(), "an insertion bar cannot take a rule, so it must stay dark");
        //     Author UC-006 BR-007 (Author #133): and nothing that turns a rule away may take it --
        //     drop effect "none" is no hover highlight, a not-allowed pointer and no drop.
        assertEquals("move", ruleDrag.rowDropEffect(), "a question row takes the rule");
        assertEquals("none", ruleDrag.stepBarDropEffect(), "an insertion bar between steps must refuse a rule");
        assertEquals("none", ruleDrag.laneHeaderDropEffect(), "a step lane must refuse a rule");
        assertEquals("none", ruleDrag.cardHeaderDropEffect(), "a section card must refuse a rule");

        // 4. Author UC-004 / UC-007: point the survey at its first section, then expect a clean
        //    validation panel -- Export is disabled while any error remains.
        openAuthor("/survey/" + authorSurveyId);
        SurveyEditorPage editor = new SurveyEditorPage(page);
        editor.setInitialDisplayKey(SurveyEditorPage.firstSectionDisplayKey(authorSurveyId));
        assertTrue(editor.isReadyToExport(), "expected no validation findings but got:\n" + editor.validationText());

        // 4b. Author UC-049 / UC-048: mark the question for the respondent report, then remove the
        //     built-in respondent report every new survey starts with. The mark travels in the
        //     file (report_items) and Admin installs it; with no report service listed, Survey
        //     shows this survey no report page at all (Survey UC-005 BR-014, asserted in step 12).
        openAuthor("/survey/" + authorSurveyId + "/reports");
        ReportsPage reportsPage = new ReportsPage(page);
        reportsPage.waitUntilLoaded();
        assertTrue(reportsPage.listsTheBuiltInReport(), "UC-048 BR-001: a new survey starts with the built-in report");
        reportsPage.markForRespondentReport("What is your favorite color?", "Favorite color");
        assertEquals(1, reportsPage.markCount(), "UC-049 step 4: the mark is listed on the Respondent tab");

        // 4c. Author UC-028: the preview is issued. Preview in Survey opens the preview Survey at
        //     this survey's path with a new respondent's access code filled in, and that code
        //     gets in; a code typed at the preview is refused, because the preview registers
        //     nobody itself (BR-003).
        Page preview = reportsPage.openPreview();
        assertTrue(preview.url().startsWith(PREVIEW_BASE_URL + "/"), "the preview opens at its browser address: " + preview.url());
        String issuedCode = new LoginPage(preview).loginWithTheCodeFromTheLink();
        assertEquals(12, issuedCode.length(), "UC-028 BR-001: a 12-character access code");
        assertTrue(preview.url().contains("/section"), "the issued code signs in: " + preview.url());
        preview.close();
        // A browser of its own: this one is signed in to the preview now, and Survey continues a
        // session it has for the survey an address names (Survey UC-001 A5).
        com.microsoft.playwright.BrowserContext stranger = context.browser().newContext();
        Page typed = stranger.newPage();
        typed.navigate(PREVIEW_BASE_URL + "/" + LoginPage.pathOf(surveyName));
        new LoginPage(typed).attemptAccessCode("typed" + (uniqueSuffix.length() > 7 ? uniqueSuffix.substring(uniqueSuffix.length() - 7) : uniqueSuffix));
        typed.waitForTimeout(2000);
        assertFalse(typed.url().matches(".*/(section|report)([?#].*)?"), "UC-028 A4: a typed code is refused: " + typed.url());
        stranger.close();

        reportsPage.removeBuiltInReport();
        assertFalse(reportsPage.listsTheBuiltInReport(), "UC-048 A3: the built-in report goes like any other");

        // 5. Author UC-008: back on the editor (the Reports page is its own route), export the
        //    definition and keep the downloaded .esurvey file.
        openAuthor("/survey/" + authorSurveyId);
        editor.waitUntilReadyToExport();
        Path downloadDir = Files.createTempDirectory("elicit-e2e-export");
        Path elicitFile = editor.export("E2E initial publication", downloadDir);
        assertTrue(elicitFile.getFileName().toString().endsWith(".esurvey"), elicitFile.toString());
        String definition = Files.readString(elicitFile, StandardCharsets.UTF_8);
        assertTrue(definition.startsWith("# ELICIT_SURVEY_EXPORT_V1"), "unexpected export header");
        assertTrue(definition.contains("# survey_name: " + surveyName), "export should carry the survey name");
        assertTrue(definition.contains("# questions: 1"), "export should carry the single question");
        assertTrue(definition.contains("# reports: 0"), "UC-048 BR-006: the removed built-in report is gone from the file");
        assertTrue(definition.contains("# report_items: 1"), "UC-008 BR-006: the mark travels in the file");
        assertTrue(definition.contains("|RESPONDENT|") && definition.contains("|Favorite color|"), "the mark's report and label");
        Matcher keyMatcher = SURVEY_KEY_LINE.matcher(definition);
        assertTrue(keyMatcher.find(), "export should carry the survey key");
        String surveyKey = keyMatcher.group(1);

        // --- Admin --------------------------------------------------------------------------
        // A fresh browser context: the author's Keycloak SSO session must not leak into Admin.
        resetBrowserContext();

        // 6. Admin UC-001: sign in as the administrator.
        openAdmin("/");
        new KeycloakLoginHelper(page).login(ADMIN_USERNAME, ADMIN_PASSWORD);
        // Admin UC-028: a fresh database seeds no department, and the console blocks until one exists.
        bootstrapDepartment();

        // 7. Admin UC-018: apply the exported definition -- it must install as a *new* survey.
        openAdmin("/survey-apply");
        String applyResult = new SurveyApplyPage(page).apply(elicitFile);
        assertTrue(applyResult.contains("New Survey Installed"), "unexpected apply outcome:\n" + applyResult);
        assertTrue(applyResult.contains(surveyKey), "apply dialog should echo the survey key:\n" + applyResult);
        assertTrue(applyResult.contains("report_items"), "Admin UC-014 BR-112: the mark was installed with the survey:\n" + applyResult);

        // 7b. Admin UC-006 BR-173: a new survey is in no department, so add it to this one.
        assertTrue(applyResult.contains("in no department yet"), "UC-018: the apply says so:\n" + applyResult);
        new DepartmentsPage(page).ensureSurvey(ADMIN_DEPARTMENT, surveyName);

        // 8. Admin UC-003: register a respondent on the newly installed survey.
        String firstName = "E2E";
        String lastName = "Authored" + uniqueSuffix;
        String email = "e2e.authored." + uniqueSuffix + "@example.org";
        openAdmin("/register");
        new RegisterPage(page).registerSubject(surveyName, ADMIN_DEPARTMENT, firstName, lastName, email);

        // 9. Admin UC-002: find them and capture the generated access code.
        openAdmin("/");
        SearchPage searchPage = new SearchPage(page);
        searchPage.searchByFirstAndLastName(firstName, lastName);
        assertEquals(1, searchPage.rowCount(), "expected exactly one matching subject after registration");
        String accessCode = searchPage.accessCodeAt(0);
        assertEquals("Not Started", searchPage.statusAt(0));

        // --- Survey -------------------------------------------------------------------------
        // 10. Survey UC-001: the invitation link names the survey by the path Author gave it.
        openSurvey(LoginPage.addressOf(surveyName, accessCode));
        new LoginPage(page).loginWithAccessCode(accessCode);
        assertTrue(page.url().contains("/section"), "expected to land on the survey's first section");

        // 11. Survey UC-002 / UC-003 / UC-004: answer the single section, review, finish.
        new SectionPage(page).answerSurveyUntilReview();
        assertTrue(page.url().contains("/review"), "expected to reach the review page");
        new ReviewPage(page).finish();
        assertTrue(page.url().contains("/report"), "expected to be routed to the report page");

        // 12. Survey UC-005 BR-014: the built-in report was removed in step 4b and nothing else is
        // listed, so the report page is a completion notice only -- no report cards and no Generate
        // PDF. (The PDF path is covered by RespondentJourneyE2ETest through the Family History Survey.)
        ReportPage reportPage = new ReportPage(page);
        assertThat(reportPage.completionNotice()).isVisible();
        assertThat(reportPage.generatePdfButton()).hasCount(0);

        // 13. Survey UC-006: log out.
        openSurvey("/logout");

        // --- Admin, again -------------------------------------------------------------------
        // 14. Admin UC-002: the respondent now shows as Finished.
        openAdmin("/");
        searchPage.searchByAccessCode(accessCode);
        assertEquals(1, searchPage.rowCount());
        assertEquals("Finished", searchPage.statusAt(0));

        openAdmin("/logout");
    }
}
