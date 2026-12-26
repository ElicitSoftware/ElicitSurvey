package com.elicitsoftware.e2e.author;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;

import java.util.List;
import java.util.Map;

/**
 * SurveyDesignerView (Author UC-011/UC-014/UC-015/UC-016/UC-019) -- the flow-chart board at
 * {@code /survey/{id}/design}. Steps, sections and questions are added through the toolbar and
 * the per-node "⋮" menus rather than the drag-and-drop palette (every drag has a menu
 * equivalent, and a menu click is far more robust under automation).
 *
 * <p>That the drags themselves remain <em>possible</em> is not something a menu click can show,
 * so {@link #dropZones()} measures the board's insertion bars separately.</p>
 *
 * <p>Board nodes carry stable {@code data-node-id} attributes ({@code step-N}, {@code ss-N},
 * {@code sq-N}) and show their names in {@code h3.designer-lane-name} (steps),
 * {@code span.designer-card-name} (sections) and {@code span.designer-row-label} (questions), so
 * the multi-element helpers locate nodes by name. The board is rebuilt from scratch after every
 * change, so locators are always re-resolved and the post-condition waited on is the new node's
 * appearance.</p>
 */
public class DesignerPage extends AuthorPageObject {

    public DesignerPage(Page page) {
        super(page);
    }

    public void addStep(String name) {
        addStep(name, null);
    }

    /**
     * UC-016: adds a step; {@code dimensionName} (null = same as the name) is what the reporting
     * star schema records for it. {@code dim_step.value} is unique within one survey's reporting
     * schema (Survey UC-008 BR-008), so distinct dimension names per run are no longer needed;
     * the parameter stays so a test can still name the dimension.
     */
    public void addStep(String name, String dimensionName) {
        buttonByText("Add step").click();
        saveElementDialog("New step", name, dimensionName);
        lane(name).waitFor();
    }

    /** Adds a section to the first step via the step's menu. */
    public void addSectionToFirstStep(String name) {
        openNodeMenu(firstStepLane(), "Add section");
        saveElementDialog("New section", name, null);
        firstSectionCard().waitFor();
    }

    /** UC-015: adds a section named {@code sectionName} to the step named {@code stepName}. */
    public void addSection(String stepName, String sectionName) {
        addSection(stepName, sectionName, null);
    }

    /** UC-015 with an explicit reporting dimension name (see {@link #addStep(String, String)}). */
    public void addSection(String stepName, String sectionName, String dimensionName) {
        openNodeMenu(lane(stepName), "Add section");
        saveElementDialog("New section", sectionName, dimensionName);
        card(stepName, sectionName).waitFor();
    }

    /**
     * Adds a question to the first section via the section's menu. The question type comes
     * from the drawer palette, whose default is TEXT -- the one type that needs nothing but its
     * text to be valid for export (choice types would require a select group).
     */
    public void addTextQuestionToFirstSection(String questionText) {
        openNodeMenu(firstSectionCard(), "Add question");
        Locator dialog = dialog("New question");
        fieldByLabel(dialog, "Question text").fill(questionText);
        submitDialog(dialog, "Save");
        page.locator("[data-node-id^=\"sq-\"]").first().waitFor();
    }

    /**
     * UC-011: adds a question of {@code type} (a question type name such as TEXT or INTEGER) to
     * the named section. {@code min}/{@code max} apply to INTEGER questions and may be null.
     */
    public void addQuestion(String stepName, String sectionName, String questionText, String type, Integer min, Integer max) {
        openNodeMenu(card(stepName, sectionName), "Add question");
        Locator dialog = dialog("New question");
        selectComboItem(dialog, "Type", type);
        fieldByLabel(dialog, "Question text").fill(questionText);
        if (min != null) {
            integerFieldByLabel(dialog, "Minimum").fill(String.valueOf(min));
        }
        if (max != null) {
            integerFieldByLabel(dialog, "Maximum").fill(String.valueOf(max));
        }
        submitDialog(dialog, "Save");
        row(questionText).waitFor();
    }

