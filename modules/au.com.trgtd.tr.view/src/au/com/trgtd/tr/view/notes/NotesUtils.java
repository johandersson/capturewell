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

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.text.StringEscapeUtils;
import org.openide.util.NbBundle;

/**
 * Static utility methods.
 *
 * @author Jeremy Moore
 */
public class NotesUtils {
    public static final int MAX_CHARACTERS = 50_000;
    
    private static final Logger LOG = Logger.getLogger("tr.view.notes.utils");
    private static final Pattern LINK_SEGMENTS = Pattern.compile(
            "\\[/?[biu]\\]|\\[[^\\[\\]]+\\]|(?:(?!\\[/?[biu]\\])\\S)++");
    private static final Pattern CHECKLIST_MARKER = Pattern.compile("(?m)^[\u2610\u2611](?= )");

    /** Whether notes contain an editable checklist item. */
    public static boolean hasChecklist(String text) {
        return text != null && CHECKLIST_MARKER.matcher(text).find();
    }

    static String setChecklistCompletion(String text, boolean completed) {
        Matcher matcher = CHECKLIST_MARKER.matcher(text);
        char target = completed ? '\u2611' : '\u2610';
        StringBuilder updated = null;
        while (matcher.find()) {
            if (text.charAt(matcher.start()) != target) {
                if (updated == null) {
                    updated = new StringBuilder(text);
                }
                updated.setCharAt(matcher.start(), target);
            }
        }
        return updated == null ? text : updated.toString();
    }
    
    private final static String[] SCHEMES = {
        "http://",
        "https://",
        "file:/",
        "ref:",
        "notes://",
        "outlook:"
    };
    
    /**
     * Converts a text string to HTML for rendering. Replaces recognized URL
     * strings within the string. URL strings in the following format are
     * recognized:
     *      (scheme)(word)
     *      [(scheme)(anything)]
     *      [(scheme)(anything)|(anything)]
     * where:
     *      (scheme) is any of "http://", "https://", "file:/", "www."
     *      (word) denotes any contiguous non-whitespace characters
     *      (anything) denotes any sequence or characters including whitespace
     *      [, ] and | are literal characters
     *
     * @param text the text to convert to HTML.
     * @return The HTML string.
     */
    public static String text2html(String text) {
        text = (text == null) ? "" : text;
        boolean truncated = text.length() > MAX_CHARACTERS;
        if (truncated) {
            int end = Character.isHighSurrogate(text.charAt(MAX_CHARACTERS - 1))
                    ? MAX_CHARACTERS - 1 : MAX_CHARACTERS;
            text = text.substring(0, end);
        }
        String source = text;
        text = StringEscapeUtils.escapeXml10(text);
        text = convertURLs(text);
        text = renderChecklistMarkers(text, source);
        text = preserveWhitespace(text);
        text = fixProblems(text);
        String notice = truncated ? "<br><i>" + StringEscapeUtils.escapeXml10(
                NbBundle.getMessage(NotesUtils.class, "notes.preview.limit", MAX_CHARACTERS)) + "</i>" : "";
        return "<html><body>" + text + notice + "</body></html>";
    }

    private static String renderChecklistMarkers(String text, String source) {
        // Escaping and link rendering change character offsets, but preserve line order.
        int[] sourceLines = lineNumbers(source);
        Map<Integer, Integer> offsets = new HashMap<>();
        Matcher sourceMarkers = CHECKLIST_MARKER.matcher(source);
        while (sourceMarkers.find()) {
            offsets.put(sourceLines[sourceMarkers.start()], sourceMarkers.start());
        }
        int[] renderedLines = lineNumbers(text);
        Matcher matcher = CHECKLIST_MARKER.matcher(text);
        StringBuilder html = new StringBuilder();
        while (matcher.find()) {
            Integer offset = offsets.get(renderedLines[matcher.start()]);
            String replacement = offset != null && source.charAt(offset) == matcher.group().charAt(0)
                    ? "<input type=\"checkbox\" name=\"" + offset + "\""
                            + (matcher.group().equals("\u2611") ? " checked>" : ">")
                    : matcher.group();
            matcher.appendReplacement(html, replacement);
        }
        return matcher.appendTail(html).toString();
    }

    private static int[] lineNumbers(String text) {
        int[] lines = new int[text.length() + 1];
        int line = 0;
        for (int i = 0; i < text.length(); i++) {
            lines[i] = line;
            char character = text.charAt(i);
            if (character == '\r' || character == '\n' && (i == 0 || text.charAt(i - 1) != '\r')
                    || character == '\u0085' || character == '\u2028' || character == '\u2029') {
                line++;
            }
        }
        lines[text.length()] = line;
        return lines;
    }
    
