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

package com.mucommander.ui.main;

import com.mucommander.core.desktop.DesktopManager;
import com.mucommander.Application;
import com.mucommander.commons.conf.ConfigurationEvent;
import com.mucommander.commons.conf.ConfigurationListener;
import com.mucommander.commons.runtime.OsFamily;
import com.mucommander.commons.runtime.OsVersion;
import com.mucommander.commons.util.ui.dialog.DialogToolkit;
import com.mucommander.conf.MuConfigurations;
import com.mucommander.conf.MuPreference;
import com.mucommander.conf.MuPreferences;
import com.mucommander.extension.ExtensionManager;
import com.mucommander.preload.PreloadedJFrame;
import com.mucommander.ui.action.ActionManager;
import com.mucommander.ui.laf.AquaDarkMode;
import com.mucommander.ui.icon.FileIcons;
import com.mucommander.ui.main.commandbar.CommandBar;
import com.mucommander.ui.main.frame.MainFrameBuilder;
import com.mucommander.ui.theme.Theme;
import com.mucommander.ui.theme.ThemeManager;
import com.mucommander.ui.theme.UIScaling;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.LookAndFeel;
import javax.swing.MenuSelectionManager;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import java.awt.Frame;
import java.awt.event.WindowEvent;
import java.awt.event.WindowListener;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Timer;
import java.util.TimerTask;
import java.util.Vector;

/**
 * Window Manager is responsible for creating, disposing, switching,
 * in other words managing :) muCommander windows.
 *
 * @author Maxence Bernard, Arik Hadas
 */
//public class WindowManager implements ActionListener, WindowListener, ActivePanelListener, LocationListener, ConfigurationListener {
public class WindowManager implements WindowListener, ConfigurationListener {
	private static final Logger LOGGER = LoggerFactory.getLogger(WindowManager.class);
	
    // - MainFrame positioning --------------------------------------------------
    // --------------------------------------------------------------------------
    // The following constants are used to compute the proper position of a new MainFrame.

    /** MainFrame (main muCommander window) instances */
    private List<MainFrame> mainFrames;
    
    /** MainFrame currently being used (that has focus),
     * or last frame to have been used if muCommander doesn't have focus */	
    private MainFrame currentMainFrame;

    /**
     * Whether additional LaFs are loaded.
     */
    private volatile boolean additionalLafsLoaded;

    private static final WindowManager instance = new WindowManager();

    /** UI scale factor that the sizes of the cached action icons, toolbars and command bars were last calculated for */
    private float lastAppliedUIScale = Float.NaN;

    /** Number of times a change of the effective UI scale has been applied, see {@link #getScaleGeneration()} */
    private static volatile int scaleGeneration;

    /**
     * Number of times a change of the look &amp; feel, or a reinstallation of its UI defaults, has been applied, see
     * {@link #getLookAndFeelGeneration()}
     */
    private static volatile int lookAndFeelGeneration;

    /** Class name of the look &amp; feel that the margins of the toolbar and command bar were last calculated for */
    private String lastAppliedLookAndFeel;

    /** Name of the {@link UIManager} property that changes when the look &amp; feel is (re)installed */
    private static final String LOOK_AND_FEEL_PROPERTY = "lookAndFeel";

    // - Initialization ---------------------------------------------------------
    // --------------------------------------------------------------------------
    /**
     * Installs all custom look and feels.
     */
    private static void installCustomLookAndFeels() {
        // All available custom look and feels.
        List<String> plafs = MuConfigurations.getPreferences().getListVariable(MuPreference.CUSTOM_LOOK_AND_FEELS, MuPreferences.CUSTOM_LOOK_AND_FEELS_SEPARATOR);

        // Tries to retrieve the custom look and feels list.
        if(plafs == null)
            return;

        // Goes through the list and install every custom look and feel we could find.
        // Look and feels that aren't supported under the current platform are ignored.
        for(String plaf : plafs) {
            try {installLookAndFeel(plaf);}
            catch(Throwable e) {
                LOGGER.info("Failed to install Look&Feel "+plaf, e);
            }
        }
    }