    /**
     * UC-011 + UC-014: adds a COMBOBOX question whose options come from a new list created
     * inline through the question dialog's "New list…" button.
     */
    public void addChoiceQuestion(String stepName, String sectionName, String questionText, String listName, List<String> options) {
        openNodeMenu(card(stepName, sectionName), "Add question");
        Locator dialog = dialog("New question");
        selectComboItem(dialog, "Type", "COMBOBOX");
        fieldByLabel(dialog, "Question text").fill(questionText);
        buttonByText(dialog, "New list").click(); // caption "New list…"
        Locator listDialog = dialog("New list of options");
        fieldByLabel(listDialog, "Name").fill(listName);
        fillOptions(listDialog, options);
        submitDialog(listDialog, "Save");
        page.locator("vaadin-notification-card")
                .filter(new Locator.FilterOptions().setHasText("Created list")).first().waitFor();
        // The question dialog now shows the new list as the selected "List of options"; give
        // that round trip (items + value pushed to the combo box) a moment before saving,
        // otherwise the Save click is lost in the re-render (confirmed live).
        Locator selected = fieldByLabel(dialog, "List of options");
        selected.waitFor();
        page.waitForTimeout(800);
        submitDialog(dialog, "Save");
        row(questionText).waitFor();
    }

    /**
     * UC-019: adds a rule read from the question named {@code questionText}. {@code token} may
     * be null; {@code targetKind} is "Step", "Section" or "Question" and {@code targetLabel} is
     * text that identifies the target in the dialog's "Step › Section › Question" paths.
     */
    public void addRule(String questionText, String operator, String value, String action, String token,
                        String targetKind, String targetLabel) {
        openNodeMenu(row(questionText), "Add rule");
        Locator dialog = dialog("New rule");
        selectComboItem(dialog, "Operator", operator);
        if (value != null) {
            fieldByLabel(dialog, "Value").fill(value);
        }
        selectComboItem(dialog, "Action", action);
        if (token != null) {
            Locator tokenInput = fieldByLabel(dialog, "Token");
            tokenInput.fill(token);
            tokenInput.press("Enter");
        }
        dialog.locator("vaadin-radio-group:has(label:text-is(\"Target\")) vaadin-radio-button")
                .filter(new Locator.FilterOptions().setHasText(targetKind)).first().click();
        selectComboItem(dialog, "Target element", targetLabel);
        submitDialog(dialog, "Save");
        page.locator("vaadin-notification-card")
                .filter(new Locator.FilterOptions().setHasText("Rule created")).first().waitFor();
    }

    /**
     * UC-011: rewords the question whose board row reads {@code rowLabel}, expanding its step and
     * section first.
     *
     * <p>Use this rather than {@link #editQuestion} on a survey whose questions have short texts:
     * the board labels a question row with its short text and falls back to the question text only
     * when there is none (Author {@code SurveyStructureQuery}). The row therefore keeps the same
     * label across a rewording, which is also what this waits for afterwards.</p>
     *
     * @param rowLabel the row's label on the board -- the question's short text
     * @param newText  the new question text
     */
    public void editQuestionTextOfRow(String stepName, String sectionName, String rowLabel, String newText) {
        expandLane(stepName);
        expandCard(stepName, sectionName);
        openNodeMenu(row(rowLabel), "Edit");
        Locator dialog = dialog("Edit question");
        fieldByLabel(dialog, "Question text").fill(newText);
        submitDialog(dialog, "Save");
        row(rowLabel).waitFor();
    }

    /** UC-011: changes the text of the question currently named {@code oldText}, expanding its step and section first. */
    public void editQuestion(String stepName, String sectionName, String oldText, String newText) {
        expandLane(stepName);
        expandCard(stepName, sectionName);
        openNodeMenu(row(oldText), "Edit");
        Locator dialog = dialog("Edit question");
        fieldByLabel(dialog, "Question text").fill(newText);
        submitDialog(dialog, "Save");
        row(newText).waitFor();
    }

