/*
 * Mind Like Water is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License, version 3 or later.
 */
package au.com.trgtd.tr.reports.someday;

import static org.junit.Assert.*;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.xml.parsers.DocumentBuilderFactory;
import net.sf.jasperreports.engine.JRDataSource;
import net.sf.jasperreports.engine.JRElement;
import net.sf.jasperreports.engine.JRField;
import net.sf.jasperreports.engine.JRPrintElement;
import net.sf.jasperreports.engine.JRPrintFrame;
import net.sf.jasperreports.engine.JRPrintText;
import net.sf.jasperreports.engine.JRStaticText;
import net.sf.jasperreports.engine.JRTextField;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.data.JRXmlDataSource;
import net.sf.jasperreports.engine.util.JRLoader;
import net.sf.jasperreports.engine.xml.JRXmlWriter;
import net.sf.jasperreports.export.SimpleExporterInput;
import net.sf.jasperreports.export.SimpleOutputStreamExporterOutput;
import net.sf.jasperreports.poi.export.JRXlsExporter;
import org.junit.Test;

public class ReportTemplatesTest {

    @Test
    public void reportSourcesAndCompiledTemplatesHaveNoAustralianWebsite() throws Exception {
        List<Path> reports;
        try (Stream<Path> paths = Files.walk(Path.of(".."))) {
            reports = paths.filter(Files::isRegularFile)
                    .filter(path -> !path.toString().replace('\\', '/').contains("/build/"))
                    .filter(path -> path.toString().endsWith(".jasper")
                            || path.toString().endsWith(".jrxml")
                            || path.toString().endsWith(".fo.xml"))
                    .collect(Collectors.toList());
        }
        assertTrue("No reports found", !reports.isEmpty());
        for (Path path : reports) {
            String contents;
            if (path.toString().endsWith(".jasper")) {
                JasperReport report = (JasperReport) JRLoader.loadObject(path.toFile());
                contents = JRXmlWriter.writeReport(report, "UTF-8");
            } else {
                contents = Files.readString(path);
            }
            String lower = contents.toLowerCase(Locale.ROOT);
            assertFalse(path.toString(), lower.contains("trgtd.com.au"));
            assertFalse(path.toString(), lower.contains("thinkingrock.com.au"));
        }
    }

