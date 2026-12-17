package com.elicitsoftware.e2e.author;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/**
 * AccessSurveysView (Author UC-054) -- Access &gt; Survey access at {@code /access/surveys}, open
 * to {@code elicit_author_admin} only.
 *
 * <p>The grid lists every survey with its name, title and authors; clicking a row opens a dialog
 * titled "Authors of &lt;name&gt;" holding one multi-select combo box of the users Author knows.
 * Rows are found by their name cell, which Vaadin slots into the row from the light DOM, so the
 * row's other cells are read through the grid's slot structure (as the manual's capture script
 * does).</p>
 */
public class AccessSurveysPage extends AuthorPageObject {

    public AccessSurveysPage(Page page) {
        super(page);
    }

    /** Waits until the list has rendered (its "Only surveys with no authors" checkbox is fixed). */
    public void waitUntilLoaded() {
        page.locator("vaadin-checkbox:has(label:text-is(\"Only surveys with no authors\"))").waitFor();
        page.locator("vaadin-grid").first().waitFor();
    }

    /** The Authors cell of the survey named {@code surveyName}: comma-separated usernames, or "No authors". */
    public String authorsOf(String surveyName) {
        Object text = page.evaluate("name => {"
                + "  const cells = [...document.querySelectorAll('vaadin-grid-cell-content')];"
                + "  const cell = cells.find(c => c.textContent.trim() === name);"
                + "  if (!cell) return null;"
                + "  const grid = document.querySelector('vaadin-grid');"
                + "  const tr = grid.shadowRoot.querySelector(`slot[name=\"${cell.getAttribute('slot')}\"]`)?.closest('tr');"
                + "  if (!tr) return null;"
                + "  const names = [...tr.querySelectorAll('slot')].map(s => s.getAttribute('name'));"
                + "  const last = document.querySelector(`vaadin-grid-cell-content[slot=\"${names[names.length - 1]}\"]`);"
                + "  return last ? last.textContent.trim() : null;"
                + "}", surveyName);
        if (text == null) {
            throw new IllegalStateException("No row for survey " + surveyName + " on Survey access");
        }
        return (String) text;
    }

    /**
     * UC-054 steps 3-4: opens the survey's authors and adds {@code username} to them, keeping the
     * authors it already has, then saves.
     */
    public void addAuthor(String surveyName, String username) {
        page.locator("vaadin-grid-cell-content")
                .filter(new Locator.FilterOptions().setHasText(surveyName)).first().click();
        Locator dialog = dialog("Authors of " + surveyName);
        Locator input = dialog.locator("vaadin-multi-select-combo-box input");
        input.click();
        input.fill(username);
        // Labels read "username (Name)" once the provider has sent a name, so match the start.
        page.locator("vaadin-multi-select-combo-box-item")
                .filter(new Locator.FilterOptions().setHasText(username)).first().click();
        // A multi-select keeps its drop-down open after a pick; close it, but an Escape with the
        // drop-down already closed would close the dialog unsaved.
        if (dialog.locator("vaadin-multi-select-combo-box[opened]").count() > 0) {
            page.keyboard().press("Escape");
        }
        submitDialog(dialog, "Save");
        page.locator("vaadin-notification-card")
                .filter(new Locator.FilterOptions().setHasText("Authors saved")).first().waitFor();
    }
}