    /**
     * UC-014: replaces the option texts of the list named {@code listName} (in order) through
     * the question dialog of {@code questionText}, whose "List of options" row the list belongs
     * to -- the drawer's Lists panel offers the same "Edit…" dialog, but the question dialog is
     * reachable from the board without opening the drawer.
     */
    public void editListOptions(String listName, List<String> newOptions) {
        // The Lists panel is a collapsed vaadin-details in the drawer toolbox.
        Locator lists = page.locator("vaadin-details.designer-toolbox-panel")
                .filter(new Locator.FilterOptions().setHasText("Lists")).first();
        lists.waitFor();
        if (lists.getAttribute("opened") == null) {
            lists.locator("[slot=summary], vaadin-details-summary").first().click();
            page.waitForTimeout(400);
        }
        Locator listRow = lists.locator(".designer-panel-row:has(span.designer-panel-label:text-is(\"" + listName + "\"))").first();
        listRow.waitFor();
        openNodeMenu(listRow, "Edit");
        Locator dialog = dialog("Edit list of options");
        Locator rows = dialog.locator(".designer-option-row");
        for (int i = 0; i < newOptions.size(); i++) {
            rows.nth(i).locator("vaadin-text-field").first().locator("input").fill(newOptions.get(i));
        }
        submitDialog(dialog, "Save");
    }

    // ---- insertion bars (UC-016) ----------------------------------------------------------

    /**
     * One of the board's insertion bars as a drag sees it: the kind of element it accepts
     * ("step", "section" or "question"), its rendered box, whether a pointer at the center of
     * that box reaches it at all, and what sits topmost there (for the failure message).
     */
    public record DropZoneBox(String kind, double width, double height, boolean droppable, String topmost) {}

    /**
     * Every insertion bar currently drawn on the board (UC-016).
     *
     * <p>Nothing is dragged here -- the bars keep the same geometry whether or not a drag is
     * running, by design, so measuring them at rest is enough. This is the only level at which a
     * bar that CSS has collapsed shows up: {@code SurveyDesignerViewTest} fires the drop listeners
     * server-side, where a zone of zero width still "works". A step bar did collapse this way once
     * the board began to left-align its children, which made the palette's step glyph impossible
     * to drop, so every bar is checked for a real box and for being reachable at its own center.</p>
     *
     * <p>{@code droppable} asks whether the bar appears anywhere in {@code elementsFromPoint} at
     * that center, not whether it is topmost. Things legitimately paint over the board -- the
     * rule-arrow overlay's own hit bands and glyphs, a notification, a dialog on its way out -- and
     * none of them mean the bar has stopped existing. A bar that has collapsed is absent from the
     * stack altogether, which is the distinction that matters; {@code topmost} is carried only so a
     * failure says what was in the way.</p>
     *
     * <p>The caller must have the board in view: a bar scrolled out of the viewport is reported as
     * not droppable, because that is all the hit test can say about it.</p>
     */
    @SuppressWarnings("unchecked")
    public List<DropZoneBox> dropZones() {
        // A dialog that has just been saved is still fading out over the board, and its overlay
        // would be what the hit test finds. Wait for the board to be uncovered before measuring.
        page.waitForFunction("() => document.querySelectorAll('vaadin-dialog-overlay').length === 0");
        Object measured = page.evaluate("() => Array.from(document.querySelectorAll('.designer-board .designer-drop-zone')).map(zone => {"
                + " const box = zone.getBoundingClientRect();"
                + " const kind = (Array.from(zone.classList).find(c => c.startsWith('designer-drop-zone-')) || '')"
                + "     .replace('designer-drop-zone-', '');"
                + " const stack = document.elementsFromPoint(box.left + box.width / 2, box.top + box.height / 2);"
                + " const describe = el => !el ? 'nothing' : el.tagName.toLowerCase()"
                + "     + (typeof el.className === 'string' && el.className ? '.' + el.className.trim().split(/\\s+/).join('.') : '');"
                + " return {kind: kind, width: box.width, height: box.height,"
                + "         droppable: stack.indexOf(zone) >= 0, topmost: describe(stack[0])}; })");
        return ((List<Map<String, Object>>) measured).stream()
                .map(zone -> new DropZoneBox(String.valueOf(zone.get("kind")),
                        ((Number) zone.get("width")).doubleValue(),
                        ((Number) zone.get("height")).doubleValue(),
                        Boolean.TRUE.equals(zone.get("droppable")),
                        String.valueOf(zone.get("topmost"))))
                .toList();
    }

