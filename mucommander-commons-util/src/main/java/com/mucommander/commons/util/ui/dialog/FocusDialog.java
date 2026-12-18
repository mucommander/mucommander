/*
 * This file is part of muCommander, http://www.mucommander.com
 *
 * muCommander is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * muCommander is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */


package com.mucommander.commons.util.ui.dialog;

import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.event.WindowListener;

import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.WindowConstants;
import javax.swing.border.EmptyBorder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mucommander.commons.runtime.OsFamily;
import com.mucommander.commons.util.ui.helper.FocusRequester;
import com.mucommander.commons.util.ui.helper.ScreenServices;


/**
 * FocusDialog is a modal dialog which extends JDialog to provide the following additional functionalities :
 * <ul>
 *   <li>focus can be requested on a specified JComponent once the dialog has been made visible</li>
 *   <li>the screen location of the window can be set relatively to a Component specified in the constructor</li>
 *   <li>a minimum and/or maximum size can be specified and will be used by {@link #pack()} to calculate the effective dialog size</li>
 *   <li>by default, the 'Escape' key disposes the dialog, this can be disabled using {@link #setKeyboardDisposalEnabled(boolean)}</li>
 * </ul>
 * @author Maxence Bernard
 */
public class FocusDialog extends JDialog implements WindowListener {
    private static final Logger LOGGER = LoggerFactory.getLogger(FocusDialog.class);

    /** Minimum dimensions of this dialog, may be null */
    private Dimension minimumDimension;

    /** Maximum dimensions of this dialog, may be null */
    private Dimension maximumDimension;

    /** Has this window been activated yet ? */
    private boolean firstTimeActivated;

    /** The component that will receive the focus when this window is activated for the first time, may be null */
    private JComponent initialFocusComponent;

    private Component locationRelativeComp;

    private boolean keyboardDisposalEnabled = true;

    private final static String CUSTOM_DISPOSE_EVENT = "CUSTOM_DISPOSE_EVENT";

    
    public FocusDialog(Frame owner, String title, Component locationRelativeComp) {
        super(owner, title, true);
        init(locationRelativeComp);
    }

    public FocusDialog(Dialog owner, String title, Component locationRelativeComp) {
        super(owner, title, true);
        init(locationRelativeComp);
    }

    private void init(Component locationRelativeComp) {
        this.locationRelativeComp = locationRelativeComp;
        setLocationRelativeTo(locationRelativeComp);

        JPanel contentPane = (JPanel)getContentPane();
        contentPane.setBorder(new EmptyBorder(DialogToolkit.scale(6), DialogToolkit.scale(8),
                DialogToolkit.scale(6), DialogToolkit.scale(8)));
        setResizable(true);

        // Important: dispose (release resources) window on close, default is HIDE_ON_CLOSE
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);

        // Catch escape key presses and have them close the dialog by mapping the escape keystroke to a custom dispose Action
        InputMap inputMap = contentPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap actionMap = contentPane.getActionMap();
        AbstractAction disposeAction = new AbstractAction() {
            public void actionPerformed(ActionEvent e){
                if(keyboardDisposalEnabled)
                    cancel();
            }
        };

