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
package au.com.trgtd.tr.view;

import au.com.trgtd.tr.resource.Icons;
import au.com.trgtd.tr.runtime.Open;
import java.awt.event.ActionEvent;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.util.function.Consumer;
import javax.swing.AbstractAction;
import javax.swing.Action;
import org.openide.util.Exceptions;
import org.openide.util.NbBundle;

/**
 * Action for opening the Capturewell project page.
 *
 * @author Jeremy Moore
 */
public class HomePageAction extends AbstractAction {
    private final Consumer<URL> opener;

    public HomePageAction() {
        this(Open::open);
    }
    
    HomePageAction(Consumer<URL> opener) {
        this.opener = opener;
        putValue(Action.NAME, NbBundle.getMessage(getClass(), "CapturewellHomePage_Action")); //NOI18N
        putValue(SMALL_ICON, Icons.Web);
    }
    
    @Override
    public boolean isEnabled() {
        return true;
    }
    
    @Override
    public void actionPerformed(ActionEvent e) {
        try {
            opener.accept(URI.create("https://github.com/johandersson/tr-pc").toURL());
        } catch (MalformedURLException ex) {
            Exceptions.printStackTrace(ex);
        }
    }
    
}