    /** The insertion bars that accept {@code kind} ("step", "section" or "question"). */
    public List<DropZoneBox> dropZones(String kind) {
        return dropZones().stream().filter(zone -> kind.equals(zone.kind())).toList();
    }

    /**
     * What the board offers while something is being dragged: which targets are outlined, and the
     * drop effect of the first question row, insertion bar between steps, step lane header and
     * section card header ("move" takes the drop, "none" refuses it).
     */
    public record DragHighlight(boolean questionRowsLit, boolean insertionBarsLit, String rowDropEffect,
                                String stepBarDropEffect, String laneHeaderDropEffect, String cardHeaderDropEffect) {}

    /**
     * Starts a drag of the rule glyph for {@code action} ("SHOW", "REPEAT" or "TEXT"), reports what
     * the board lights up, and ends the drag (UC-019).
     *
     * <p>A rule is dropped on the question it reads from, never on an insertion bar, so the rows are
     * what must light. The board used to outline every insertion bar for any drag at all, which
     * pointed a rule at targets that turn it away; scoping the highlight to the payload silently
     * left rules with no feedback until the rows were wired up, and that is what this pins down.</p>
     *
     * <p>The outline is only half of it. The hover highlight and the pointer come from the drop
     * effect Vaadin keeps on each target as {@code __dropEffect}: a target left at "move" still
     * lit up and showed the move pointer for a rule it then refused (Author #133). Every target that
     * turns the payload away must say "none" for the duration of the drag (Author UC-006 BR-007).</p>
     *
     * <p>The gesture is a synthetic {@code dragstart} rather than a real pointer drag: Vaadin's
     * {@code DragSource} listens for that event, so it round-trips to the server and the board comes
     * back marked, while Chromium's real HTML5 drag is not reliably drivable from automation. The
     * drop effects arrive in the same response as the board's {@code dragging-rule} class.</p>
     */
    public DragHighlight highlightWhileDraggingRule(String action) {
        // The palette's glyph: the board's toolbar shows the same ones beside its rule checkboxes (Author UC-020 BR-008).
        String glyph = ".designer-palette .elicit-glyph-rule-" + action.toLowerCase();
        page.waitForFunction("() => document.querySelectorAll('vaadin-dialog-overlay').length === 0");
        page.evaluate("selector => { const g = document.querySelector(selector);"
                + " if (!g) { throw new Error('no rule glyph for ' + selector); }"
                + " g.dispatchEvent(new DragEvent('dragstart',"
                + "     {bubbles: true, cancelable: true, dataTransfer: new DataTransfer()})); }", glyph);
        page.waitForFunction("() => document.querySelector('.designer-board')"
                + ".classList.contains('dragging-rule')");
        try {
            return new DragHighlight(outlined(".designer-row:not(.retired)"), outlined(".designer-drop-zone-step"),
                    dropEffect(".designer-row:not(.retired)"), dropEffect(".designer-drop-zone-step"),
                    dropEffect(".designer-lane-header"), dropEffect(".designer-card-header"));
        } finally {
            page.evaluate("selector => { const g = document.querySelector(selector);"
                    + " if (g) { g.dispatchEvent(new DragEvent('dragend',"
                    + "     {bubbles: true, cancelable: true, dataTransfer: new DataTransfer()})); } }", glyph);
        }
    }

    /** Whether the first element matching {@code selector} draws the dashed drop-target outline. */
    private boolean outlined(String selector) {
        Object style = page.evaluate("selector => { const el = document.querySelector(selector);"
                + " return el ? getComputedStyle(el).outlineStyle : 'none'; }", selector);
        return "dashed".equals(String.valueOf(style));
    }

    /** The drop effect Vaadin's drag-and-drop connector reads on the first element matching {@code selector}. */
    private String dropEffect(String selector) {
        return String.valueOf(page.evaluate("selector => { const el = document.querySelector(selector);"
                + " return el ? String(el.__dropEffect) : 'no element'; }", selector));
    }

