/*
 * ThinkingRock, a project management tool for Personal Computers.
 * Copyright (C) 2006 Avente Pty Ltd
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package au.com.trgtd.tr.view.notes;

import au.com.trgtd.tr.runtime.Open;
import au.com.trgtd.tr.view.notes.spi.NotesLinker;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.Shape;
import java.awt.event.*;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.HyperlinkEvent;
import javax.swing.event.HyperlinkListener;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.DocumentFilter;
import javax.swing.text.DefaultEditorKit;
import javax.swing.text.Element;
import javax.swing.text.LabelView;
import javax.swing.text.Position;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import javax.swing.text.StyledEditorKit;
import javax.swing.text.View;
import javax.swing.text.ViewFactory;
import javax.swing.undo.AbstractUndoableEdit;
import javax.swing.undo.UndoManager;

final class NotesEditorField extends JScrollPane {

    private final static Logger LOG = Logger.getLogger("tr.notes.editor");
    private static final String BULLET = "\u2022 ";
    private static final String UNCHECKED = "\u2610 ";
    private static final String CHECKED = "\u2611 ";
    private static final Object HIDDEN_FORMATTING_MARKER = new Object();
    
    public NotesEditorField() {
        super();
        setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_ALWAYS);
        textField = new NotesTextField();
        textField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                scheduleChecklistRefresh();
                scheduleFormattingRefresh();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                scheduleChecklistRefresh();
                scheduleFormattingRefresh();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                if (!stylingChecklists && !stylingFormatting) {
                    scheduleChecklistRefresh();
                    scheduleFormattingRefresh();
                }
            }
        });
        bindUndoKeys();
        bindBulletEnter();
        ((AbstractDocument) textField.getDocument()).setDocumentFilter(new DocumentFilter() {
            @Override
            public void insertString(FilterBypass bypass, int offset, String text, AttributeSet attributes)
                    throws BadLocationException {
                replace(bypass, offset, 0, text, attributes);
            }

            @Override
            public void remove(FilterBypass bypass, int offset, int length) throws BadLocationException {
                replace(bypass, offset, length, "", null);
            }

            @Override
            public void replace(FilterBypass bypass, int offset, int length, String text, AttributeSet attributes)
                    throws BadLocationException {
                int current = bypass.getDocument().getLength();
                long updated = (long) current - length + (text == null ? 0 : text.length());
                if (loading || historyChange || updated <= NotesUtils.MAX_CHARACTERS || updated <= current) {
                    String removed = !loading && !historyChange
                            ? bypass.getDocument().getText(offset, length) : null;
                    String inserted = text == null ? "" : text;
                    bypass.replace(offset, length, text, attributes);
                    if (removed != null && (!removed.isEmpty() || !inserted.isEmpty())) {
                        undoManager.addEdit(new TextEdit(offset, removed, inserted, batchChange));
                    }
                } else {
                    limitRejected = true;
                    firePropertyChange("notesLimitRejected", false, true);
                }
            }
        });
        htmlField = new NotesHTMLField();
        htmlField.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (htmlField.isEnabled() && textField.isEditable() && e.getClickCount() == 2) {
                    e.consume();
                    setTextMode();
                    textField.requestFocusInWindow();
                }
            }
        });
        setHTMLMode();
    }

    private final class NotesEditorKit extends StyledEditorKit {
        private final ViewFactory factory = new ViewFactory() {
            private final ViewFactory delegate = new StyledEditorKit().getViewFactory();

            @Override
            public View create(Element element) {
                if (AbstractDocument.ContentElementName.equals(element.getName())) {
                    return new FormattingLabelView(element);
                }
                return delegate.create(element);
            }
        };

        @Override
        public ViewFactory getViewFactory() {
            return factory;
        }
    }

    private static final class FormattingLabelView extends LabelView {
        FormattingLabelView(Element element) {
            super(element);
        }

        private boolean isHidden() {
            return Boolean.TRUE.equals(getElement().getAttributes()
                    .getAttribute(HIDDEN_FORMATTING_MARKER));
        }

        @Override
        public float getPreferredSpan(int axis) {
            return isHidden() && axis == View.X_AXIS ? 0 : super.getPreferredSpan(axis);
        }

        @Override
        public float getMinimumSpan(int axis) {
            return isHidden() && axis == View.X_AXIS ? 0 : super.getMinimumSpan(axis);
        }

        @Override
        public float getMaximumSpan(int axis) {
            return isHidden() && axis == View.X_AXIS ? 0 : super.getMaximumSpan(axis);
        }

        @Override
        public void paint(Graphics graphics, Shape allocation) {
            if (!isHidden()) {
                super.paint(graphics, allocation);
            }
        }
    }

    // Swing document edits cannot safely undo across later component-attribute changes.
    private final class TextEdit extends AbstractUndoableEdit {
        private final int offset;
        private final String before;
        private final String after;
        private final boolean batched;

        TextEdit(int offset, String before, String after, boolean batched) {
            this.offset = offset;
            this.before = before;
            this.after = after;
            this.batched = batched;
        }

        @Override
        public void undo() {
            super.undo();
            replaceForHistory(offset, after.length(), before, batched);
        }

        @Override
        public void redo() {
            super.redo();
            replaceForHistory(offset, before.length(), after, batched);
        }
    }

    private void replaceForHistory(int offset, int length, String replacement, boolean batched) {
        historyChange = true;
        try {
            replaceText(offset, length, replacement, batched);
            textField.setCaretPosition(offset + replacement.length());
        } catch (BadLocationException ex) {
            throw new IllegalStateException("Could not restore notes edit", ex);
        } finally {
            historyChange = false;
        }
    }

    private void replaceText(int offset, int length, String replacement, boolean batched)
            throws BadLocationException {
        batchChange = batched;
        try {
            ((AbstractDocument) textField.getDocument()).replace(offset, length, replacement, null);
        } finally {
            batchChange = false;
        }
        if (batched) {
            firePropertyChange("notesBatchChange", false, true);
        }
    }

    boolean isBatchChange() {
        return batchChange;
    }

    private void bindBulletEnter() {
        Action insertBreak = textField.getActionMap().get(DefaultEditorKit.insertBreakAction);
        textField.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "notesBulletBreak");
        textField.getActionMap().put("notesBulletBreak", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (!textField.isEnabled() || !textField.isEditable()) {
                    return;
                }
                int caret = textField.getCaretPosition();
                String text = documentText();
                int start = text.lastIndexOf('\n', caret - 1) + 1;
                int end = text.indexOf('\n', caret);
                end = end < 0 ? text.length() : end;
                String prefix = linePrefix(text.substring(start, end));
                if (textField.getSelectionStart() == textField.getSelectionEnd()
                        && !prefix.isEmpty() && caret >= start + prefix.length()) {
                    if (text.substring(start + prefix.length(), end).isBlank()) {
                        textField.select(start, end);
                        textField.replaceSelection("");
                    } else {
                        textField.replaceSelection("\n" + (prefix.equals(BULLET) ? BULLET : UNCHECKED));
                    }
                } else {
                    insertBreak.actionPerformed(event);
                }
            }
        });
    }

    private void bindUndoKeys() {
        InputMap input = textField.getInputMap();
        ActionMap actions = textField.getActionMap();
        for (int modifier : new int[]{InputEvent.CTRL_DOWN_MASK, InputEvent.META_DOWN_MASK}) {
            input.put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, modifier), "notesUndo");
            input.put(KeyStroke.getKeyStroke(KeyEvent.VK_Y, modifier), "notesRedo");
            input.put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, modifier | InputEvent.SHIFT_DOWN_MASK), "notesRedo");
        }
        actions.put("notesUndo", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (textField.isEnabled() && textField.isEditable() && undoManager.canUndo()) {
                    undoManager.undo();
                }
            }
        });
        actions.put("notesRedo", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (textField.isEnabled() && textField.isEditable() && undoManager.canRedo()) {
                    undoManager.redo();
                }
            }
        });
    }

    @Override
    public synchronized void addFocusListener(FocusListener l) {
        textField.addFocusListener(l);
    }

    @Override
    public synchronized void removeFocusListener(FocusListener l) {
        textField.removeFocusListener(l);
    }

    @Override
    public void setEnabled(boolean enabled) {
        textField.setEnabled(enabled);
        htmlField.setEnabled(enabled);
        updateChecklistEnabled();
        htmlField.setText(documentText());
    }

    public void setEditable(boolean editable) {
        textField.setEditable(editable);
        updateChecklistEnabled();
        htmlField.setText(documentText());
    }

    boolean canEditNotes() {
        return textField.isEnabled() && textField.isEditable();
    }

    @Override
    public synchronized void addKeyListener(KeyListener l) {
        textField.addKeyListener(l);
        htmlField.addKeyListener(l);
    }

    @Override
    public synchronized void removeKeyListener(KeyListener l) {
        textField.removeKeyListener(l);
        htmlField.removeKeyListener(l);
    }

    @Override
    public boolean requestFocusInWindow() {
        if (editing) {
            return textField.requestFocusInWindow();
        } else {
            return htmlField.requestFocusInWindow();
        }
    }

    public void setTextMode() {
        final Point p = getViewport().getViewPosition();

        setViewportView(textField);
        boolean previous = editing;
        editing = true;
        firePropertyChange("notesTextMode", previous, true);

        SwingUtilities.invokeLater(() -> {
            getViewport().setViewPosition(p);
        });
    }

    public void setHTMLMode() {
        final Point p = getViewport().getViewPosition();

        htmlField.setText(documentText());
        setViewportView(htmlField);
        boolean previous = editing;
        editing = false;
        firePropertyChange("notesTextMode", previous, false);
        
        SwingUtilities.invokeLater(() -> {
            getViewport().setViewPosition(p);
        });
    }

    public boolean isTextMode() {
        return editing;
    }

    public boolean isHTMLMode() {
        return !editing;
    }

    public String getText() {
        return textField.getText();
    }

    private String documentText() {
        // Swing's serialized text can expand line endings, unlike document offsets.
        try {
            return textField.getDocument().getText(0, textField.getDocument().getLength());
        } catch (BadLocationException ex) {
            throw new IllegalStateException("Could not read notes document", ex);
        }
    }

    public void setText(String text) {
        loading = true;
        try {
            textField.setText(text);
            refreshFormatting();
            refreshChecklists();
        } finally {
            loading = false;
            undoManager.discardAllEdits();
        }
        if (isHTMLMode()) {
            htmlField.setText(documentText());
        }
    }

    void addDocumentListener(DocumentListener listener) {
        textField.getDocument().addDocumentListener(listener);
    }

    int getCharacterCount() {
        return textField.getDocument().getLength();
    }

    void formatSelection(String tag) {
        int start = textField.getSelectionStart();
        String selected = textField.getSelectedText();
        String prefix = "[" + tag + "]";
        String content = selected == null ? "" : selected;
        limitRejected = false;
        textField.replaceSelection(prefix + content + "[/" + tag + "]");
        if (!limitRejected) {
            textField.select(start + prefix.length(), start + prefix.length() + content.length());
            refreshFormatting();
        }
    }

    private void scheduleFormattingRefresh() {
        if (!formattingRefreshPending) {
            formattingRefreshPending = true;
            SwingUtilities.invokeLater(() -> {
                formattingRefreshPending = false;
                refreshFormatting();
            });
        }
    }

    private void refreshFormatting() {
        StyledDocument document = (StyledDocument) textField.getDocument();
        try {
            int[] styles = formattingStyles(document.getText(0, document.getLength()));
            stylingFormatting = true;
            try {
                for (int start = 0; start < styles.length;) {
                    int end = start + 1;
                    while (end < styles.length && styles[end] == styles[start]) {
                        end++;
                    }
                    SimpleAttributeSet attributes = new SimpleAttributeSet();
                    StyleConstants.setBold(attributes, (styles[start] & 1) != 0);
                    StyleConstants.setItalic(attributes, (styles[start] & 2) != 0);
                    StyleConstants.setUnderline(attributes, (styles[start] & 4) != 0);
                    attributes.addAttribute(HIDDEN_FORMATTING_MARKER, (styles[start] & 8) != 0);
                    document.setCharacterAttributes(start, end - start, attributes, false);
                    start = end;
                }
            } finally {
                stylingFormatting = false;
            }
        } catch (BadLocationException ex) {
            LOG.log(Level.WARNING, "Could not style notes formatting", ex);
        }
    }

    private static int[] formattingStyles(String text) {
        List<FormattingToken> tokens = new ArrayList<>();
        List<FormattingToken> stack = new ArrayList<>();
        for (int offset = 0; offset < text.length();) {
            int length = NotesUtils.formattingMarkerLength(text, offset);
            if (length == 0) {
                offset++;
                continue;
            }
            boolean closing = text.charAt(offset + 1) == '/';
            char tag = text.charAt(offset + (closing ? 2 : 1));
            FormattingToken token = new FormattingToken(offset, length, tag, closing);
            tokens.add(token);
            if (!closing) {
                stack.add(token);
            } else if (!stack.isEmpty() && stack.get(stack.size() - 1).tag == tag) {
                FormattingToken opening = stack.remove(stack.size() - 1);
                opening.matched = true;
                token.matched = true;
            }
            offset += length;
        }

        int[] styles = new int[text.length()];
        int[] active = new int[3];
        int offset = 0;
        for (FormattingToken token : tokens) {
            while (offset < token.offset) {
                styles[offset++] = activeMask(active);
            }
            if (token.matched && token.closing) {
                active[tagIndex(token.tag)]--;
            }
            int style = activeMask(active);
            int markerStyle = token.matched ? style | 8 : style;
            while (offset < token.offset + token.length) {
                styles[offset++] = markerStyle;
            }
            if (token.matched && !token.closing) {
                active[tagIndex(token.tag)]++;
            }
        }
        while (offset < styles.length) {
            styles[offset++] = activeMask(active);
        }
        return styles;
    }

    private static int tagIndex(char tag) {
        return switch (tag) {
            case 'b' -> 0;
            case 'i' -> 1;
            case 'u' -> 2;
            default -> throw new IllegalArgumentException("Unsupported formatting tag: " + tag);
        };
    }

    private static int activeMask(int[] active) {
        return (active[0] > 0 ? 1 : 0) | (active[1] > 0 ? 2 : 0) | (active[2] > 0 ? 4 : 0);
    }

    static boolean isHiddenFormattingMarker(AttributeSet attributes) {
        return Boolean.TRUE.equals(attributes.getAttribute(HIDDEN_FORMATTING_MARKER));
    }

    private static final class FormattingToken {
        final int offset;
        final int length;
        final char tag;
        final boolean closing;
        boolean matched;

        FormattingToken(int offset, int length, char tag, boolean closing) {
            this.offset = offset;
            this.length = length;
            this.tag = tag;
            this.closing = closing;
        }
    }

    void toggleBullets() {
        toggleLinePrefix(BULLET);
    }

    void toggleChecklist() {
        toggleLinePrefix(UNCHECKED);
    }

    void setAllChecklistItemsCompleted(boolean completed) {
        if (!canEditNotes()) {
            return;
        }
        String text = documentText();
        String updated = NotesUtils.setChecklistCompletion(text, completed);
        if (updated == text) {
            return;
        }
        int dot = textField.getCaret().getDot();
        int mark = textField.getCaret().getMark();
        try {
            replaceText(0, text.length(), updated, true);
            textField.getCaret().setDot(mark);
            textField.getCaret().moveDot(dot);
            if (isHTMLMode()) {
                setHTMLMode();
            }
        } catch (BadLocationException ex) {
            LOG.log(Level.WARNING, "Could not update checklist items", ex);
        }
    }

    private void toggleLinePrefix(String target) {
        int selectionStart = textField.getSelectionStart();
        int selectionEnd = textField.getSelectionEnd();
        String text = documentText();
        int start = text.lastIndexOf('\n', selectionStart - 1) + 1;
        int lastSelected = selectionEnd > selectionStart ? selectionEnd - 1 : selectionEnd;
        int end = text.indexOf('\n', lastSelected);
        end = end < 0 ? text.length() : end;
        String[] lines = text.substring(start, end).split("\n", -1);
        boolean remove = true;
        for (String line : lines) {
            String prefix = linePrefix(line);
            if (target.equals(BULLET) ? !prefix.equals(BULLET)
                    : !prefix.equals(UNCHECKED) && !prefix.equals(CHECKED)) {
                remove = false;
                break;
            }
        }
        StringBuilder replacement = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                replacement.append('\n');
            }
            String line = lines[i];
            String prefix = linePrefix(line);
            boolean alreadyTarget = target.equals(BULLET) ? prefix.equals(BULLET)
                    : prefix.equals(UNCHECKED) || prefix.equals(CHECKED);
            replacement.append(remove ? line.substring(prefix.length())
                    : alreadyTarget ? line : target + line.substring(prefix.length()));
        }
        textField.select(start, end);
        limitRejected = false;
        textField.replaceSelection(replacement.toString());
        if (!limitRejected) {
            if (selectionStart == selectionEnd) {
                String oldPrefix = linePrefix(lines[0]);
                String newPrefix = linePrefix(replacement.toString());
                int offset = selectionStart - start - oldPrefix.length() + newPrefix.length();
                textField.setCaretPosition(start + Math.max(0, Math.min(offset, replacement.length())));
            } else {
                textField.select(start, start + replacement.length());
            }
        } else {
            textField.select(selectionStart, selectionEnd);
        }
    }

    private static String linePrefix(String line) {
        if (line.startsWith(BULLET)) {
            return BULLET;
        }
        if (line.startsWith(UNCHECKED)) {
            return UNCHECKED;
        }
        return line.startsWith(CHECKED) ? CHECKED : "";
    }

    private void scheduleChecklistRefresh() {
        if (!checklistRefreshPending) {
            checklistRefreshPending = true;
            SwingUtilities.invokeLater(() -> {
                checklistRefreshPending = false;
                refreshChecklists();
            });
        }
    }

    private void refreshChecklists() {
        StyledDocument document = (StyledDocument) textField.getDocument();
        try {
            String text = document.getText(0, document.getLength());
            Set<Integer> positions = new HashSet<>();
            for (int i = 0; i + 1 < text.length(); i++) {
                char character = text.charAt(i);
                if ((character == UNCHECKED.charAt(0) || character == CHECKED.charAt(0))
                        && text.charAt(i + 1) == ' ' && isChecklistLineStart(text, i)) {
                    positions.add(i);
                }
            }
            List<int[]> stale = new ArrayList<>();
            for (int offset = 0; offset < document.getLength();) {
                Element element = document.getCharacterElement(offset);
                int end = Math.min(element.getEndOffset(), document.getLength());
                Object component = StyleConstants.getComponent(element.getAttributes());
                if (component != null) {
                    if (end == offset + 1 && positions.contains(offset)
                            && component instanceof JCheckBox
                            && ((JCheckBox) component).isSelected() == (text.charAt(offset) == CHECKED.charAt(0))) {
                        positions.remove(offset);
                    } else {
                        stale.add(new int[]{offset, end - offset});
                    }
                }
                offset = end;
            }
            stylingChecklists = true;
            try {
                for (int[] range : stale) {
                    document.setCharacterAttributes(range[0], range[1], SimpleAttributeSet.EMPTY, true);
                }
                for (int offset : positions) {
                    Position position = document.createPosition(offset + 1);
                    JCheckBox checkbox = new JCheckBox();
                    checkbox.setOpaque(false);
                    checkbox.setSelected(text.charAt(offset) == CHECKED.charAt(0));
                    checkbox.setEnabled(textField.isEnabled() && textField.isEditable());
                    NotesHtmlEditorKit.alignCheckbox(checkbox, textField);
                    checkbox.getAccessibleContext().setAccessibleName(
                            org.openide.util.NbBundle.getMessage(NotesEditorField.class, "notes.checklist.item"));
                    checkbox.addActionListener(event -> toggleChecklistItem(position, checkbox.isSelected()));
                    SimpleAttributeSet attributes = new SimpleAttributeSet();
                    StyleConstants.setComponent(attributes, checkbox);
                    document.setCharacterAttributes(offset, 1, attributes, true);
                }
            } finally {
                stylingChecklists = false;
            }
        } catch (BadLocationException ex) {
            LOG.log(Level.WARNING, "Could not update checklist controls", ex);
        }
    }

    private void toggleChecklistItem(Position position, boolean selected) {
        if (!textField.isEnabled() || !textField.isEditable()) {
            return;
        }

        try {
            StyledDocument document = (StyledDocument) textField.getDocument();
            int offset = position.getOffset() - 1;
            String text = document.getText(0, document.getLength());
            if (offset < 0 || offset >= text.length()) {
                LOG.warning("Could not locate checklist item");
                return;
            }
            char old = text.charAt(offset);
            if ((old == UNCHECKED.charAt(0) || old == CHECKED.charAt(0))
                    && offset + 1 < text.length() && text.charAt(offset + 1) == ' '
                    && isChecklistLineStart(text, offset)) {
                ((AbstractDocument) document).replace(offset, 1,
                        selected ? CHECKED.substring(0, 1) : UNCHECKED.substring(0, 1), null);
            }
        } catch (BadLocationException ex) {
            LOG.log(Level.WARNING, "Could not update checklist item", ex);
        }
    }

    private static boolean isChecklistLineStart(String text, int offset) {
        if (offset == 0) {
            return true;
        }
        return switch (text.charAt(offset - 1)) {
            case '\n', '\r', '\u0085', '\u2028', '\u2029' -> true;
            default -> false;
        };
    }

    private void togglePreviewChecklistItem(int offset, boolean selected) {
        try {
            toggleChecklistItem(textField.getDocument().createPosition(offset + 1), selected);
        } catch (BadLocationException ex) {
            LOG.log(Level.WARNING, "Could not locate preview checklist item", ex);
        }
    }

    private void updateChecklistEnabled() {
        StyledDocument document = (StyledDocument) textField.getDocument();
        for (int offset = 0; offset < document.getLength();) {
            Element element = document.getCharacterElement(offset);
            Object component = StyleConstants.getComponent(element.getAttributes());
            if (component instanceof JCheckBox) {
                ((JCheckBox) component).setEnabled(textField.isEnabled() && textField.isEditable());
            }
            offset = Math.min(element.getEndOffset(), document.getLength());
        }
    }

    public void insert(String text) {
        if (isTextMode()) {
            textField.insert(text);
        } else {
            textField.append(text);
            htmlField.setText(documentText());
        }
    }

    public void scrollToTop() {
        SwingUtilities.invokeLater(() -> {
            getViewport().setViewPosition(new Point(0,0));
        });
    }

    public class NotesTextField extends JEditorPane {

        /** Constructs a new instance. */
        public NotesTextField() {
            super();
            super.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
            super.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
            super.setFont(new JTextField().getFont());
            super.setEditorKit(new NotesEditorKit());
            super.setEditable(true);
            super.setBackground(TEXT_BG);
            super.setForeground(TEXT_FG);
            super.setFocusable(true);
            super.setPreferredSize(new Dimension(10, 34));
            super.addKeyListener(new KeyAdapter() {
                @Override
                public void keyPressed(KeyEvent e) {
                    if (e.getKeyCode() == KeyEvent.VK_TAB) {
                        e.consume();
                        if (e.isShiftDown()) {
                            KeyboardFocusManager.getCurrentKeyboardFocusManager().focusPreviousComponent();
                        } else {
                            KeyboardFocusManager.getCurrentKeyboardFocusManager().focusNextComponent();
                        }
                    }
                }
            });
        }

        public void insert(String string) {
            insert(string, getCaretPosition());
        }

        public void append(String string) {
            insert(string, getDocument().getLength());
        }
        
        private void insert(String string, int caretPos) {
            if (string == null || string.length() == 0) {
                return;
            }
            String text = documentText();
            if (caretPos > 0 && !Character.isWhitespace(text.charAt(caretPos - 1))) {
                string = " " + string;
            }
            if (caretPos < text.length() && !Character.isWhitespace(text.charAt(caretPos))) {
                string = string + " ";
            }
            // insert the string at the caret position
            try {
                this.getDocument().insertString(caretPos, string, null);

            } catch (BadLocationException ble) {
                LOG.log(java.util.logging.Level.WARNING, "Could not insert notes text", ble);
            }
        }
    }

    public final class NotesHTMLField extends JEditorPane implements HyperlinkListener {

        /** Constructs a new instance. */
        public NotesHTMLField() {
            super();
            super.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
            super.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
            super.setFont(new JTextField().getFont());
            super.setEditorKitForContentType("text/html", new NotesHtmlEditorKit(
                    NotesEditorField.this::togglePreviewChecklistItem,
                    () -> textField.isEnabled() && textField.isEditable()));
            super.setContentType("text/html");
            super.setEditable(false);
            super.setEnabled(true);
            super.setFocusable(true);
            super.setBackground(HTML_BG);
            super.setForeground(HTML_FG);
            super.setPreferredSize(new Dimension(10, 34));
            super.addHyperlinkListener(this);
        }

        @Override
        public void setText(String text) {
            super.setText(NotesUtils.text2html(text == null ? "" : text));
        }

        @Override
        public void hyperlinkUpdate(HyperlinkEvent e) {
            if (e.getEventType() != HyperlinkEvent.EventType.ACTIVATED) {
                return;
            }
            
            String urlStr;
            
            URL url = e.getURL();
            if (url != null) {
                urlStr = url.toExternalForm();
            } else {
                // lotus notes etc.
                urlStr = e.getDescription();
            }
            
            // Try to find and use a linker
            NotesLinker linker = NotesLinkerLookup.instance().getHandler(urlStr);            
            if (linker != null) {
                linker.openUserLink(urlStr);
                return;
            }

            // If a valid URL open using Runtime
            if (url != null) {
                Open.open(url);
                return;
            }

            // Try Desktop browse (for lotus notes etc. links)
            NotesUtils.openLinkWithDesktop(urlStr);
        }

        @Override
        public void setEditable(boolean editable) {
            super.setEditable(false);
        }

        @Override
        public String getText() {
            throw new UnsupportedOperationException("Not supported.");
        }
        
    }

    private final static Color HTML_BG = new Color(255, 255, 204);
    private final static Color HTML_FG = Color.BLACK;
    private final static Color TEXT_BG = Color.WHITE;
    private final static Color TEXT_FG = Color.BLACK;
    private final NotesTextField textField;
    private final NotesHTMLField htmlField;
    private final UndoManager undoManager = new UndoManager();
    private boolean editing;
    private boolean loading;
    private boolean historyChange;
    private boolean batchChange;
    private boolean limitRejected;
    private boolean stylingChecklists;
    private boolean checklistRefreshPending;
    private boolean stylingFormatting;
    private boolean formattingRefreshPending;

}
