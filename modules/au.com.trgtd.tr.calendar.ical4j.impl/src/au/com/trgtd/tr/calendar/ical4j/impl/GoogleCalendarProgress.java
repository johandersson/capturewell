/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.calendar.ical4j.impl;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import org.openide.awt.StatusLineElementProvider;

public final class GoogleCalendarProgress implements StatusLineElementProvider {
    static final Color GREEN = new Color(0x2E, 0xA0, 0x44);
    private static final JPanel PANEL = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 0));
    private static final JLabel LABEL = new JLabel();
    private static final JProgressBar BAR = new JProgressBar();

    static {
        PANEL.setName("google.calendar.progress");
        PANEL.setOpaque(false);
        PANEL.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));
        BAR.setName("google.calendar.progress.bar");
        BAR.setIndeterminate(true);
        BAR.setForeground(GREEN);
        BAR.setBorderPainted(false);
        BAR.setPreferredSize(new Dimension(130, 12));
        PANEL.add(LABEL);
        PANEL.add(BAR);
        PANEL.setVisible(false);
    }

    @Override
    public Component getStatusLineElement() {
        return PANEL;
    }

    static void start() {
        update(() -> {
            LABEL.setText(GoogleCalendarActions.text("GoogleCalendar.syncing"));
            PANEL.setVisible(true);
            PANEL.revalidate();
            PANEL.repaint();
        });
    }

    static void finish() {
        update(() -> PANEL.setVisible(false));
    }

    private static void update(Runnable change) {
        if (SwingUtilities.isEventDispatchThread()) {
            change.run();
        } else {
            SwingUtilities.invokeLater(change);
        }
    }
}