    /**
     * Creates a new instance of WindowManager.
     */
    private WindowManager() {
        mainFrames = new Vector<MainFrame>();

        // Notifies Swing that look&feels must be loaded as extensions.
        // This is necessary to ensure that look and feels placed in the extensions folder
        // are accessible.
        UIManager.getDefaults().put("ClassLoader", ExtensionManager.getClassLoader());
        
        // Sets custom lookAndFeel if different from current lookAndFeel
        String lnfName = MuConfigurations.getPreferences().getVariable(MuPreference.LOOK_AND_FEEL);
        if (lnfName != null && !AquaDarkMode.getLookAndFeelForCurrentAppearance(lnfName)
                .equals(UIManager.getLookAndFeel().getClass().getName())) {
            setLookAndFeel(lnfName);
        }

        if(lnfName == null)
            LOGGER.debug("Could load look'n feel from preferences");

        // Applies to the look&feel that is in use, including the default one that was not switched to above
        AquaDarkMode.install();

        updateUIScale();

        // FlatLaf reloads the look & feel automatically when the system font or DPI changes (e.g.
        // when the desktop scaling is changed at runtime). That path reinstalls the look & feel's
        // defaults and fires a "lookAndFeel" property change with the same old and new value on
        // the EDT, without going through #setLookAndFeel, so the scaling-dependent state must be
        // refreshed here as well.
        UIManager.addPropertyChangeListener(event -> {
            if (LOOK_AND_FEEL_PROPERTY.equals(event.getPropertyName())
                    && event.getOldValue() == event.getNewValue())
                runOnEventDispatchThread(() -> {
                    // FlatLaf updates the UI of the windows itself, which misses frames that are being built: the
                    // look & feel class is the same, so this must be recorded explicitly for them to catch up
                    lookAndFeelGeneration++;
                    updateUIScale();
                });
        });

        MuConfigurations.addPreferencesListener(this);

        if (!additionalLafsLoaded) {    // defer loading other LAFs
            new Timer("LAFsLoader").schedule(new TimerTask() {
                @Override
                public void run() {
                    LOGGER.info("Loading additional Look and feels in background...");
                    loadAdditionalLookAndFeels();
                }
            }, 5 * 1000);
        }
    }

    /**
     * Installs the additional look and feels (idempotent), so they are available to e.g. the initial setup dialog.
     */
    public synchronized void loadAdditionalLookAndFeels() {
        if (additionalLafsLoaded)
            return;

        com.formdev.flatlaf.FlatDarculaLaf.installLafInfo();
        com.formdev.flatlaf.FlatDarkLaf.installLafInfo();
        com.formdev.flatlaf.FlatLightLaf.installLafInfo();
        com.formdev.flatlaf.FlatIntelliJLaf.installLafInfo();

        if (OsFamily.MAC_OS.isCurrent()) {
            com.formdev.flatlaf.themes.FlatMacLightLaf.installLafInfo();
            com.formdev.flatlaf.themes.FlatMacDarkLaf.installLafInfo();
             if (OsVersion.MAC_OS_10_13.isCurrentLower()) {
                 // don't use import, leave as it is :)
                 org.violetlib.aqua.AquaLookAndFeel aquaLookAndFeel = new org.violetlib.aqua.AquaLookAndFeel();
                 UIManager.installLookAndFeel(new UIManager.LookAndFeelInfo(aquaLookAndFeel.getName(),
                         aquaLookAndFeel.getClass().getName()));
             }
        }

        // Installs all custom look and feels.
        installCustomLookAndFeels();

        additionalLafsLoaded = true;
    }

    public static void setDefaultLookAndFeel() throws ClassNotFoundException, InstantiationException, IllegalAccessException, UnsupportedLookAndFeelException {
        if (OsFamily.LINUX.isCurrent()) {
            String lookAndFeel = AquaDarkMode.getLookAndFeelForCurrentAppearance(
                    com.formdev.flatlaf.FlatLightLaf.class.getName());
            UIManager.setLookAndFeel(lookAndFeel);
        }
    }

    /**
     * Returns the sole instance of WindowManager.
     *
     * @return the sole instance of WindowManager
     */
    public static WindowManager getInstance() {
        return instance;
    }
    
	
    /**
     * Returns the <code>MainFrame</code> instance that was last active. Note that the returned <code>MainFrame</code>
     * may or may not be currently active.
     *
     * @return the <code>MainFrame</code> instance that was last active
     */
    public static MainFrame getCurrentMainFrame() {
        return instance.currentMainFrame;
    }
	
