/*
 * Capturewell is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License, version 3 or later.
 */
package au.com.trgtd.tr.extract;

import static org.junit.Assert.*;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMResult;
import javax.xml.transform.stream.StreamSource;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import org.junit.Test;
import org.w3c.dom.Element;

public class ReportHeadingTest {

    @Test
    public void projectReportHeadingsRespectColourSetting() throws Exception {
        for (String kind : List.of("outline", "details")) {
            for (String scope : List.of("all", "current")) {
                Path path = Path.of("..", "tr.extract.reports.project" + kind, "src", "tr",
                        "extract", "reports", "project" + kind, "project-" + kind + "-" + scope + ".fo.xml");
                for (String colour : List.of("true", "false")) {
                    Transformer transformer = TransformerFactory.newInstance()
                            .newTransformer(new StreamSource(path.toFile()));
                    transformer.setParameter("project-key", "all");
                    transformer.setParameter("font", "Helvetica");
                    transformer.setParameter("colour", colour);
                    String xml = "<data><date>20261213</date><week>20261220</week><projects/></data>";
                    DOMResult result = new DOMResult();
                    transformer.transform(new StreamSource(new ByteArrayInputStream(
                            xml.getBytes(StandardCharsets.UTF_8))), result);
                    Element heading = heading(result);
                    assertEquals("Project " + (kind.equals("outline") ? "Outline" : "Details"),
                            heading.getTextContent().strip());
                    assertEquals(colour.equals("true") ? "#EEF3F5" : "#eeeeee",
                            heading.getAttribute("background-color"));
                    assertEquals(colour.equals("true") ? "#517687" : "#666666",
                            heading.getAttribute("border-left-color"));
                }
            }
        }
    }

    @Test
    public void actionListPrintHasReadableHeading() throws Exception {
        Path path = Path.of("..", "au.com.trgtd.tr.view.actns", "src", "au", "com", "trgtd",
                "tr", "view", "actns", "screens", "tr-actions-screen.fo.xml");
        Transformer transformer = TransformerFactory.newInstance().newTransformer(new StreamSource(path.toFile()));
        transformer.setParameter("font", "Helvetica");
        String xml = "<actions-screen><title>Actions</title><date>2026-12-13</date><table>"
                + "<widths><column>100%</column></widths><headings><column>Task</column></headings>"
                + "<row><col fg=\"#000000\" bg=\"#ffffff\">Example</col></row></table></actions-screen>";
        DOMResult result = new DOMResult();
        transformer.transform(new StreamSource(new ByteArrayInputStream(
                xml.getBytes(StandardCharsets.UTF_8))), result);
        Element heading = heading(result);
        assertEquals("Actions", heading.getTextContent().strip());
        assertEquals("#eeeeee", heading.getAttribute("background-color"));
    }

    private static Element heading(DOMResult result) throws Exception {
        String expression = "//*[local-name()='static-content' and @flow-name='xsl-region-before']"
                + "//*[local-name()='table-cell'][1]/*[local-name()='block'][1]";
        Element heading = (Element) XPathFactory.newInstance().newXPath()
                .evaluate(expression, result.getNode(), XPathConstants.NODE);
        assertNotNull(heading);
        return heading;
    }

}
