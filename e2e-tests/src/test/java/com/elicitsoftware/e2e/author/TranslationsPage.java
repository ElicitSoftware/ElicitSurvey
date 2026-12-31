package com.elicitsoftware.e2e.author;

import com.microsoft.playwright.Download;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitForSelectorState;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * TranslationsView (Author UC-043 translate, UC-045 request a file, UC-046 import a returned one)
 * -- the per-survey page at {@code /survey/{id}/translations}.
 *
 * <p>Like every Author view this one sets no element ids, so the controls are located by their
 * visible labels ("Language", "Only what needs work", "Request translation", "Import a returned
 * file") and the grid is read with the flat, row-major {@code vaadin-grid-cell-content:visible}
 * technique the other grids use. The grid is built with {@code setAllRowsVisible(true)}, so there
 * is no virtual scroller to fight: every one of the survey's strings is in the DOM at once.</p>
 *
 * <p>The five columns are Where, Text, Original, Translation, Status. Rows are addressed by their
 * <em>Original</em> text, which is what a caller knows; the Translation cell is a
 * {@code vaadin-text-area} that saves on blur, so {@link #setTranslation} tabs out of it and waits
 * for the grid to be rebuilt with the new status.</p>
 */
public class TranslationsPage extends AuthorPageObject {

    /** Where, Text, Original, Translation, Status. */
    private static final int TOTAL_COLUMNS = 5;
    private static final int COL_WHERE = 0;
    private static final int COL_FIELD = 1;
    private static final int COL_ORIGINAL = 2;
    private static final int COL_TRANSLATION = 3;
    private static final int COL_STATUS = 4;

    /** "{0} translated, {1} missing, {2} out of date". */
    private static final Pattern COUNTS = Pattern.compile("(\\d+) translated, (\\d+) missing, (\\d+) out of date");

    /** The counts the page reports for the chosen language. */
    public record Counts(int translated, int missing, int stale) {
        public int total() {
            return translated + missing + stale;
        }
    }

    public TranslationsPage(Page page) {
        super(page);
    }

    /** Waits until the page has rendered its grid for a survey that publishes at least one language. */
    public void waitUntilLoaded() {
        page.locator("vaadin-grid").first().waitFor();
        countsSpan().waitFor();
    }

    /**
     * Waits until the page has opened, whether or not the survey publishes a language yet: the
     * counts are only shown once one is chosen, so {@link #waitUntilLoaded()} would wait forever
     * on a survey that publishes nothing (UC-043 A4) -- the state {@link #publishLanguage} starts from.
     */
    public void waitUntilOpen() {
        page.locator("vaadin-grid").first().waitFor();
        languageCombo();
    }

    /** The message shown instead of the grid when the survey publishes no language (UC-043 A4). */
    public boolean saysNoLanguages() {
        return page.getByText("This survey publishes no translations yet.").count() > 0;
    }

    /**
     * Every language tag the page offers (UC-043 step 2), in offer order.
     *
     * <p>This is {@code TranslationService.offerableLanguages}: the tags the survey publishes
     * first, then the rest of {@code author.content.languages}, never the base language. ElicitSurvey
     * carries English, Arabic and Latin American Spanish, so a survey based on English offers two
     * -- and offers both whether or not it publishes them, because choosing one is how an author
     * starts it (UC-044). Use {@link #publishedLanguages()} for the survey's own set.</p>
     */
    public List<String> languages() {
        return offeredLabels().stream().map(TranslationsPage::tagOf).toList();
    }

    /**
     * The tags the survey publishes, i.e. the offered ones the page does not mark as new.
     *
     * <p>{@code TranslationsView.languageLabel} appends "not published yet" to a language ElicitSurvey
     * carries that this survey has not adopted, and nothing (or "not carried by ElicitSurvey") to one it
     * publishes -- so the absence of that marker is the published set, read off the same list.</p>
     */
    public List<String> publishedLanguages() {
        return offeredLabels().stream()
                .filter(label -> !label.contains("not published yet"))
                .map(TranslationsPage::tagOf)
                .toList();
    }

    /**
     * Chooses the language whose tag is {@code tag} and waits for the grid to reload.
     *
     * <p>Types the tag first, which is how a person picks from this field and what keeps the click
     * safe if ElicitSurvey ever carries enough languages for the scroller to virtualize one out of the
     * DOM. The match is then made on the tag rather than
     * on the label, because the label carries the language's display name too -- and the item is
     * <em>clicked</em>, never committed with Enter: the field takes a custom value (UC-044), so
     * Enter on unmatched text would publish a new language rather than select an existing one.</p>
     */
    public void chooseLanguage(String tag) {
        Locator combo = languageCombo();
        openLanguageOverlay();
        Locator input = combo.locator("input");
        input.fill(tag);
        page.waitForTimeout(500); // the filter is applied client-side
        List<String> labels = renderedLabels();
        int index = -1;
        for (int i = 0; i < labels.size(); i++) {
            if (tag.equals(tagOf(labels.get(i)))) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            // Leave nothing typed behind: blurring unmatched text would publish it as a language.
            closeLanguageOverlay();
            throw new IllegalStateException("The Language list offers no '" + tag + "'; typing it"
                    + " narrowed the list to " + labels.stream().map(TranslationsPage::tagOf).toList());
        }
        languageItems().nth(index).click();
        page.waitForTimeout(800); // the grid and the counts are reloaded server-side
    }

    /**
     * Publishes the language whose tag is {@code tag} (Author UC-044 step 4): choosing a language
     * the survey does not publish yet adds it to the published set, which is the only place an
     * author does so since the Edit details dialog lost its picker (Author #131). Waits for the
     * confirmation, which also says how many strings still need translating (UC-044 A1).
     */
    public void publishLanguage(String tag) {
        chooseLanguage(tag);
        page.locator("vaadin-notification-card")
                .filter(new Locator.FilterOptions().setHasText(tag + " is now one of this survey's published languages"))
                .first().waitFor();
    }

    public Counts counts() {
        String text = countsSpan().innerText().trim();
        Matcher m = COUNTS.matcher(text);
        if (!m.find()) {
            throw new IllegalStateException("Unexpected counts line: " + text);
        }
        return new Counts(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
    }

    /**
     * UC-045: clicks "Request translation" and saves the hand-off document it downloads into
     * {@code targetDir}. The view renders a hidden download {@code Anchor} and clicks it from
     * JavaScript, so this is an ordinary browser download rather than a link the test can click.
     */
    public Path requestTranslationFile(Path targetDir) {
        Download download = page.waitForDownload(() -> buttonByText("Request translation").click());
        Path saved = targetDir.resolve(download.suggestedFilename());
        download.saveAs(saved);
        return saved;
    }

    /**
     * UC-046: uploads a returned hand-off document and returns the result dialog's full text
     * ("{n} imported, {n} unchanged, {n} left untranslated, {n} rejected." plus every rejection
     * and warning by name), then closes the dialog and waits for the grid to reload.
     */
    public String importTranslationFile(Path jsonFile) {
        Locator upload = page.locator("vaadin-upload").first();
        upload.waitFor();
        upload.locator("input[type=file]").setInputFiles(jsonFile);
        Locator dialog = page.locator("vaadin-dialog[opened]");
        dialog.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED).setTimeout(60_000));
        Locator close = dialog.locator("[id=\"translation-import-result-close\"]");
        close.waitFor();
        String text = dialog.innerText();
        close.click();
        dialog.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
        page.waitForTimeout(500);
        return text;
    }

    /** The "Only what needs work" filter (UC-043 step 4). */
    public void setOnlyOutstanding(boolean on) {
        Locator checkbox = page.locator("vaadin-checkbox:has(label:text-is(\"Only what needs work\"))").first();
        checkbox.waitFor();
        Locator input = checkbox.locator("input[type=checkbox]");
        if (input.isChecked() != on) {
            input.setChecked(on);
            page.waitForTimeout(800);
        }
    }

    /** How many rows the grid currently lists (respecting the filter). */
    public int rowCount() {
        return realRowBlocks().size();
    }

    /** The Original text of every listed row, in grid order. */
    public List<String> originals() {
        List<String> texts = cellTexts();
        List<String> out = new ArrayList<>();
        for (int block : realRowBlocks(texts)) {
            out.add(texts.get(block * TOTAL_COLUMNS + COL_ORIGINAL));
        }
        return out;
    }

    /** The translation currently shown for the row whose Original text is {@code original}. */
    public String translationOf(String original) {
        int block = rowBlockOf(original);
        return cells().nth(block * TOTAL_COLUMNS + COL_TRANSLATION).locator("textarea").inputValue();
    }

    /** "Translated", "Missing" or "Out of date" for the row whose Original text is {@code original}. */
    public String statusOf(String original) {
        return cellOf(original, COL_STATUS);
    }

    /** The "Where" cell of the row whose Original text is {@code original} ("Question Race", "List Race", ...). */
    public String whereOf(String original) {
        return cellOf(original, COL_WHERE);
    }

    /** The "Text" (field) cell of the row whose Original text is {@code original}. */
    public String fieldOf(String original) {
        return cellOf(original, COL_FIELD);
    }

    /**
     * UC-043 step 5: types a translation into the row whose Original text is {@code original} and
     * blurs the cell, which is what saves it. The whole grid is reloaded by the save, so this
     * waits for the row's status to become "Translated" rather than guessing at a settle time.
     */
    public void setTranslation(String original, String translation) {
        int block = rowBlockOf(original);
        Locator area = cells().nth(block * TOTAL_COLUMNS + COL_TRANSLATION).locator("textarea");
        area.fill(translation);
        area.press("Tab");
        page.waitForTimeout(1200);
        String status = statusOf(original);
        if (!"Translated".equals(status)) {
            throw new IllegalStateException("After translating '" + trim(original) + "' the row still reads "
                    + status + " (translation now '" + trim(translationOf(original)) + "')");
        }
    }

    // ---- locators -----------------------------------------------------------------------------

    private Locator languageCombo() {
        Locator combo = page.locator("vaadin-combo-box:has(label:text-is(\"Language\"))").first();
        combo.waitFor();
        return combo;
    }

    /** The offered items' labels, read with the list open and left closed again. */
    private List<String> offeredLabels() {
        openLanguageOverlay();
        List<String> labels = renderedLabels();
        closeLanguageOverlay();
        return labels;
    }

    /**
     * The shown items' labels, once every one of them has its text.
     *
     * <p>Vaadin attaches an item before its renderer fills in the label, so reading straight after
     * the first item appears can return empty strings on a loaded machine (ElicitSurvey#128). Polled for
     * up to ten seconds; what is read last is returned, so a list that never renders fails the
     * caller's own assertion with the labels it saw.</p>
     */
    private List<String> renderedLabels() {
        List<String> labels = List.of();
        for (int i = 0; i < 50; i++) {
            labels = languageItems().allInnerTexts().stream().map(String::trim).toList();
            if (!labels.isEmpty() && labels.stream().noneMatch(String::isEmpty)) {
                return labels;
            }
            page.waitForTimeout(200);
        }
        return labels;
    }

    /**
     * Opens the Language list and waits for its items.
     *
     * <p>Clicked on the toggle button, whose {@code part} is the two-valued
     * {@code "field-button toggle-button"} -- so it takes {@code [part~=...]}, not the exact-match
     * {@code [part=...]} that works elsewhere. The button lives in the combo box's shadow root,
     * which Playwright pierces for a plain CSS selector.</p>
     */
    private void openLanguageOverlay() {
        Locator combo = languageCombo();
        if (languageItems().count() == 0) {
            combo.locator("[part~=\"toggle-button\"]").click();
        }
        languageItems().first().waitFor();
    }

    private void closeLanguageOverlay() {
        page.keyboard().press("Escape");
        // Hidden, not detached: closing the list leaves every item in the DOM with a `hidden`
        // attribute, and filtering hides the non-matching ones the same way. Nothing here ever
        // waits for one to go away, and "is it open?" is a question about visibility.
        allLanguageItems().first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN));
    }

    /**
     * The items the list is currently showing.
     *
     * <p>Scoped to the host, not to the document: unlike most overlays this one is not portaled to
     * {@code body}. The {@code vaadin-combo-box-overlay} sits in the combo box's shadow root and
     * the items are rendered into a {@code vaadin-combo-box-scroller} in the host's own light DOM,
     * which the overlay slots.</p>
     *
     * <p>{@code :visible} is what makes this the <em>shown</em> items: the elements outlive both
     * closing the list and filtering it, so an unscoped lookup returns items no one can click.</p>
     */
    private Locator languageItems() {
        return languageCombo().locator("vaadin-combo-box-item:visible");
    }

    /** Every item element, shown or not -- only for waiting on the transition to hidden. */
    private Locator allLanguageItems() {
        return languageCombo().locator("vaadin-combo-box-item");
    }

    /**
     * The tag out of an item label. {@code TranslationsView.languageLabel} renders
     * "{@code es-419 — Latin American Spanish}", and appends " · not published yet" or
     * " · not carried by ElicitSurvey" to the languages that warrant it; the tag is what precedes the
     * em dash in every case.
     */
    private static String tagOf(String label) {
        int dash = label.indexOf('—');
        return (dash < 0 ? label : label.substring(0, dash)).trim();
    }

    private Locator countsSpan() {
        // A span, not "any element with this text": every ancestor layout contains the same text,
        // and a page-wide text lookup can resolve to one of them. Only the counts span is a span
        // whose own text is the counts line -- the status badges are spans too, but read
        // "Translated" / "Missing" / "Out of date".
        return page.locator("span").filter(new Locator.FilterOptions().setHasText(COUNTS)).first();
    }

    private Locator cells() {
        return page.locator("vaadin-grid vaadin-grid-cell-content:visible");
    }

    /**
     * Every visible cell's text, in one round trip. The grid is built with
     * {@code setAllRowsVisible(true)} and shows one page of the strings (Author UC-043 BR-009), so
     * it is up to a hundred rows of five columns in the DOM at once; reading them one
     * {@code nth(...).innerText()} at a time cost thousands of calls per assertion, which is slow
     * enough to look like a hang.
     */
    private List<String> cellTexts() {
        Object texts = cells().evaluateAll("els => els.map(e => e.innerText.trim())");
        return ((List<?>) texts).stream().map(String::valueOf).toList();
    }

    /** Blocks (of {@link #TOTAL_COLUMNS} cells) that hold a real row; block 0 is the header. */
    private List<Integer> realRowBlocks() {
        return realRowBlocks(cellTexts());
    }

    private List<Integer> realRowBlocks(List<String> texts) {
        List<Integer> real = new ArrayList<>();
        for (int block = 1; block < texts.size() / TOTAL_COLUMNS; block++) {
            if (!texts.get(block * TOTAL_COLUMNS + COL_ORIGINAL).isEmpty()) {
                real.add(block);
            }
        }
        return real;
    }

    /** One cell of the row whose Original text is {@code original}, from a single snapshot. */
    private String cellOf(String original, int column) {
        turnToPageOf(original);
        List<String> texts = cellTexts();
        return texts.get(rowBlockOf(texts, original) * TOTAL_COLUMNS + column);
    }

    private int rowBlockOf(String original) {
        turnToPageOf(original);
        return rowBlockOf(cellTexts(), original);
    }

    /**
     * Turns to the page that lists the row whose Original text is {@code original} (Author UC-043
     * BR-009): the grid shows 50 strings at a time, so a row is only in the DOM on its own page.
     * Stays put when the row is already shown, which is what keeps the page across a save;
     * otherwise starts at the first page and steps forward. A row on no page is left for the
     * caller's own lookup to report.
     */
    private void turnToPageOf(String original) {
        if (listsOriginal(original)) {
            return;
        }
        if (pagerEnabled("translations-page-first")) {
            turnPage("translations-page-first");
        }
        while (!listsOriginal(original) && pagerEnabled("translations-page-next")) {
            turnPage("translations-page-next");
        }
    }

    private boolean listsOriginal(String original) {
        String wanted = original.trim();
        List<String> texts = cellTexts();
        for (int block : realRowBlocks(texts)) {
            if (wanted.equals(texts.get(block * TOTAL_COLUMNS + COL_ORIGINAL))) {
                return true;
            }
        }
        return false;
    }

    /** A pager button that is on the page and not disabled; none is while no language is chosen. */
    private boolean pagerEnabled(String id) {
        Locator button = page.locator("[id=\"" + id + "\"]");
        return button.count() > 0 && button.isVisible() && button.getAttribute("disabled") == null;
    }

    /** Clicks a pager button and waits for the range ("51–100 of 130") to say the page turned. */
    private void turnPage(String id) {
        Locator range = page.locator("[id=\"translations-page-range\"]");
        String before = range.innerText();
        page.locator("[id=\"" + id + "\"]").click();
        for (int i = 0; i < 50 && before.equals(range.innerText()); i++) {
            page.waitForTimeout(100);
        }
        page.waitForTimeout(300); // the cells of the new page are rendered after the range
    }

    private int rowBlockOf(List<String> texts, String original) {
        String wanted = original.trim();
        for (int block : realRowBlocks(texts)) {
            if (wanted.equals(texts.get(block * TOTAL_COLUMNS + COL_ORIGINAL))) {
                return block;
            }
        }
        throw new IllegalStateException("No translations row whose original text is '" + trim(original)
                + "' among the " + realRowBlocks(texts).size() + " rows listed");
    }

    private static String trim(String text) {
        return text == null ? "null" : text.length() <= 60 ? text : text.substring(0, 57) + "...";
    }
}