    /**
     * Returns a <code>Vector</code> of all <code>MainFrame</code> instances currently displaying.
     *
     * @return a <code>Vector</code> of all <code>MainFrame</code> instances currently displaying
     */
    public static List<MainFrame> getMainFrames() {
        return instance.mainFrames;
    }

    /**
     * Refreshes all panels in all frames in an asynchronous manner.
     */
    public static void tryRefreshCurrentFolders() {
        // Starts with the main frame to make sure that results are immediately
        // visible to the user.
    	instance.currentMainFrame.tryRefreshCurrentFolders();
        for(MainFrame mainFrame : instance.mainFrames)
            if(mainFrame != instance.currentMainFrame)
                mainFrame.tryRefreshCurrentFolders();
    }

    /**
     * Creates a new MainFrame and makes it visible on the screen, on top of any other frames.
     *
     * @param mainFrameBuilder the mainFrame builder
     * @return the newly created MainFrame.
     */
    public static synchronized void createNewMainFrame(MainFrameBuilder mainFrameBuilder) {
        LOGGER.debug("creating a new main frame...");
        Collection<MainFrame> newMainFrames = mainFrameBuilder.build();

        // To catch user window closing actions
        newMainFrames.forEach(frame -> frame.getJFrame().addWindowListener(instance));

        // Adds the new MainFrame to the vector
        instance.mainFrames.addAll(newMainFrames);

        // The UI scale may have changed while the frames were built, when global refreshes did not reach them yet
        newMainFrames.forEach(MainFrame::refreshScaleIfStale);
        // File-table row heights and the drive buttons' icons depend on the current icon dimension, which may have
        // changed after the frame captured its scale generation. Recompute them on the EDT using the current
        // dimension even when the captured generation matches, without relying on scaleGeneration alone.
        newMainFrames.forEach(frame -> SwingUtilities.invokeLater(() -> {
            frame.refreshDriveButtonsIcon();
            frame.updateFileTablesRowHeight();
        }));

        // Set new window's title. Window titles show window number only if there is more than one window.
        // So if a second window was just created, we update first window's title so that it shows window number (#1).
        instance.mainFrames.forEach(MainFrame::updateWindowTitle);
        LOGGER.debug("creating a new main frame - update window...");

        // Make frames visible
        newMainFrames.forEach(frame -> frame.getJFrame().setVisible(true));
        LOGGER.debug("creating a new main frame - all visible...");

        if (!instance.mainFrames.isEmpty()) {
            // get the main frame that was previously selected
            int mainFrameToSelect = mainFrameBuilder.getSelectedFrame();
            // if we cannot restore previous selection, default to the first main frame
            if (mainFrameToSelect >= instance.mainFrames.size())
                mainFrameToSelect = 0;
            instance.mainFrames.get(mainFrameToSelect).toFront();
        }
        LOGGER.debug("creating a new main frame done...");
    }

    /**
     * Returns the index of the currently selected window
     * @return index of currently selected window
     */
    public static int getCurrentWindowIndex() {
    	return instance.mainFrames.indexOf(instance.currentMainFrame);
    }
	
    /**
     * Switches to the next MainFrame, in the order of which they were created.
     */
    public static void switchToNextWindow() {
        int frameIndex = getCurrentWindowIndex();
        MainFrame mainFrame = instance.mainFrames.get((frameIndex+1) % instance.mainFrames.size());
        mainFrame.toFront();
    }

    /**
     * Switches to previous MainFrame, in the order of which they were created.
     */
    public static void switchToPreviousWindow() {
        int frameIndex = getCurrentWindowIndex();
        int nbFrames = instance.mainFrames.size();
        MainFrame mainFrame = instance.mainFrames.get((frameIndex-1+nbFrames) % nbFrames);
        mainFrame.toFront();
    }

    public static void installLookAndFeel(String className) throws ClassNotFoundException, InstantiationException, IllegalAccessException {
        LookAndFeel plaf;

        plaf = (LookAndFeel)Class.forName(className, true, ExtensionManager.getClassLoader()).newInstance();
        if(plaf.isSupportedLookAndFeel())
            UIManager.installLookAndFeel(plaf.getName(), plaf.getClass().getName());
    }