    @Test
    public void somedayReportsStillRenderContentAndPageNumbers() throws Exception {
        String xml = "<somedays><someday><created>2024-01-01</created>"
                + "<descr>Sample task</descr><topic>Home</topic><notes>Sample notes</notes>"
                + "</someday></somedays>";
        for (String name : List.of("SomedayA4", "SomedayLTR", "SomedayGroupA4", "SomedayGroupLTR")) {
            Path file = Path.of("release", "resource", "reports", name + ".jasper");
            JRXmlDataSource data = new JRXmlDataSource(
                    new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), "/somedays/someday");
            JasperPrint print = JasperFillManager.fillReport(file.toString(), new HashMap<>(), data);
            assertFalse(name, print.getPages().isEmpty());
            List<JRPrintElement> elements = print.getPages().get(0).getElements();
            String text = elements.stream().filter(JRPrintText.class::isInstance)
                    .map(JRPrintText.class::cast).map(JRPrintText::getFullText)
                    .collect(Collectors.joining("\n"));
            assertTrue(name, text.contains("Sample task"));
            assertTrue(name, text.contains("Sample notes"));
            assertTrue(name, text.contains("Page 1"));
            assertFalse(name, text.contains("trgtd.com.au"));
            if (name.equals("SomedayA4")) {
                byte[] pdf = JasperExportManager.exportReportToPdf(print);
                assertTrue(pdf.length > 0);
                assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
                ByteArrayOutputStream xls = new ByteArrayOutputStream();
                JRXlsExporter exporter = new JRXlsExporter();
                exporter.setExporterInput(new SimpleExporterInput(print));
                exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(xls));
                exporter.exportReport();
                assertTrue(xls.size() > 0);
            }
        }
    }

    @Test
    public void somedayReportOmitsUnsetAreaOfFocus() throws Exception {
        String xml = "<somedays><someday><created>2024-01-01</created>"
                + "<descr>Sample task</descr><topic></topic><notes></notes>"
                + "</someday></somedays>";
        Path file = Path.of("release", "resource", "reports", "SomedayA4.jasper");
        JRXmlDataSource data = new JRXmlDataSource(
                new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), "/somedays/someday");

        JasperPrint print = JasperFillManager.fillReport(file.toString(), new HashMap<>(), data);

        List<String> text = print.getPages().get(0).getElements().stream()
                .filter(JRPrintText.class::isInstance)
                .map(JRPrintText.class::cast)
                .map(JRPrintText::getFullText)
                .collect(Collectors.toList());
        assertTrue(text.contains("Sample task"));
        assertFalse(text.contains("Sample task \u2302"));
        assertFalse(text.stream().anyMatch(value -> value.contains("None")));
    }

    @Test
    public void allCompiledReportsFillWithSampleData() throws Exception {
        List<Path> reports;
        try (Stream<Path> paths = Files.walk(Path.of(".."))) {
            reports = paths.filter(Files::isRegularFile)
                    .filter(path -> path.toString().replace('\\', '/').contains("/release/resource/reports/"))
                    .filter(path -> path.toString().endsWith(".jasper"))
                    .collect(Collectors.toList());
        }
        assertFalse("No compiled reports found", reports.isEmpty());
        String xml = "<data><actions><action><descr>Sample task</descr><done>false</done>"
                + "<action-date-idx>1</action-date-idx><due-date-idx>1</due-date-idx>"
                + "<start-date-idx>1</start-date-idx><state><type>DOASAP</type>"
                + "<schd-date-idx>1</schd-date-idx><followup-date-idx>1</followup-date-idx></state>"
                + "<topic>Home</topic><context>all</context><notes>Sample notes</notes>"
                + "</action></actions></data>";
        for (Path path : reports) {
            Map<String, Object> params = new HashMap<>();
            params.put("SUBREPORT_DIR", path.getParent().toAbsolutePath() + "/");
            params.put("param-topic", "all");
            params.put("paramTopic", "all");
            params.put("paramContext", "all");
            params.put("paramDate", new Date(1704067200000L));
            params.put("paramTodayStart", 1L);
            params.put("paramTodayEnd", 2L);
            params.put("paramWeekStart", 0L);
            params.put("paramWeekEnd", Long.MAX_VALUE);
            params.put("paramFrom", 0L);
            params.put("paramTo", Long.MAX_VALUE);
            params.put("XML_DATA_DOCUMENT", DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))));
            JRDataSource data = new JRDataSource() {
                private int row = -1;

                @Override
                public boolean next() {
                    return ++row < 24;
                }

                @Override
                public Object getFieldValue(JRField field) {
                    if (field.getValueClass() == String.class) {
                        switch (field.getName()) {
                            case "descr": return "Sample task";
                            case "notes": return "Sample notes";
                            case "topic": return "Home";
                            case "context": return "all";
                            case "done": return row % 2 == 0 ? "false" : "true";
                            case "type": return new String[]{"DOASAP", "INACTIVE", "SCHEDULED", "DELEGATED"}[(row / 2) % 4];
                            default: return String.valueOf(row / 8);
                        }
                    }
                    if (field.getValueClass() == Boolean.class) return Boolean.TRUE;
                    if (field.getValueClass() == Long.class) return 0L;
                    if (field.getValueClass() == Date.class) return new Date(1704067200000L);
                    throw new IllegalArgumentException("Unexpected field type: " + field.getValueClassName());
                }
            };
            JasperReport report = (JasperReport) JRLoader.loadObject(path.toFile());
            JasperPrint print = JasperFillManager.fillReport(report, params, data);
            assertFalse(path.toString(), print.getPages().isEmpty());
            if (!path.getFileName().toString().startsWith("Overdue")) {
                List<JRPrintText> texts = new ArrayList<>();
                print.getPages().forEach(page -> collectText(page.getElements(), texts));
                List<JRPrintText> headings = texts.stream()
                        .filter(text -> new Color(0xEEF3F5).equals(text.getBackcolor()))
                        .collect(Collectors.toList());
                assertFalse("Missing heading accent: " + path, headings.isEmpty());
                for (JRPrintText heading : headings) {
                    assertNull("Heading truncated in " + path + ": " + heading.getFullText(),
                            heading.getTextTruncateIndex());
                }
                if (report.getPageHeader() != null) {
                    for (JRElement element : report.getPageHeader().getElements()) {
                        if (!new Color(0xEEF3F5).equals(element.getBackcolor())) {
                            continue;
                        }
                        String label = null;
                        if (element instanceof JRStaticText) {
                            label = ((JRStaticText) element).getText().strip();
                        } else if (element instanceof JRTextField) {
                            String expression = ((JRTextField) element).getExpression().getText().strip();
                            if (expression.matches("\"[^\"]*\"")) {
                                label = expression.substring(1, expression.length() - 1);
                            }
                        }
                        if (label != null) {
                            String expected = label;
                            assertTrue("Heading clipped in " + path + ": " + expected,
                                    headings.stream().anyMatch(text -> expected.equals(text.getFullText().strip())));
                        }
                    }
                }
            }
            assertTrue(path.toString(), JasperExportManager.exportReportToPdf(print).length > 0);
        }
    }

    @Test
    public void pocketModHighlightsOnlyNonEmptyPanelTitles() throws Exception {
        String title = "Review and plan important actions for tomorrow afternoon and beyond";
        String xml = "<pages><p1l1>&lt;style isBold=\"true\"&gt;" + title
                + "&lt;/style&gt;</p1l1><p1l2>First task</p1l2>"
                + "<p2l1>Second panel</p2l1><p3l1></p3l1></pages>";
        Path reports = Path.of("..", "au.com.trgtd.tr.reports.pocketmod",
                "release", "resource", "reports");
        for (String name : List.of("PocketModA4", "PocketModLTR")) {
            JRXmlDataSource data = new JRXmlDataSource(
                    new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), "/pages");
            JasperPrint print = JasperFillManager.fillReport(
                    reports.resolve(name + ".jasper").toString(), new HashMap<>(), data);
            List<JRPrintText> texts = new ArrayList<>();
            print.getPages().forEach(page -> collectText(page.getElements(), texts));
            List<JRPrintText> headings = texts.stream()
                    .filter(text -> new Color(0xEEF3F5).equals(text.getBackcolor()))
                    .collect(Collectors.toList());
            assertEquals(name, 2, headings.size());
            assertTrue(name, headings.stream().anyMatch(text -> text.getFullText().contains(title)));
            assertTrue(name, headings.stream().anyMatch(text -> "Second panel".equals(text.getFullText())));
            assertTrue(name, texts.stream().anyMatch(text -> "First task".equals(text.getFullText())));
            assertTrue(name, JasperExportManager.exportReportToPdf(print).length > 0);
        }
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
