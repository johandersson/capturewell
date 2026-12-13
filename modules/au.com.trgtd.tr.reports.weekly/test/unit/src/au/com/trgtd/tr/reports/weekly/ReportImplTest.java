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
package au.com.trgtd.tr.reports.weekly;

import static org.junit.Assert.*;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.xml.parsers.DocumentBuilderFactory;
import net.sf.jasperreports.engine.JRPrintElement;
import net.sf.jasperreports.engine.JRPrintFrame;
import net.sf.jasperreports.engine.JRPrintText;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.type.ModeEnum;
import org.junit.Test;

public class ReportImplTest {

    @Test
    public void testGetID() {
        ReportImpl instance = new ReportImpl();
        assertEquals("tr.reports.weekly", instance.getID());
    }

    @Test
    public void overdueHeadingsStandOutInBothWeeklyReports() throws Exception {
        String xml = "<data><actions>"
                + action("SCHEDULED", "Scheduled task")
                + action("DOASAP", "Next task")
                + action("DELEGATED", "Delegated task")
                + "</actions></data>";
        Path reports = Path.of("release", "resource", "reports").toAbsolutePath();
        for (String name : List.of("Weekly", "WeeklyLTR")) {
            for (boolean includeOverdue : List.of(true, false)) {
                Map<String, Object> params = new HashMap<>();
                params.put("SUBREPORT_DIR", reports + java.io.File.separator);
                params.put("XML_DATA_DOCUMENT", DocumentBuilderFactory.newInstance()
                        .newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))));
                params.put("paramTodayStart", 2L);
                params.put("paramTodayEnd", 3L);
                params.put("paramWeekStart", 4L);
                params.put("paramWeekEnd", 10L);
                params.put("paramDate", new Date(0));
                params.put("paramOverdue", includeOverdue);
                JasperPrint print = JasperFillManager.fillReport(reports.resolve(name + ".jasper").toString(), params);
                List<JRPrintText> texts = new ArrayList<>();
                print.getPages().forEach(page -> collectText(page.getElements(), texts));
                for (String description : List.of("Scheduled task", "Next task", "Delegated task")) {
                    assertEquals(name + ": " + description, includeOverdue, texts.stream()
                            .anyMatch(text -> description.equals(text.getFullText())));
                }
                for (String label : List.of("Overdue Scheduled", "Overdue Do ASAP", "Overdue Delegated")) {
                    List<JRPrintText> headings = texts.stream()
                            .filter(text -> label.equals(text.getFullText())).toList();
                    assertEquals(name + ": " + label, includeOverdue ? 1 : 0, headings.size());
                    if (includeOverdue) {
                        JRPrintText heading = headings.get(0);
                        assertTrue(label, heading.isBold());
                        assertEquals(label, ModeEnum.OPAQUE, heading.getMode());
                        assertNotEquals(label, Color.WHITE, heading.getBackcolor());
                        assertNull(label, heading.getTextTruncateIndex());
                    }
                }
                assertTrue(name, JasperExportManager.exportReportToPdf(print).length > 0);
            }
        }
    }

    private static String action(String type, String description) {
        return "<action><descr>" + description + "</descr><done>false</done>"
                + "<action-date-idx>1</action-date-idx><due-date-idx>1</due-date-idx>"
                + "<state><type>" + type + "</type><to>Alex</to></state>"
                + "<context>Home</context><topic>Home</topic></action>";
    }

    private static void collectText(List<JRPrintElement> elements, List<JRPrintText> texts) {
        for (JRPrintElement element : elements) {
            if (element instanceof JRPrintText) {
                texts.add((JRPrintText) element);
            } else if (element instanceof JRPrintFrame) {
                collectText(((JRPrintFrame) element).getElements(), texts);
            }
        }
    }
}