    /**
     * Updates the UI of every open window (and the header renderers of the file tables) after the Look and Feel or
     * the appearance changed.
     */
    public static void refreshWindowsUI() {
        // Frames that are being built are not reached by this update, which they detect through this count when they
        // are registered. The look & feel class may be the same (e.g. the Aqua dark mode was toggled), so the count is
        // increased here rather than only when the class changes.
        lookAndFeelGeneration++;
        WindowManager windowManager = instance;
        if (windowManager != null) {
            windowManager.mainFrames.forEach(MainFrame::updateFileTablesHeaderRenderer);
        }
        for (java.awt.Window window : java.awt.Window.getWindows()) {
            SwingUtilities.updateComponentTreeUI(window);
        }
    }

    /**
     * Reapplies the configured Look and Feel's light/dark counterpart without changing the saved preference.
     */
    public static void applySystemAppearance() {
        String configuredLookAndFeel = MuConfigurations.getPreferences().getVariable(MuPreference.LOOK_AND_FEEL);
        if (configuredLookAndFeel == null) {
            configuredLookAndFeel = UIManager.getLookAndFeel().getClass().getName();
        }
        String appearanceLookAndFeel = AquaDarkMode.getLookAndFeelForCurrentAppearance(configuredLookAndFeel);
        if (!appearanceLookAndFeel.equals(UIManager.getLookAndFeel().getClass().getName())) {
            instance.setLookAndFeel(configuredLookAndFeel);
        }
    }

    /**
     * Changes LooknFeel to the given one, updating the UI of each MainFrame.
     *
     * @param lnfName name of the new LooknFeel to use
     */
    private void setLookAndFeel(String lnfName) {
        try {
            String appearanceLookAndFeel = AquaDarkMode.getLookAndFeelForCurrentAppearance(lnfName);
            // Initializes class loading.
            // This is necessary due to Swing's UIDefaults.LazyProxyValue behaviour that just
            // won't use the right ClassLoader instance to load resources.
            Thread currentThread = Thread.currentThread();
            ClassLoader oldLoader = currentThread.getContextClassLoader();
            currentThread.setContextClassLoader(ExtensionManager.getClassLoader());

            var currentLaF = UIManager.getLookAndFeel();
            try {
                if (currentLaF == null || !appearanceLookAndFeel.equals(currentLaF.getClass().getName())) {
                    UIScaling.resetLookAndFeelFontScaling();
                    UIManager.setLookAndFeel(appearanceLookAndFeel);
                }
            } catch (UnsupportedLookAndFeelException e) {
                LOGGER.info("The chosen Look and Feel (that is non-standard) must be loaded now...");
                // TODO - load the required LaF and defer the rest?
                loadAdditionalLookAndFeels(); // we defer that to that point as it takes some time :)
                try {
                    UIManager.setLookAndFeel(appearanceLookAndFeel);
                } catch (UnsupportedLookAndFeelException e2) {
                    LOGGER.error("Failed to set Look and Feel: {}, error: {}. " +
                            "Going to revert to the current one.", appearanceLookAndFeel, e2.getMessage());

                    // Should be done better - to fall back to solid default LaF instead of current one.
                    UIManager.setLookAndFeel(currentLaF);
                }
            } finally {
                // The font scaling was reset for the look & feel that was to be installed: when it could not be, the
                // defaults that remain active have their fonts scaled already, which must not be scaled a second time
                UIScaling.syncLookAndFeelFontScaling();
            }

            // Restores the contextual ClassLoader.
            currentThread.setContextClassLoader(oldLoader);

            // Must precede the update of the components, which pick up the UI delegates installed here
            AquaDarkMode.install();

            // The scaled fonts must be in the defaults before the windows pick them up
            updateUIScale();

            refreshWindowsUI();

            mainFrames.forEach(MainFrame::updateFileTablesHeaderRenderer);
            mainFrames.forEach(e -> {
                SwingUtilities.updateComponentTreeUI(e.getJFrame());
            });
        } catch(Throwable e) {
            LOGGER.debug("Exception caught", e);
        }
    }

    private static String getLookAndFeelClassName() {
        LookAndFeel lookAndFeel = UIManager.getLookAndFeel();
        return lookAndFeel == null ? null : lookAndFeel.getClass().getName();
    }

    /**
     * Runs the given task on the event dispatch thread, immediately if already on it.
     */
    private static void runOnEventDispatchThread(Runnable runnable) {
        if (SwingUtilities.isEventDispatchThread())
            runnable.run();
        else
            SwingUtilities.invokeLater(runnable);
    }