    /** Returns searchable note text without the lightweight formatting markers. */
    public static String withoutFormatting(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder plain = null;
        int copied = 0;
        for (int offset = text.indexOf('['); offset >= 0; offset = text.indexOf('[', offset + 1)) {
            int length = formattingMarkerLength(text, offset);
            if (length > 0) {
                if (plain == null) {
                    plain = new StringBuilder(text.length());
                }
                plain.append(text, copied, offset);
                copied = offset + length;
            }
        }
        return plain == null ? text : plain.append(text, copied, text.length()).toString();
    }

    /** Length of a supported formatting marker at a valid character offset, or zero. */
    public static int formattingMarkerLength(String text, int offset) {
        if (text.charAt(offset) != '[') {
            return 0;
        }
        int tag = offset + 1;
        if (tag < text.length() && text.charAt(tag) == '/') {
            tag++;
        }
        if (tag + 1 < text.length() && text.charAt(tag + 1) == ']') {
            char character = text.charAt(tag);
            if (character == 'b' || character == 'i' || character == 'u') {
                return tag + 2 - offset;
            }
        }
        return 0;
    }

    /**
     * Replaces recognized URL strings in a string.
     * @param string The given string.
     * @return The converted string.
     */
    private static String convertURLs(String string) {
        
        StringBuilder sb = new StringBuilder();
        ArrayDeque<String> formats = new ArrayDeque<>();
        
        int lastEnd = 0;
        
        // match: [...] or contiguous non-whitespace
        Matcher matcher = LINK_SEGMENTS.matcher(string);
        while (matcher.find()) {
            
            String skipped = string.substring(lastEnd, matcher.start());
            sb.append(skipped);
            
            String segment = string.substring(matcher.start(), matcher.end());
            
            if (segment.equals("[b]") || segment.equals("[i]") || segment.equals("[u]")) {
                if (formats.size() < 16) {
                    String tag = segment.substring(1, 2);
                    formats.push(tag);
                    sb.append('<').append(tag).append('>');
                } else {
                    sb.append(segment);
                }
            } else if (segment.equals("[/b]") || segment.equals("[/i]") || segment.equals("[/u]")) {
                String tag = segment.substring(2, 3);
                if (!formats.isEmpty() && formats.peek().equals(tag)) {
                    formats.pop();
                    sb.append("</").append(tag).append('>');
                } else {
                    sb.append(segment);
                }
            } else if (segment.startsWith("[")) {
                sb.append(processBracketed(segment));
            } else {
                sb.append(processNotBracketed(segment));
            }
            
            lastEnd = matcher.end();
        }
        
        String skipped = string.substring(lastEnd, string.length());
        sb.append(skipped);
        while (!formats.isEmpty()) {
            sb.append("</").append(formats.pop()).append('>');
        }
        
        return sb.toString();
    }

