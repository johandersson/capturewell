/*
 * Copyright (C) 2026 Johan Andersson
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.appl;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.jar.JarFile;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import net.sf.jasperreports.engine.JasperReport;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;

public class AboutActionTest {

    @Test
    public void summaryAndExpandableDetailsStayOutsideTheVisibleOcean() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AtomicInteger requests = new AtomicInteger();
            JPanel content = AboutAction.createContent(new JButton("Close"), () -> {
                requests.incrementAndGet();
                return AboutAction.formatDetails("test-platform", "test-jasper",
                        new File("test-user"), new File("test-cache"));
            });
            content.setSize(content.getPreferredSize());
            layout(content);
            JLabel summary = (JLabel) find(content, "about.summary");
            JPanel image = (JPanel) find(content, "about.image");
            JScrollPane details = (JScrollPane) find(content, "about.details");
            JTextArea text = (JTextArea) find(content, "about.details.text");
            JToggleButton toggle = (JToggleButton) find(content, "about.toggle");

            assertTrue(summary.getText().contains("Capturewell 1.0"));
            assertTrue(summary.getText().contains("To have a mind like water"));
            assertTrue(summary.getText().contains("fork of ThinkingRock"));
            assertTrue(summary.getY() + summary.getHeight() <= image.getY());
            assertEquals(0, image.getComponentCount());
            assertFalse(details.isVisible());
            assertEquals(0, requests.get());
            assertEquals(620, image.getWidth());
            assertEquals(410, image.getHeight());
            BufferedImage rendered = new BufferedImage(image.getWidth(), image.getHeight(),
                    BufferedImage.TYPE_INT_RGB);
            var graphics = rendered.createGraphics();
            try {
                image.paint(graphics);
            } finally {
                graphics.dispose();
            }
            assertNotEquals(rendered.getRGB(10, 10), rendered.getRGB(300, 200));

            toggle.doClick();
            assertTrue(details.isVisible());
            assertEquals(1, requests.get());
            assertFalse(text.isEditable());
            assertTrue(text.isFocusable());
            assertTrue(text.getFont().getSize2D() < summary.getFont().getSize2D());
            for (String expected : new String[]{"Jeremy Moore", "Avente", "Urs Joss", "Radek",
                    "degrown", "selfemp", "contributors", "Johan Andersson", "GNU GPL",
                    "Product:", "Java:", "Runtime:", "NetBeans Platform", "JasperReports:", "System:",
                    "Locale:", "Encoding:", "User directory:", "Cache directory:"}) {
                assertTrue(expected, text.getText().contains(expected));
            }
            assertTrue(text.getText().contains(System.getProperty("java.version")));
            assertTrue(text.getText().contains(System.getProperty("java.vm.name")));
            assertTrue(text.getText().contains(System.getProperty("os.name")));
            assertTrue(text.getText().contains("test-platform"));
            assertTrue(text.getText().contains("JasperReports: test-jasper"));
            assertTrue(text.getText().contains(new File("test-user").getAbsolutePath()));
            assertTrue(text.getText().contains(new File("test-cache").getAbsolutePath()));
            content.setSize(content.getPreferredSize());
            layout(content);
            assertFalse(SwingUtilities.convertRectangle(image.getParent(), image.getBounds(), content)
                    .intersects(SwingUtilities.convertRectangle(details.getParent(), details.getBounds(), content)));
            toggle.doClick();
            assertFalse(details.isVisible());
        });
    }

    @Test
    public void jasperVersionComesFromTheLoadedLibrary() throws Exception {
        File jar = new File(JasperReport.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        try (JarFile library = new JarFile(jar)) {
            String expected = library.getManifest().getMainAttributes().getValue("Implementation-Version");
            assertNotNull(expected);
            assertFalse(expected.isBlank());
            assertEquals(expected, AboutAction.libraryVersion(JasperReport.class));
        }
    }

    @Test
    public void missingLibraryVersionIsExplicit() {
        assertEquals("Not available", AboutAction.libraryVersion(String.class));
    }

    @Test
    public void buildDetailsShowRevisionAndWorkingTreeStatus() {
        Properties info = new Properties();
        info.setProperty("build.number", "20261220151516");
        info.setProperty("git.revision", "0123456789abcdef");
        info.setProperty("git.state", "modified");
        String details = AboutAction.formatDetails("platform", "jasper", null, null, info);
        assertTrue(details.contains("Build number (UTC): 20261220151516"));
        assertTrue(details.contains("Git revision: 0123456789abcdef (uncommitted changes)"));

        info.setProperty("git.state", "clean");
        details = AboutAction.formatDetails("platform", "jasper", null, null, info);
        assertTrue(details.contains("Git revision: 0123456789abcdef\n"));
        details = AboutAction.formatDetails("platform", "jasper", null, null, new Properties());
        assertTrue(details.contains("Build number (UTC): Not available"));
        assertTrue(details.contains("Git revision: Not available (working tree status unavailable)"));
    }

    @Test
    public void buildInfoLoadsClusterMetadataAndHandlesItsAbsence() throws Exception {
        Path metadata = Files.createTempFile("capturewell-build-info", ".properties");
        try {
            Files.writeString(metadata, "build.number=20261220151516\ngit.revision=abc123\ngit.state=clean\n");
            Properties info = AboutAction.buildInfo(metadata.toFile());
            assertEquals("20261220151516", info.getProperty("build.number"));
            assertEquals("abc123", info.getProperty("git.revision"));
            assertEquals("clean", info.getProperty("git.state"));
            assertTrue(AboutAction.buildInfo(null).isEmpty());
        } finally {
            Files.deleteIfExists(metadata);
        }
    }

    @Test
    public void clickingTheOceanCreatesATemporaryRippleOnlyInsideTheImage() throws Exception {
        JPanel[] image = new JPanel[1];
        BufferedImage[] original = new BufferedImage[1];
        SwingUtilities.invokeAndWait(() -> {
            JPanel content = AboutAction.createContent(new JButton("Close"), () -> "details");
            image[0] = (JPanel) find(content, "about.image");
            image[0].setSize(800, 410);
            original[0] = render(image[0]);

            click(image[0], 10, 200, MouseEvent.BUTTON1);
            assertEquals(0, differentPixels(original[0], render(image[0])));
            click(image[0], 400, 200, MouseEvent.BUTTON3);
            assertEquals(0, differentPixels(original[0], render(image[0])));
            click(image[0], 400, 200, MouseEvent.BUTTON1);
            assertTrue(differentPixels(original[0], render(image[0])) > 0);
        });

        Thread.sleep(1700);
        SwingUtilities.invokeAndWait(() -> {
            assertEquals(0, differentPixels(original[0], render(image[0])));
            click(image[0], 400, 200, MouseEvent.BUTTON1);
            assertTrue(differentPixels(original[0], render(image[0])) > 0);
            image[0].removeNotify();
            assertEquals(0, differentPixels(original[0], render(image[0])));
        });
    }

    @Test
    public void expandingAndCollapsingResizesTheDialogWithoutCoveringTheImage() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            JDialog dialog = new JDialog();
            try {
                JPanel content = AboutAction.createContent(new JButton("Close"), () -> "Technical information");
                dialog.setContentPane(content);
                dialog.pack();
                int collapsedHeight = dialog.getHeight();
                JPanel image = (JPanel) find(content, "about.image");
                java.awt.Dimension imageSize = image.getSize();
                JToggleButton toggle = (JToggleButton) find(content, "about.toggle");
                toggle.doClick();
                assertTrue(dialog.getHeight() > collapsedHeight);
                assertEquals(imageSize, image.getSize());
                toggle.doClick();
                assertEquals(collapsedHeight, dialog.getHeight());
                assertEquals(imageSize, image.getSize());
            } finally {
                dialog.dispose();
            }
        });
    }

    private static Component find(Container parent, String name) {
        for (Component child : parent.getComponents()) {
            if (name.equals(child.getName())) {
                return child;
            }
            if (child instanceof Container container) {
                Component found = find(container, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void layout(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container nested) {
                layout(nested);
            }
        }
    }

    private static void click(JPanel panel, int x, int y, int button) {
        panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(),
                0, x, y, 1, false, button));
    }

    private static BufferedImage render(JPanel panel) {
        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try {
            panel.paint(graphics);
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private static int differentPixels(BufferedImage first, BufferedImage second) {
        int different = 0;
        for (int y = 0; y < first.getHeight(); y++) {
            for (int x = 0; x < first.getWidth(); x++) {
                if (first.getRGB(x, y) != second.getRGB(x, y)) {
                    different++;
                }
            }
        }
        return different;
    }
}
