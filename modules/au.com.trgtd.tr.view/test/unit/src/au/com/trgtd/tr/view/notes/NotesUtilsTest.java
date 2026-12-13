/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view.notes;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class NotesUtilsTest {
    @Test
    public void checklistMarkersRenderAsCheckboxesOnlyAtLineStarts() {
        String html = NotesUtils.text2html("\u2610 Open\r\n\u2611 Done [https://example.com|Link]\n"
                + "Text \u2610 literal\n\u2611not a checklist");
        assertTrue(html.contains("<input type=\"checkbox\" name=\"0\"> Open"));
        assertTrue(html.contains("<input type=\"checkbox\" name=\"8\" checked> Done"));
        assertTrue(html.contains("<a href=\"https://example.com\">Link</a>"));
        assertTrue(html.contains("Text \u2610 literal"));
        assertTrue(html.contains("\u2611not a checklist"));
    }

    @Test
    public void previewDoesNotTurnRemovedControlCharactersIntoWrongCheckboxes() {
        String html = NotesUtils.text2html("\u0001\u2610 Not a checklist\n\u2610 Real");
        assertTrue(html.contains("\u2610 Not a checklist"));
        assertTrue(html.contains("<input type=\"checkbox\" name=\"19\"> Real"));
    }

    @Test
    public void searchableTextRemovesOnlySupportedMarkersAndReusesPlainText() {
        String plain = "Ordinary notes with no formatting";
        assertSame(plain, NotesUtils.withoutFormatting(plain));
        assertEquals("Bold italic [x]literal[/x] [file:/tmp/review.pdf|Guide]",
                NotesUtils.withoutFormatting("[b]Bold [i]italic[/i][/b] "
                        + "[x]literal[/x] [file:/tmp/review.pdf|Guide]"));
    }

    @Test
    public void formattingDoesNotEnableHtmlOrBreakWebAndFileLinks() {
        String notes = "[b][i]Bold italic[/i][/b] [u]Underlined[/u]\n"
                + "[b]https://example.com/read?a=1&b=2[/b] "
                + "[u][file:/tmp/review.pdf|Review guide][/u]\n"
                + "<img src='https://example.com/tracker'><script>bad()</script>";
        String html = NotesUtils.text2html(notes);
        assertTrue(html.contains("<b><i>Bold italic</i></b>"));
        assertTrue(html.contains("<u>Underlined</u>"));
        assertTrue(html.contains("<a href=\"https://example.com/read?a=1&amp;b=2\">"));
        assertTrue(html.contains("<u><a href=\"file:/tmp/review.pdf\">Review guide</a></u>"));
        assertFalse(html.contains("<img"));
        assertFalse(html.contains("<script"));
        assertEquals(List.of("https://example.com/read?a=1&b=2", "file:/tmp/review.pdf"),
                NotesUtils.findExternalLinks(notes).stream().map(link -> link.url).toList());
    }

    @Test(timeout = 5000)
    public void largeAndDeepNotesHaveBoundedPreviewsAndNoRecursiveRegexOverflow() {
        String plain = "x".repeat(NotesUtils.MAX_CHARACTERS);
        assertTrue(NotesUtils.text2html(plain).contains(plain));
        String deep = "[b]".repeat(20_000);
        String html = NotesUtils.text2html(deep + "NOT_IN_PREVIEW");
        assertEquals(16, html.split("<b>", -1).length - 1);
        assertEquals(16, html.split("</b>", -1).length - 1);
        assertFalse(html.contains("NOT_IN_PREVIEW"));
        assertTrue(html.contains("Preview limited"));
        assertTrue(NotesUtils.findExternalLinks(plain + "https://example.com/not-scanned").isEmpty());
    }
}