    /**
     * Applies the current UI scale factor to the look &amp; feel fonts (for look &amp; feels that do not
     * scale them themselves, such as Metal) and to dialogs, whose size constraints and insets are
     * expressed in unscaled pixels.
     */
    private void updateUIScale() {
        // Desktop settings (e.g. DPI) may have changed: make sure the scale factor is recomputed, not served from a cache
        DesktopManager.getDesktopAdapter().refreshDesktopScaleFactor();
        UIScaling.scaleLookAndFeelFonts();
        // Icons, toolbar separators and icon padding are sized when they are created, so they are only up to date for
        // the UI scale in effect at that time: reload them if the effective scale has changed since
        float effectiveScale = UIScaling.getScaleFactor();
        boolean scaleChanged = effectiveScale != lastAppliedUIScale;
        // Margins also depend on the look & feel, which scales custom margins itself or not: the toolbar and the
        // command bar are refreshed when it changes too, even if the effective scale is the same
        String lookAndFeel = getLookAndFeelClassName();
        boolean lookAndFeelChanged = !Objects.equals(lookAndFeel, lastAppliedLookAndFeel);
        if (scaleChanged) {
            lastAppliedUIScale = effectiveScale;
            scaleGeneration++;
            // The icons have to be reloaded before the buttons that use them are refreshed
            ActionManager.reloadActionIcons();
            // The gap and divider of the folder panels are sized when they are created
            mainFrames.forEach(MainFrame::refreshFolderPanelsScale);
            // The status bar's loading indicator is sized when it is created too
            mainFrames.forEach(MainFrame::refreshStatusBarScale);
        }
        if (scaleChanged || lookAndFeelChanged) {
            lastAppliedLookAndFeel = lookAndFeel;
            if (lookAndFeelChanged)
                lookAndFeelGeneration++;
            mainFrames.forEach(MainFrame::refreshToolBarAndCommandBarScale);
        }
        // The UI scale factor may change without a theme font event being fired (e.g. when the look
        // & feel changes while the theme explicitly sets a font), so refresh the cached fonts and
        // notify their listeners explicitly. The file table, status bar, text editor, location
        // bar and terminal all cache the theme font they were last notified of, so each of them must be refreshed.
        ThemeManager.refreshCurrentFont(Theme.FILE_TABLE_FONT);
        ThemeManager.refreshCurrentFont(Theme.STATUS_BAR_FONT);
        ThemeManager.refreshCurrentFont(Theme.EDITOR_FONT);
        ThemeManager.refreshCurrentFont(Theme.LOCATION_BAR_FONT);
        ThemeManager.refreshCurrentFont(Theme.TERMINAL_FONT);
        // The user-chosen icon scale is stored raw in FileIcons; recompute the effective icon dimension
        // so that file icons use the UI scale established after the look & feel has been installed.
        FileIcons.refreshIconDimension();
        // The drive buttons' icons are loaded at the file icon dimension, which is up to date only now: they are
        // reloaded here rather than with the folder panels' dimensions above
        if (scaleChanged)
            mainFrames.forEach(MainFrame::refreshDriveButtonsIcon);
        // File tables derive their row height from the icon dimension, so tables that already exist must
        // recalculate it, consistently with the TABLE_ICON_SCALE and FILE_TABLE_FONT update paths.
        mainFrames.forEach(MainFrame::updateFileTablesRowHeight);
        // Register a supplier rather than copying the current value: the scale factor may change
        // at runtime (e.g. FlatLaf recomputes its user scale factor on look & feel and font
        // changes), and dialogs opened afterwards must use the current one.
        DialogToolkit.setScaleFactorSupplier(UIScaling::getScaleFactor);
    }

    /**
     * Returns how many times a change of the effective UI scale has been applied. Unlike the scale itself, it tells
     * whether the scale changed in between two points in time even if it is the same at both.
     */
    public static int getScaleGeneration() {
        return scaleGeneration;
    }

    /**
     * Returns how many times a change of the look &amp; feel, or a reinstallation of its UI defaults that updated the UI
     * of the windows, has been applied, which tells whether it changed between two points in time even if it is the
     * same at both. A look &amp; feel change refreshes the margins of the toolbar
     * and command bar, and the UI of the windows, but not what depends on the scale only.
     */
    public static int getLookAndFeelGeneration() {
        return lookAndFeelGeneration;
    }