    // ---- rules on the board (UC-020, UC-033) ----------------------------------------------

    /**
     * UC-033 BR-005: the arrows the board draws red -- rules whose target is not after the question
     * they read from. The arrow overlay is a Lit element, so its edges live in an open shadow root
     * and Playwright reaches them like any Vaadin component's internals; an edge carries the rule's
     * id in {@code data-edge-id}, and an invalid one the class {@code invalid}.
     */
    public Locator invalidRuleArrows() {
        return page.locator("elicit-rule-arrows g.edge.invalid");
    }

    /**
     * Waits until the board draws exactly {@code expected} red arrows. The overlay lays itself out
     * on an animation frame (and again as fonts and transitions settle), so a count taken the
     * moment the board renders is a race; this asks the overlay's own shadow root instead.
     */
    public void awaitInvalidRuleCount(int expected) {
        try {
            page.waitForFunction("expected => {"
                    + " const overlay = document.querySelector('elicit-rule-arrows');"
                    + " const root = overlay && overlay.shadowRoot;"
                    + " return !!root && root.querySelectorAll('g.edge.invalid').length === expected; }", expected);
        } catch (TimeoutError e) {
            // The raw timeout names only the predicate; say what the board actually draws.
            String drawn = String.valueOf(invalidRuleArrows().locator("text.label").allTextContents());
            throw new IllegalStateException("The board draws " + invalidRuleArrows().count()
                    + " invalid rule arrow(s), expected " + expected + ": " + drawn, e);
        }
    }

    /**
     * What the board writes beside an arrow: what the rule does ("Show Rent details"), with
     * "— points backwards" appended while it is invalid. SVG text, so read as text content.
     */
    public String ruleArrowLabel(Locator arrow) {
        return String.valueOf(arrow.locator("text.label").first().textContent()).trim();
    }

    /**
     * UC-019 + UC-033: opens the rule an arrow stands for and points it at another element.
     *
     * <p>The gesture is a click on the arrow's own action glyph -- which is also the handle for
     * dragging that end onto a new target, so the overlay only treats a press that never moves as
     * a selection. Playwright's click is exactly that. Afterwards the board is rebuilt from the
     * server, so the caller re-resolves any arrow locator it still holds.</p>
     *
     * @param arrow       one of {@link #invalidRuleArrows()} or any {@code g.edge} of the overlay
     * @param targetKind  "Step", "Section" or "Question"
     * @param targetLabel text identifying the new target in the dialog's "Step › Section › Question" paths
     */
    public void retargetRule(Locator arrow, String targetKind, String targetLabel) {
        arrow.locator("g.glyph").first().click();
        Locator dialog = dialog("Edit rule");
        dialog.locator("vaadin-radio-group:has(label:text-is(\"Target\")) vaadin-radio-button")
                .filter(new Locator.FilterOptions().setHasText(targetKind)).first().click();
        selectComboItem(dialog, "Target element", targetLabel);
        submitDialog(dialog, "Save");
        page.locator("vaadin-notification-card")
                .filter(new Locator.FilterOptions().setHasText("Rule updated")).first().waitFor();
    }

    /** Overview: back to the survey editor, which validates the survey again on arrival. */
    public void openOverview() {
        buttonByText("Overview").click();
        page.waitForURL(url -> url.matches(".*/survey/\\d+"));
    }

    // ---- expanding collapsed nodes --------------------------------------------------------

    /**
     * Expands the step lane if it is collapsed: a fresh design page opens every lane and card
     * collapsed (only freshly created nodes are auto-opened), and a collapsed node renders none
     * of its children. A single click on the header toggles after a short double-click grace.
     */
    public void expandLane(String stepName) {
        Locator lane = lane(stepName);
        lane.waitFor();
        if (!hasClass(lane, "open")) {
            lane.locator(".designer-lane-header .designer-card-toggle").first().click();
            page.locator("[data-node-id^=\"step-\"].open:has(h3.designer-lane-name:text-is(\"" + stepName + "\"))").first().waitFor();
            page.waitForTimeout(300);
        }
    }