    /**
     * Finds distinct HTTP/HTTPS and file links using the notes' plain and bracketed link syntax.
     * Bracketed links may include a display label after a vertical bar.
     */
    public static List<NotesLink> findExternalLinks(String... texts) {
        List<NotesLink> links = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String text : texts) {
            if (text == null) {
                continue;
            }
            Matcher matcher = LINK_SEGMENTS.matcher(text);
            int limit = Math.min(text.length(), MAX_CHARACTERS);
            matcher.region(0, limit);
            while (matcher.find()) {
                if (text.length() > limit && matcher.end() == limit
                        && !Character.isWhitespace(text.charAt(limit))) {
                    continue;
                }
                String segment = matcher.group();
                boolean bracketed = segment.startsWith("[");
                if (bracketed) {
                    segment = segment.substring(1, segment.length() - 1);
                }
                int separator = bracketed ? segment.indexOf('|') : -1;
                String url = (separator < 0 ? segment : segment.substring(0, separator)).strip();
                boolean file = url.regionMatches(true, 0, "file:/", 0, 6);
                if (!file && !url.regionMatches(true, 0, "http://", 0, 7)
                        && !url.regionMatches(true, 0, "https://", 0, 8)) {
                    continue;
                }
                try {
                    // Legacy bracketed file links can contain unescaped spaces.
                    URI uri = new URI(file ? url.replace(" ", "%20") : url);
                    if (file && (uri.getPath() == null || !uri.getPath().startsWith("/"))) {
                        LOG.fine("Ignoring file link without an absolute path");
                        continue;
                    }
                    if (!file && uri.getHost() == null) {
                        LOG.fine("Ignoring web link without a valid host");
                        continue;
                    }
                    String target = uri.toString();
                    if (seen.add(target)) {
                        links.add(new NotesLink(target,
                                separator < 0 ? null : segment.substring(separator + 1)));
                    }
                } catch (URISyntaxException ex) {
                    LOG.fine("Ignoring malformed external link");
                }
            }
        }
        return links;
    }
    
    /**
     * Processes a square bracketed term.
     * @param string In the form of: "[" + x + "]" or: "[" + x + "|" + y + "]".
     * @return If x is a recognized URL return the appropriate HTML A tag,
     * otherwise return the input string.
     */
    private static String processBracketed(String string) {
        
//        String url, txt, str = string.substring(1, string.length() - 1);        
//        for (int i = 0; i < SCHEMES.length; i++) {            
//            if (str.startsWith(SCHEMES[i])) {                
//                int p = str.indexOf("|");
//                if (p == -1) {
//                    url = str;
//                    txt = str;
//                } else {
//                    url = str.substring(0, p);
//                    txt = str.substring(p + 1);
//                }                 
//                return "<a href=\"" + url + "\">" + txt + "</a>";
//            }
//        }        
//        return string;

        
        // remove square brackets from beginning and end
        String str = string.substring(1, string.length() - 1);        
        
        // get URI part and text part
        String uri;
        String txt;
        int p = str.indexOf("|");
        if (p == -1) {
            uri = str;
            txt = str;
        } else {
            uri = str.substring(0, p);
            txt = str.substring(p + 1);
        }                 
        
        if (hasRecognizedScheme(uri) || isValidURI(uri)) {
            return "<a href=\"" + uri + "\">" + txt + "</a>";
        } else {
            return string;            
        }
    }
    
    /**
     * For a given string of contiguous non-whitespace characters, determines
     * whether it is a recognized URL string and if so returns a corresponding
     * HTML A tag.
     * @param string A string of contiguous non-whitespace characters.
     * @return If the string is a recognized, the corresponding HTML A tag
     * string, otherwise the original string is returned.
     */
    private static String processNotBracketed(String string) {
        
//        for (int i = 0; i < SCHEMES.length; i++) {
//            if (string.startsWith(SCHEMES[i])) {
//                String url = string;
//                return "<a href=\"" + url + "\">" + string + "</a>";
//            }
//        }
//        return string;        
        if (hasRecognizedScheme(string) || isValidURI(string)) {
            return "<a href=\"" + string + "\">" + string + "</a>";
        } else {
            return string;            
        }
    }
    
    private static boolean hasRecognizedScheme(String string) {
        if (string == null || string.trim().length() == 0) {
            return false;
        }
        for (String scheme : SCHEMES) {
            if (string.startsWith(scheme)) {
                return true;
            }
        }
        return false;
    }
    
    private static boolean isValidURI(String string) {
        
        if (string == null || string.trim().length() == 0) {
            return false;
        }
        
        // A URI must have a scheme so must contain ":/" but not as the first
        // or last characters
        int index = string.indexOf(":/");
        if (index < 1 || index > string.length() -3) { 
            return false;
        }

        try {
            URI uri = new URI(string);
            return true;
        } catch (URISyntaxException ex) {
            return false;
        }
    }
    
    /**
     * Preserves whitespace in HTML for a given string.
     */
    private static String preserveWhitespace(String html) {
        
        // replace line terminators
        html = html.replace("\r\n", "<br>"); // carriage return + newline
        html = html.replace("\r", "<br>");   // carriage return
        html = html.replace("\n", "<br>");   // newline
        
        // replace whitespace
        html = html.replace("\u0020\u0020", "&nbsp;&nbsp;");  // pairs of spaces
        html = html.replace("\u000B", "&nbsp;");              // vertical tab
        html = html.replace("\t", "&nbsp;");                  // tab
        html = html.replace("\f", "&nbsp;");                  // form feed
        html = html.replace("\r", "&nbsp;");                  // carriage return
        
        return html;
    }
    
    /** Fix residual problems in HTML string. */
    private static String fixProblems(String html) {
        return html.replace("&apos;", "'"); // put back apostrophes
    }

    public static void openLinkWithDesktop(String urlStr) {
        
        LOG.log(Level.INFO, "Desktop browse URI string: {0}", urlStr);

        if (!Desktop.isDesktopSupported()) {
            LOG.log(Level.SEVERE, "Cannot open link. Desktop not supported.");
            return;
        }
        
        URI uri;
        try {
            uri = new URI(urlStr);
        } catch (URISyntaxException usex) {
            LOG.log(Level.INFO, usex.getMessage());
            return;
        }
        
        try {
            Desktop.getDesktop().browse(uri);
        } catch (IOException ioex) {
            LOG.log(Level.INFO, ioex.getMessage());
        }
    }
    
}



