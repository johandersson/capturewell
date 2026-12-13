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
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.event.*;
import java.net.URL;
import java.util.logging.Logger;
import javax.swing.*;
import javax.swing.event.HyperlinkEvent;
import javax.swing.event.HyperlinkListener;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.DocumentFilter;
import javax.swing.text.DefaultEditorKit;
import javax.swing.text.EditorKit;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.undo.CompoundEdit;
import javax.swing.undo.UndoManager;

final class NotesEditorField extends JScrollPane {

    private final static Logger LOG = Logger.getLogger("tr.notes.editor");
    private static final String BULLET = "\u2022 ";
    
    public NotesEditorField() {
        super();
        setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_ALWAYS);
        textField = new NotesTextField();
        textField.getDocument().addUndoableEditListener(event -> {
            if (!loading) {
                if (compoundEdit == null) {
                    undoManager.addEdit(event.getEdit());
                } else {
                    compoundEdit.addEdit(event.getEdit());
                    compoundHasEdits = true;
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
            public void replace(FilterBypass bypass, int offset, int length, String text, AttributeSet attributes)
                    throws BadLocationException {
                int current = bypass.getDocument().getLength();
                long updated = (long) current - length + (text == null ? 0 : text.length());
                if (loading || updated <= NotesUtils.MAX_CHARACTERS || updated <= current) {
                    if (loading) {
                        bypass.replace(offset, length, text, attributes);
                    } else {
                        compoundEdit = new CompoundEdit();
                        compoundHasEdits = false;
                        try {
                            bypass.replace(offset, length, text, attributes);
                        } finally {
                            compoundEdit.end();
                            if (compoundHasEdits) {
                                undoManager.addEdit(compoundEdit);
                            }
                            compoundEdit = null;
                        }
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
                if (htmlField.isEnabled() && e.getClickCount() == 2) {
                    e.consume();
                    setTextMode();
                    textField.requestFocusInWindow();
                }
            }
        });
        setHTMLMode();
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
                String text = textField.getText();
                int start = text.lastIndexOf('\n', caret - 1) + 1;
                int end = text.indexOf('\n', caret);
                end = end < 0 ? text.length() : end;
                if (textField.getSelectionStart() == textField.getSelectionEnd()
                        && text.startsWith(BULLET, start) && caret >= start + BULLET.length()) {
                    if (text.substring(start + BULLET.length(), end).isBlank()) {
                        textField.select(start, end);
                        textField.replaceSelection("");
                    } else {
                        textField.replaceSelection("\n" + BULLET);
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
    }

    public void setEditable(boolean editable) {
        textField.setEditable(editable);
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

        htmlField.setText(textField.getText());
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

    public void setText(String text) {
        loading = true;
        try {
            textField.setText(text);
        } finally {
            loading = false;
            undoManager.discardAllEdits();
        }
        if (isHTMLMode()) {
            htmlField.setText(text);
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
        }
    }

    void toggleBullets() {
        int selectionStart = textField.getSelectionStart();
        int selectionEnd = textField.getSelectionEnd();
        String text = textField.getText();
        int start = text.lastIndexOf('\n', selectionStart - 1) + 1;
        int lastSelected = selectionEnd > selectionStart ? selectionEnd - 1 : selectionEnd;
        int end = text.indexOf('\n', lastSelected);
        end = end < 0 ? text.length() : end;
        String[] lines = text.substring(start, end).split("\n", -1);
        boolean remove = true;
        for (String line : lines) {
            if (!line.startsWith(BULLET)) {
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
            replacement.append(remove ? line.substring(BULLET.length())
                    : line.startsWith(BULLET) ? line : BULLET + line);
        }
        textField.select(start, end);
        limitRejected = false;
        textField.replaceSelection(replacement.toString());
        if (!limitRejected) {
            if (selectionStart == selectionEnd) {
                int offset = selectionStart - start + (remove ? -BULLET.length() : BULLET.length());
                textField.setCaretPosition(start + Math.max(0, Math.min(offset, replacement.length())));
            } else {
                textField.select(start, start + replacement.length());
            }
        } else {
            textField.select(selectionStart, selectionEnd);
        }
    }

    public void insert(String text) {
        if (isTextMode()) {
            textField.insert(text);
        } else {
            textField.append(text);
            htmlField.setText(textField.getText());
        }
    }

    public void scrollToTop() {
        SwingUtilities.invokeLater(() -> {
            getViewport().setViewPosition(new Point(0,0));
        });
    }

    public class NotesTextField extends JEditorPane {

        private final static String CONTENT_TYPE_TEXT = "text/plain";
        private final EditorKit editorKitTEXT = createEditorKitForContentType(CONTENT_TYPE_TEXT);

        /** Constructs a new instance. */
        public NotesTextField() {
            super();
            super.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
            super.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
            super.setFont(new JTextField().getFont());
            super.setEditorKitForContentType(CONTENT_TYPE_TEXT, editorKitTEXT);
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
            insert(string, getText().length());
        }
        
        private void insert(String string, int caretPos) {
            if (string == null || string.length() == 0) {
                return;
            }
            String text = getText();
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
            super.setEditorKitForContentType("text/html", new HTMLEditorKit());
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
    private CompoundEdit compoundEdit;
    private boolean compoundHasEdits;
    private boolean editing;
    private boolean loading;
    private boolean limitRejected;

}