        // Maps the dispose action to the 'Escape' keystroke
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), CUSTOM_DISPOSE_EVENT);
        actionMap.put(CUSTOM_DISPOSE_EVENT, disposeAction);

        // Maps the dispose action to the 'Apple+W' keystroke under Mac OS X
        if(OsFamily.MAC_OS.isCurrent())
            inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_W, ActionEvent.META_MASK), CUSTOM_DISPOSE_EVENT);

        // Under Windows, Alt+F4 automagically disposes the dialog, nothing to do
    }

    /**
     * Method called when the user has canceled through the escape key.
     * <p>
     * This method is equivalent to a call to {@link #dispose()}. It's meant to be
     * overriden by those implementations of <code>FocusDialog</code> that need to run
     * code before canceling the dialog.
     * </p>
     */
    public void cancel() {
        dispose();
    }


    /**
     * Sets the component that will receive focus once this dialog has been made visible.
     *
     * @param initialFocusComponent the component that will receive focus once this dialog has been made visible, if
     * null, the first component in the dialog will receive focus.
     */
    public void setInitialFocusComponent(JComponent initialFocusComponent) {
        this.initialFocusComponent = initialFocusComponent;

        if(initialFocusComponent==null)
            removeWindowListener(this);
        else
            addWindowListener(this);
    }


    /**
     * Sets a maximum width and height for this dialog.
     */
    @Override
    public void setMaximumSize(Dimension dimension) {
        this.maximumDimension = dimension;
    }

    /**
     * Sets a minium width and height for this dialog.
     */
    @Override
    public void setMinimumSize(Dimension dimension) {
        this.minimumDimension = dimension;
    }


    /**
     * Specifies whether this dialog can be automatically disposed using the 'Escape' key and 'Apple+W' under Mac OS X.
     * If enabled, {@link #dispose()} will be called when one of those keystrokes is pressed from any component
     * within this dialog.
     *
     * @param enabled true to enable automatic keyboard disposal, false to disable it
     */
    public void setKeyboardDisposalEnabled(boolean enabled) {
        this.keyboardDisposalEnabled = enabled;
    }


    private static void invalidateRecursively(Component component) {
        component.invalidate();
        if(component instanceof java.awt.Container) {
            for(Component child : ((java.awt.Container)component).getComponents())
                invalidateRecursively(child);
        }
    }

    /**
     * Overrides Window.pack() to take into account minimum and maximum dialog size (if specified).
     */
    @Override
    public void pack()  {
        super.pack();
        // Apply the maximum dimensions (if any) first. This only shrinks the dialog, so a maximum
        // that already fits the screen is left unchanged, while a maximum that exceeds the screen
        // (e.g. an unbounded height) still cannot push the dialog off-screen.
        if(maximumDimension!=null) {
            Dimension max = DialogToolkit.scale(maximumDimension);
            int widthBefore = getWidth();
            DialogToolkit.fitToMaxDimension(this, max);

            // Narrowing the dialog makes wrapping components (e.g. multi-line labels) use more lines
            // than the preferred size computed by super.pack() accounted for: lay the content out at
            // the new width and grow the height accordingly, otherwise the bottom components (such
            // as the buttons) end up cut off. The height is only ever increased, so that dialogs keep
            // the room that their minimum height gives them.
            if(getWidth()<widthBefore) {
                // Wrapping may need a couple of passes to settle as nested containers get resized
                for(int i=0; i<3; i++) {
                    // Layout managers cache the preferred sizes of their components: drop them,
                    // so that they are recomputed for the new width
                    invalidateRecursively(this);
                    validate();
                    int preferredHeight = Math.min(getPreferredSize().height, max.height);
                    if(preferredHeight<=getHeight())
                        break;
                    setSize(getWidth(), preferredHeight);
                }
                validate();
            }
        }

        // Minimum dimensions are not scaled: they are lower bounds that scaled content already exceeds,
        // and scaling them would leave dialogs with too much empty space.
        if(minimumDimension!=null)
            DialogToolkit.fitToMinDimension(this, minimumDimension);

        // Constrain to the screen last: callers may have scaled the minimum dimensions, and a scaled
        // minimum width can exceed the usable screen area (e.g. on a small HiDPI display). In that
        // case the screen constraint has to win, otherwise the dialog would be displayed off-screen.
        // When the minimum fits, this leaves the dialog's size unchanged.
        DialogToolkit.fitToScreen(this);
    }

    /**
     * Packs this dialog, makes it non-resizable and visible.
     */
    public void showDialog() {
        pack();
        positionDialog();

        // The size of the window decorations (title bar, borders) is only known for sure once the window
        // is displayed, on some platforms (e.g. X11 window managers): a dialog that was packed with
        // insets that turn out smaller than the actual ones ends up with a content area that is too
        // small, which cuts off the components at the bottom (such as the buttons). Pack it again
        // in that case, now that the actual insets are known.
        final Insets packedInsets = getInsets();
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                removeWindowListener(this);
                if(!getInsets().equals(packedInsets)) {
                    pack();
                    positionDialog();
                }
            }
        });

        setVisible(true);
    }

    /**
     * Locates this dialog on the screen: centered on the component it is relative to, or on the screen if there
     * is none.
     */
    private void positionDialog() {
        if (locationRelativeComp == null) {
            DialogToolkit.centerOnScreen(this);
        } else {
            int x = locationRelativeComp.getX() + (locationRelativeComp.getWidth() - getWidth()) / 2;
            int y = locationRelativeComp.getY() + (locationRelativeComp.getHeight() - getHeight()) / 2;

            // Clamp the location to the usable area of the parent's screen: when the dialog is larger
            // than its parent, or the parent is close to an edge of the screen, centering it on the
            // parent would otherwise place (part of) the dialog off-screen. Dialogs that fit keep
            // their centered location.
            Rectangle screenBounds = ScreenServices.getFullScreenBounds(
                    DialogToolkit.getWindowForComponent(locationRelativeComp));
            x = Math.max(screenBounds.x, Math.min(x, screenBounds.x + screenBounds.width - getWidth()));
            y = Math.max(screenBounds.y, Math.min(y, screenBounds.y + screenBounds.height - getHeight()));

            setLocation(x, y);
        }
    }

    ////////////////////////////
    // WindowListener methods //
    ////////////////////////////

    public void windowOpened(WindowEvent e) {
    }

    public void windowActivated(WindowEvent e) {
        // (this method is called each time the dialog is activated)
        if (!firstTimeActivated && initialFocusComponent!=null) {
            LOGGER.trace("requesting focus on initial focus component");

            // First try using requestFocusInWindow() which is preferred over requestFocus(). If it fails
            // (returns false), call requestFocus:
            // "The focus behavior of this method can be implemented uniformly across platforms, and thus developers are
            // strongly encouraged to use this method over requestFocus when possible. Code which relies on requestFocus
            // may exhibit different focus behavior on different platforms."
            if (!initialFocusComponent.requestFocusInWindow()) {
                LOGGER.trace("requestFocusInWindow failed, calling requestFocus");
                FocusRequester.requestFocus(initialFocusComponent);
            }

            firstTimeActivated = true;
        }
    }

    public void windowClosing(WindowEvent e) {
    }

    public void windowClosed(WindowEvent e) {
    }

    public void windowDeactivated(WindowEvent e) {
    }

    public void windowIconified(WindowEvent e) {
    }

    public void windowDeiconified(WindowEvent e) {
    }
}
