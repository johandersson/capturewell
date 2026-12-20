/*
 * Copyright (C) 2026 Johan Andersson
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view.overview.dashboard;

import java.awt.Dialog;
import java.awt.GraphicsConfiguration;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.JDialog;
import org.openide.util.HelpCtx;
import org.openide.util.NbBundle;
import org.openide.util.actions.CallableSystemAction;
import org.openide.windows.WindowManager;
import tr.model.Data;
import tr.model.DataLookup;

/** Opens a modeless weekly review so the rest of the application remains usable. */
public final class WeeklyReviewAction extends CallableSystemAction {
    private static final long serialVersionUID = 1L;
    private JDialog dialog;

    @Override public String getName() {
        return NbBundle.getMessage(WeeklyReviewPanel.class, "weekly.title");
    }

    @Override public HelpCtx getHelpCtx() {
        return HelpCtx.DEFAULT_HELP;
    }

    @Override protected boolean asynchronous() {
        return false;
    }

    @Override public void performAction() {
        if (dialog != null && dialog.isDisplayable()) {
            dialog.setVisible(true);
            dialog.toFront();
            dialog.requestFocus();
            return;
        }
        Data data = DataLookup.instance().lookup(Data.class);
        if (data == null) {
            org.openide.DialogDisplayer.getDefault().notify(new org.openide.NotifyDescriptor.Message(
                    NbBundle.getMessage(WeeklyReviewPanel.class, "weekly.no.data"),
                    org.openide.NotifyDescriptor.WARNING_MESSAGE));
            return;
        }
        dialog = new JDialog(WindowManager.getDefault().getMainWindow(), getName(), Dialog.ModalityType.MODELESS);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        WeeklyReviewPanel panel = new WeeklyReviewPanel(data, () -> dialog.dispose());
        dialog.setContentPane(panel);
        dialog.addWindowListener(new WindowAdapter() {
            @Override public void windowActivated(WindowEvent event) {
                panel.refresh();
            }
        });
        dialog.pack();
        GraphicsConfiguration config = dialog.getGraphicsConfiguration();
        Rectangle bounds = config.getBounds();
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(config);
        dialog.setSize(Math.min(dialog.getWidth(), bounds.width - insets.left - insets.right),
                Math.min(dialog.getHeight(), bounds.height - insets.top - insets.bottom));
        dialog.setLocationRelativeTo(WindowManager.getDefault().getMainWindow());
        dialog.setVisible(true);
    }
}