    /**
     * Re-applies the current UI scale after the look &amp; feel has been set outside of this class
     * (e.g. the default look &amp; feel installed on first boot).
     */
    public static void refreshUIScale() {
        instance.updateUIScale();
    }


    ////////////////////////////
    // WindowListener methods //
    ////////////////////////////

    public void windowActivated(WindowEvent e) {
        Object source = e.getSource();
        
        // Return if event doesn't originate from a MainFrame/PreloadedJFrame (e.g. ViewerFrame or EditorFrame)
        if(!(source instanceof PreloadedJFrame))
            return;

        currentMainFrame = (MainFrame) ((PreloadedJFrame)source).getMainFrameObject();
        // Let MainFrame know that it is active in the foreground
        currentMainFrame.setForegroundActive(true);

        // Resets shift mode to false, since keyReleased events may have been lost during window switching
        CommandBar commandBar = currentMainFrame.getCommandBar();
        if(commandBar!=null)
            commandBar.setAlternateActionsMode(false);
    }

    public void windowDeactivated(WindowEvent e) {
        Object source = e.getSource();

        // Workaround for JRE bug #4841881 (http://bugs.sun.com/bugdatabase/view_bug.do?bug_id=4841881) /
        // which causes Alt+Tab to focus the menu bar under certain L&F.
        // This bug has also been reported as muCommander bug #89.
        MenuSelectionManager.defaultManager().clearSelectedPath();

        // Return if event doesn't originate from a MainFrame (e.g. ViewerFrame or EditorFrame)
        if(!(source instanceof PreloadedJFrame))
            return;

        // Let MainFrame know that it is not active anymore
        ((MainFrame)((PreloadedJFrame)source).getMainFrameObject()).setForegroundActive(false);
    }

    public void windowClosing(WindowEvent e) {
    }
    
    /**
     * windowClosed is synchronized so that it doesn't get called while quit() is executing.
     */
    public synchronized void windowClosed(WindowEvent e) {
        LOGGER.trace("called");

        Object source = e.getSource();

        if(source instanceof PreloadedJFrame) {
            var mainFrame = (MainFrame) ((PreloadedJFrame) source).getMainFrameObject();
            // Remove disposed MainFrame from the MainFrame list
            int frameIndex = mainFrames.indexOf(mainFrame);

            mainFrames.remove(mainFrame);

            // Update following windows titles to reflect the MainFrame's disposal.
            // Window titles show window number only if there is more than one window.
            // So if there is only one window left, we update first window's title so that it removes window number (#1).
            int nbFrames = mainFrames.size();
            if(nbFrames==1) {
                mainFrames.get(0).updateWindowTitle();
            }
            else {
                if(frameIndex!=-1) {
                    for(int i=frameIndex; i<nbFrames; i++)
                        mainFrames.get(i).updateWindowTitle();
                }
            }
        }

        // Test if there is at least one MainFrame still showing
        if(mainFrames.size()>0)
            return;

        // Test if there is at least one window (viewer, editor...) still showing
        Frame frames[] = Frame.getFrames();
        int nbFrames = frames.length;
        Frame frame;
        for(int i=0; i<nbFrames; i++) {
            frame = frames[i];
            if(frame.isShowing()) {
                LOGGER.debug("found active frame#"+i);
                return;
            }
        }

        // No more window showing, initiate shutdown sequence
        Application.initiateShutdown();
    }

    public void windowIconified(WindowEvent e) {
    }

    public void windowDeiconified(WindowEvent e) {
    }

    public void windowOpened(WindowEvent e) {
    }


    ///////////////////////////////////
    // ConfigurationListener methods //
    ///////////////////////////////////

    /**
     * Listens to certain configuration variables.
     */
    public void configurationChanged(ConfigurationEvent event) {
    	String var = event.getVariable();

    	// /!\ font.size is set after font.family in AppearancePrefPanel
    	// that's why we only listen to this one in order not to change Font twice
    	if (var.equals(MuPreferences.LOOK_AND_FEEL)) {
    		String lnfName = event.getValue();

    		if(!UIManager.getLookAndFeel().getClass().getName().equals(lnfName))
    			setLookAndFeel(lnfName);
    	}
    }

    public boolean isAdditionalLafsLoaded() {
        return additionalLafsLoaded;
    }
}
