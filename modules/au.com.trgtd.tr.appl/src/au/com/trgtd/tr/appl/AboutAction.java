/*
 * Copyright (C) 2026 Johan Andersson
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package au.com.trgtd.tr.appl;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.GraphicsConfiguration;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Properties;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import net.sf.jasperreports.engine.JasperReport;
import org.openide.modules.InstalledFileLocator;
import org.openide.modules.ModuleInfo;
import org.openide.modules.Places;
import org.openide.util.Lookup;
import org.openide.util.NbBundle;

public final class AboutAction extends AbstractAction {

    private static final Logger LOG = Logger.getLogger(AboutAction.class.getName());

    public AboutAction() {
        super(msg("AboutAction.name"));
    }

    @Override
    public void actionPerformed(ActionEvent event) {
        Window owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
        JDialog dialog = new JDialog(owner, msg("AboutAction.title"), Dialog.ModalityType.APPLICATION_MODAL);
        dialog.getRootPane().putClientProperty("nb.about.dialog", Boolean.TRUE);
        JButton close = new JButton(msg("AboutAction.close"));
        close.addActionListener(e -> dialog.dispose());
        dialog.setContentPane(createContent(close));
        dialog.getRootPane().setDefaultButton(close);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
                KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.pack();
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

    static JPanel createContent(JButton close) {
        return createContent(close, AboutAction::details);
    }

    static JPanel createContent(JButton close, Supplier<String> detailsText) {
        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        JLabel summary = new JLabel(msg("AboutAction.summary", Constants.TITLE, Constants.VERSION));
        summary.setName("about.summary");
        content.add(summary, BorderLayout.NORTH);

        JPanel image = new OceanPanel();
        image.setName("about.image");
        image.setPreferredSize(new Dimension(620, 410));
        content.add(image, BorderLayout.CENTER);

        JTextArea text = new JTextArea();
        text.setName("about.details.text");
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setFont(text.getFont().deriveFont(Font.PLAIN, Math.max(10f, text.getFont().getSize2D() - 2f)));
        text.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        text.setCaretPosition(0);
        JScrollPane details = new JScrollPane(text);
        details.setName("about.details");
        details.setPreferredSize(new Dimension(620, 160));
        details.setVisible(false);

        JToggleButton toggle = new JToggleButton(msg("AboutAction.showDetails"));
        toggle.setName("about.toggle");
        toggle.addActionListener(event -> {
            if (toggle.isSelected()) {
                text.setText(detailsText.get());
                text.setCaretPosition(0);
            }
            details.setVisible(toggle.isSelected());
            toggle.setText(msg(toggle.isSelected() ? "AboutAction.hideDetails" : "AboutAction.showDetails"));
            content.revalidate();
            Window window = SwingUtilities.getWindowAncestor(content);
            if (window != null && window.isDisplayable()) {
                window.pack();
                fitOnScreen(window);
            }
        });
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.add(toggle);
        buttons.add(close);
        JPanel footer = new JPanel(new BorderLayout(0, 8));
        footer.add(details, BorderLayout.CENTER);
        footer.add(buttons, BorderLayout.SOUTH);
        content.add(footer, BorderLayout.SOUTH);
        return content;
    }

    private static final class OceanPanel extends JPanel {
        private static final long RIPPLE_NANOS = 1_500_000_000L;
        private final ImageIcon ocean = new ImageIcon(AboutAction.class.getResource("about-ocean.jpg"));
        private long startedAt;
        private int rippleX;
        private int rippleY;
        private final Timer timer = new Timer(33, event -> {
            if (System.nanoTime() - startedAt >= RIPPLE_NANOS) {
                ((Timer) event.getSource()).stop();
            }
            repaint();
        });

        OceanPanel() {
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent event) {
                    if (SwingUtilities.isLeftMouseButton(event) && imageBounds().contains(event.getPoint())) {
                        rippleX = event.getX();
                        rippleY = event.getY();
                        startedAt = System.nanoTime();
                        timer.restart();
                        repaint();
                    }
                }
            });
        }

        private Rectangle imageBounds() {
            double scale = Math.min((double) getWidth() / ocean.getIconWidth(),
                    (double) getHeight() / ocean.getIconHeight());
            int width = (int) Math.round(ocean.getIconWidth() * scale);
            int height = (int) Math.round(ocean.getIconHeight() * scale);
            return new Rectangle((getWidth() - width) / 2, (getHeight() - height) / 2, width, height);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Rectangle bounds = imageBounds();
            graphics.drawImage(ocean.getImage(), bounds.x, bounds.y, bounds.width, bounds.height, this);
            if (!timer.isRunning()) {
                return;
            }
            double progress = Math.min(1.0, (double) (System.nanoTime() - startedAt) / RIPPLE_NANOS);
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.clip(bounds);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                for (int ring = 0; ring < 3; ring++) {
                    double phase = progress - ring * 0.12;
                    if (phase < 0) {
                        continue;
                    }
                    double radius = 8 + phase * 110;
                    int alpha = (int) (90 * (1 - progress));
                    g.setStroke(new BasicStroke(2f));
                    g.setColor(new Color(15, 60, 75, alpha));
                    g.draw(new Ellipse2D.Double(rippleX - radius, rippleY - radius * 0.32 + 2,
                            radius * 2, radius * 0.64));
                    g.setStroke(new BasicStroke(1.3f));
                    g.setColor(new Color(235, 250, 255, alpha));
                    g.draw(new Ellipse2D.Double(rippleX - radius, rippleY - radius * 0.32,
                            radius * 2, radius * 0.64));
                }
            } finally {
                g.dispose();
            }
        }

        @Override
        public void removeNotify() {
            timer.stop();
            super.removeNotify();
        }
    }

    private static void fitOnScreen(Window window) {
        GraphicsConfiguration config = window.getGraphicsConfiguration();
        Rectangle bounds = new Rectangle(config.getBounds());
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(config);
        bounds.x += insets.left;
        bounds.y += insets.top;
        bounds.width -= insets.left + insets.right;
        bounds.height -= insets.top + insets.bottom;
        window.setSize(Math.min(window.getWidth(), bounds.width), Math.min(window.getHeight(), bounds.height));
        window.setLocation(Math.max(bounds.x, Math.min(window.getX(), bounds.x + bounds.width - window.getWidth())),
                Math.max(bounds.y, Math.min(window.getY(), bounds.y + bounds.height - window.getHeight())));
    }

    static String details() {
        String unknown = msg("AboutAction.unavailable");
        String platform = Lookup.getDefault().lookupAll(ModuleInfo.class).stream()
                .filter(module -> module.getCodeNameBase().equals("org.netbeans.core.startup"))
                .map(ModuleInfo::getImplementationVersion)
                .filter(version -> version != null && !version.isBlank())
                .findFirst().orElse(unknown);
        File userDirectory = Places.getUserDirectory();
        return formatDetails(platform, libraryVersion(JasperReport.class), userDirectory, Places.getCacheDirectory(),
                buildInfo());
    }

    static Properties buildInfo() {
        File metadata = InstalledFileLocator.getDefault().locate(
                "capturewell-build-info.properties", "au.com.trgtd.tr.appl", false);
        return buildInfo(metadata);
    }

    static Properties buildInfo(File metadata) {
        Properties properties = new Properties();
        try (InputStream input = metadata == null
                ? AboutAction.class.getResourceAsStream("build-info.properties") : new FileInputStream(metadata)) {
            if (input != null) {
                properties.load(input);
            }
        } catch (IOException ex) {
            LOG.log(Level.WARNING, "Could not read build information", ex);
        }
        return properties;
    }

    static String libraryVersion(Class<?> libraryClass) {
        Package libraryPackage = libraryClass.getPackage();
        String version = libraryPackage.getImplementationVersion();
        if (version == null || version.isBlank()) {
            version = libraryPackage.getSpecificationVersion();
        }
        return version == null || version.isBlank() ? msg("AboutAction.unavailable") : version;
    }

    static String formatDetails(String platform, String jasperVersion, File userDirectory, File cacheDirectory) {
        return formatDetails(platform, jasperVersion, userDirectory, cacheDirectory, buildInfo());
    }

    static String formatDetails(String platform, String jasperVersion, File userDirectory, File cacheDirectory,
            Properties buildInfo) {
        String unknown = msg("AboutAction.unavailable");
        String revision = buildInfo.getProperty("git.revision", unknown);
        String state = buildInfo.getProperty("git.state", "unknown");
        if ("modified".equals(state)) {
            revision += " " + msg("AboutAction.git.modified");
        } else if (!"clean".equals(state)) {
            revision += " " + msg("AboutAction.git.unknown");
        }
        return msg("AboutAction.credits") + "\n\n"
                + msg("AboutAction.technical") + "\n"
                + msg("AboutAction.product", Constants.TITLE, Constants.VERSION) + "\n"
                + msg("AboutAction.build", buildInfo.getProperty("build.number", unknown)) + "\n"
                + msg("AboutAction.git", revision) + "\n"
                + msg("AboutAction.java", property("java.version", unknown),
                        property("java.vm.name", unknown), property("java.vm.version", unknown)) + "\n"
                + msg("AboutAction.runtime", property("java.runtime.name", unknown),
                        property("java.runtime.version", unknown)) + "\n"
                + msg("AboutAction.platform", platform) + "\n"
                + msg("AboutAction.jasper", jasperVersion) + "\n"
                + msg("AboutAction.system", property("os.name", unknown), property("os.version", unknown),
                        property("os.arch", unknown)) + "\n"
                + msg("AboutAction.locale", Locale.getDefault(), property("file.encoding", unknown)) + "\n"
                + msg("AboutAction.userDirectory", userDirectory == null ? unknown : userDirectory.getAbsolutePath()) + "\n"
                + msg("AboutAction.cacheDirectory", cacheDirectory == null ? unknown : cacheDirectory.getAbsolutePath());
    }

    private static String property(String name, String fallback) {
        return System.getProperty(name, fallback);
    }

    private static String msg(String key, Object... args) {
        return NbBundle.getMessage(AboutAction.class, key, args);
    }
}