    /** Expands the section card if it is collapsed (see {@link #expandLane}); the lane must be open. */
    public void expandCard(String stepName, String sectionName) {
        Locator card = card(stepName, sectionName);
        card.waitFor();
        if (!hasClass(card, "open")) {
            card.locator(".designer-card-header .designer-card-toggle").first().click();
            lane(stepName).locator("[data-node-id^=\"ss-\"].open:has(span.designer-card-name:text-is(\"" + sectionName + "\"))").first().waitFor();
            page.waitForTimeout(300);
        }
    }

    private static boolean hasClass(Locator node, String className) {
        String classes = node.getAttribute("class");
        return classes != null && java.util.Arrays.asList(classes.split("\\s+")).contains(className);
    }

    // ---- locators -------------------------------------------------------------------------

    private Locator firstStepLane() {
        return page.locator("[data-node-id^=\"step-\"]").first();
    }

    private Locator firstSectionCard() {
        return page.locator("[data-node-id^=\"ss-\"]").first();
    }

    /** The step lane whose name is exactly {@code stepName}. */
    public Locator lane(String stepName) {
        return page.locator("[data-node-id^=\"step-\"]:has(h3.designer-lane-name:text-is(\"" + stepName + "\"))").first();
    }

    /** The section card named {@code sectionName} inside the step named {@code stepName}. */
    public Locator card(String stepName, String sectionName) {
        return lane(stepName).locator("[data-node-id^=\"ss-\"]:has(span.designer-card-name:text-is(\"" + sectionName + "\"))").first();
    }

    /** The question row whose label is exactly {@code questionText}. */
    public Locator row(String questionText) {
        return page.locator("[data-node-id^=\"sq-\"]:has(span.designer-row-label:text-is(\"" + questionText + "\"))").first();
    }

    private Locator integerFieldByLabel(Locator scope, String label) {
        return scope.locator("vaadin-integer-field:has(label:text-is(\"" + label + "\")) input");
    }

    /** Picks {@code itemText} in the combo box labeled {@code label} inside {@code scope}. */
    private void selectComboItem(Locator scope, String label, String itemText) {
        Locator input = scope.locator("vaadin-combo-box:has(label:text-is(\"" + label + "\")) input");
        input.click();
        Locator item = page.locator("vaadin-combo-box-item")
                .filter(new Locator.FilterOptions().setHasText(itemText)).first();
        item.waitFor();
        item.click();
    }

    /**
     * Adds one option row per text in the "New list of options" dialog. Every "Add option" click
     * re-renders all rows (SelectGroupDialog.renderRows), so each click gets a settle wait and the
     * display-text field is addressed by position: two text fields per row, display text first.
     */
    private void fillOptions(Locator listDialog, List<String> options) {
        for (int i = 0; i < options.size(); i++) {
            buttonByText(listDialog, "Add option").click();
            page.waitForTimeout(500);
            Locator rows = listDialog.locator(".designer-option-row");
            rows.nth(i).waitFor();
            rows.nth(i).locator("vaadin-text-field").first().locator("input").fill(options.get(i));
        }
    }

    /** Step and section share the same element dialog ("New step" / "New section"): Name is the only required field. */
    private void saveElementDialog(String title, String name, String dimensionName) {
        Locator dialog = dialog(title);
        fieldByLabel(dialog, "Name").fill(name);
        if (dimensionName != null) {
            fieldByLabel(dialog, "Dimension name").fill(dimensionName);
        }
        submitDialog(dialog, "Save");
    }

    /**
     * Opens the node's own "⋮" menu (the first menu bar inside the node -- a step lane also
     * contains its section cards' menus, but its own header comes first in the DOM) and clicks
     * the item with the given label.
     */
    private void openNodeMenu(Locator node, String itemLabel) {
        node.locator("vaadin-menu-bar.designer-node-menu vaadin-menu-bar-button").first().click();
        Locator item = page.locator("vaadin-menu-bar-item, vaadin-context-menu-item")
                .filter(new Locator.FilterOptions().setHasText(itemLabel)).first();
        item.waitFor();
        item.click();
    }
}
