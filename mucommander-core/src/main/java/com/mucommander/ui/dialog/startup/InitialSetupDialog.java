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

package com.mucommander.ui.dialog.startup;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import com.mucommander.commons.util.ui.dialog.FocusDialog;
import com.mucommander.commons.util.ui.layout.YBoxPanel;
import com.mucommander.conf.MuConfigurations;
import com.mucommander.conf.MuPreference;
import com.mucommander.conf.AppearanceMode;
import com.mucommander.translator.Translator;
import com.mucommander.ui.dialog.InformationDialog;
import com.mucommander.ui.laf.AppearanceModeControl;
import com.mucommander.ui.laf.AquaDarkMode;
import com.mucommander.ui.laf.LookAndFeelFamilies;
import com.mucommander.ui.laf.LookAndFeelFamilies.Entry;
import com.mucommander.ui.main.WindowManager;
import com.mucommander.ui.theme.Theme;
import com.mucommander.ui.theme.ThemeManager;

/**
 * Dialog box allowing users to select misc. setup options for muCommander.
 * @author Nicolas Rinaudo
 */
public class InitialSetupDialog extends FocusDialog implements ActionListener {
    // - Instance fields -----------------------------------------------------------------
    // -----------------------------------------------------------------------------------
    /** All available look and feels. */
    private List<Entry> lookAndFeels;
    /** Used to select a startup theme. */
    private JComboBox<Theme> themeComboBox;
    /** Used to select a look and feel. */
    private JComboBox<Entry> lfComboBox;
    private JComboBox<AppearanceMode> appearanceComboBox;
    private String initialLookAndFeel;
    private boolean appearanceSelected;
    private boolean appearancePreviewed;
    /** Used to validate the user's choice. */
    private JButton   okButton;

    /** Appearance in use when the dialog was opened, restored if it is closed without confirmation. */
    private String runtimeLookAndFeel;
    private Consumer<Consumer<Boolean>> restoreAppearance;
    private boolean lookAndFeelPreviewed;
    private boolean closed;
    private boolean accepted;
    private boolean restartWarningShown;
    private Runnable deferredConfirmation;



    // - Initialisation ------------------------------------------------------------------
    // -----------------------------------------------------------------------------------
    /**
     * Creates the dialog's theme panel.
     * @return the dialog's theme panel.
     */
    private JPanel createThemePanel() {
        // Initialises the theme panel.
        JPanel themePanel = new YBoxPanel(); // Theme panel.
        themePanel.setAlignmentX(LEFT_ALIGNMENT);
        themePanel.setBorder(BorderFactory.createTitledBorder(Translator.get("prefs_dialog.themes")));

        // Adds the panel description.
        JPanel tempPanel = new JPanel(new FlowLayout(FlowLayout.LEFT)); // Temporary panel used to hold the dialog's description.
        tempPanel.add(new JLabel(Translator.get("setup.theme") + ':'));
        themePanel.add(tempPanel);

        // Adds the theme combo box.
        themeComboBox = new JComboBox<>();
        Iterator<Theme> themes = ThemeManager.availableThemes(); // All available themes.
        int index = 0; // Index of the currently analyzed theme.
        int selectedIndex = 0; // Index of the current theme in the combo box.

        // Adds all themes to the combo box.
        while (themes.hasNext()) {
            Theme theme = themes.next();
            themeComboBox.addItem(theme);
            if (ThemeManager.isCurrentTheme(theme))
                selectedIndex = index;
            index++;
        }
        // Selects the current theme.
        themeComboBox.setSelectedIndex(selectedIndex);
        themeComboBox.addActionListener(this);
        themePanel.add(themeComboBox);

        return themePanel;
    }

    /**
     * Creates the dialog's look and feel panel.
     * @return the dialog's look and feel panel.
     */
    private JPanel createLookAndFeelPanel() {
        // Initialises the theme panel.
        JPanel lfPanel = new YBoxPanel(); // Look and feel panel.
        lfPanel.setAlignmentX(LEFT_ALIGNMENT);
        lfPanel.setBorder(BorderFactory.createTitledBorder(Translator.get("prefs_dialog.look_and_feel")));

        // Adds the panel description.
        JPanel tempPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));  // Temporary panel used to hold the dialog's description.
        tempPanel.add(new JLabel(Translator.get("setup.look_and_feel") + ':'));
        lfPanel.add(tempPanel);

        // Initializes the L&F combo box.
        lfComboBox = new JComboBox<>();
        // Makes sure all additional look&feels (e.g. FlatMac Light/Dark) are registered before listing them.
        WindowManager.getInstance().loadAdditionalLookAndFeels();
        boolean systemSupported = AquaDarkMode.isSystemAppearanceSupported();
        lookAndFeels = LookAndFeelFamilies.entries(UIManager.getInstalledLookAndFeels(), systemSupported);
        String currentLf = UIManager.getLookAndFeel().getClass().getName(); // Name of the current look&feel.
        runtimeLookAndFeel = currentLf;
        restoreAppearance = AquaDarkMode.captureAppearance();
        String savedLf = MuConfigurations.getPreferences().getVariable(MuPreference.LOOK_AND_FEEL);
        for (Entry entry : lookAndFeels) {
            lfComboBox.addItem(entry);
        }
        lfComboBox.setSelectedIndex(LookAndFeelFamilies.findIndex(lookAndFeels, savedLf, currentLf));
        Entry initial = (Entry) lfComboBox.getSelectedItem();
        initialLookAndFeel = initial == null ? null : initial.getClassName();
        lfComboBox.addActionListener(this);
        lfPanel.add(lfComboBox);

        String storedMode = MuConfigurations.getPreferences().getVariable(MuPreference.APPEARANCE_MODE);
        AppearanceMode initialMode = storedMode == null ? LookAndFeelFamilies.impliedAppearance(savedLf) : null;
        if (initialMode == null) {
            initialMode = AppearanceMode.fromString(storedMode);
        }
        appearanceComboBox = new JComboBox<>();
        AppearanceModeControl.configure(appearanceComboBox, initialMode, systemSupported);
        appearanceComboBox.addActionListener(this);
        JPanel appearancePanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        appearancePanel.add(new JLabel(Translator.get("prefs_dialog.appearance_mode") + ':'));
        appearancePanel.add(appearanceComboBox);
        lfPanel.add(appearancePanel);

        return lfPanel;
    }

    /**
     * Creates the dialog's main panel.
     * @return the dialog's main panel.
     */
    private JPanel createMainPanel() {
        YBoxPanel mainPanel;
        JPanel    okPanel;

        mainPanel   = new YBoxPanel();
        mainPanel.add(new JLabel(Translator.get("setup.intro")));
        mainPanel.addSpace(10);
        mainPanel.add(createThemePanel());
        mainPanel.addSpace(10);
        mainPanel.add(createLookAndFeelPanel());
        mainPanel.addSpace(10);

        okPanel = new JPanel();
        okPanel.setLayout(new FlowLayout(FlowLayout.TRAILING));
        okPanel.add(okButton = new JButton(Translator.get("ok")));
        okButton.addActionListener(this);

        mainPanel.add(okPanel);

        return mainPanel;
    }

    /**
     * Creates a new InitialSetupDialog.
     * @param owner dialog's owner.
     */
    public InitialSetupDialog(Frame owner) {
        super(owner, Translator.get("setup.title"), owner);

        getContentPane().add(createMainPanel(), BorderLayout.CENTER);
        setResizable(false);
        setInitialFocusComponent(themeComboBox);
        setKeyboardDisposalEnabled(false);
        getRootPane().setDefaultButton(okButton);
    }


    // - ActionListener code -------------------------------------------------------------
    // -----------------------------------------------------------------------------------
    public void actionPerformed(ActionEvent e) {
        if(e.getSource() == themeComboBox)
            ThemeManager.setCurrentTheme((Theme)themeComboBox.getSelectedItem());
        else if(e.getSource() == lfComboBox) {
            Entry selection = (Entry) lfComboBox.getSelectedItem();
            if (selection != null) {
                previewLookAndFeel(selection);
                if (appearanceComboBox.isEnabled()
                        && MuConfigurations.getPreferences().getVariable(MuPreference.APPEARANCE_MODE) == null) {
                    previewAppearance();
                }
            }
        }
        else if(e.getSource() == appearanceComboBox) {
            appearanceSelected = true;
            Entry selection = (Entry) lfComboBox.getSelectedItem();
            if (selection != null) {
                previewLookAndFeel(selection);
                previewAppearance();
            }
        }
        else if(e.getSource() == okButton) {
            Entry selection = (Entry) lfComboBox.getSelectedItem();
            if (selection == null) {
                return;
            }
            String savedLf = MuConfigurations.getPreferences().getVariable(MuPreference.LOOK_AND_FEEL);
            boolean changed = !Objects.equals(initialLookAndFeel, selection.getClassName());
            boolean saveAppearance = appearanceComboBox.isEnabled() && (appearanceSelected
                    || (MuConfigurations.getPreferences().getVariable(MuPreference.APPEARANCE_MODE) == null
                        && (changed || appearancePreviewed || savedLf == null)));
            if (saveAppearance && !appearanceSelected && !changed) {
                previewAppearance();
            }
            okButton.setEnabled(false);
            lfComboBox.setEnabled(false);
            appearanceComboBox.setEnabled(false);
            themeComboBox.setEnabled(false);
            Runnable save = () -> {
                ThemeManager.setCurrentTheme((Theme) themeComboBox.getSelectedItem());
                if (changed || savedLf == null) {
                    MuConfigurations.getPreferences().setVariable(MuPreference.LOOK_AND_FEEL,
                            selection.getClassNameForOverride());
                }
                if (saveAppearance) {
                    MuConfigurations.getPreferences().setVariable(MuPreference.APPEARANCE_MODE,
                            ((AppearanceMode) appearanceComboBox.getSelectedItem()).toString());
                }
            };
            accepted = true;
            AquaDarkMode.runAfterPendingAppearanceChanges(
                    () -> SwingUtilities.invokeLater(() -> confirm(save)));
        }
    }

    private void confirm(Runnable save) {
        // The warning's modal event loop dispatches this too, and disposing now would take the warning down.
        if (restartWarningShown) {
            deferredConfirmation = () -> confirm(save);
            return;
        }
        if (closed && !accepted) {
            return;
        }
        save.run();
        closed = true;
        WindowManager.getInstance().endLookAndFeelPreview();
        dispose();
    }

    @Override
    public void dispose() {
        if (!closed) {
            closed = true;
            if (!accepted) {
                revertPreview();
            }
        }
        super.dispose();
    }

    private void revertPreview() {
        if (!lookAndFeelPreviewed) {
            return;
        }
        WindowManager manager = WindowManager.getInstance();
        manager.endLookAndFeelPreview();
        String savedOnClose = MuConfigurations.getPreferences().getVariable(MuPreference.LOOK_AND_FEEL);
        Runnable restoreLookAndFeel = () -> {
            // the restoration may be deferred: a Look and Feel chosen in the meantime wins
            if (!Objects.equals(savedOnClose,
                    MuConfigurations.getPreferences().getVariable(MuPreference.LOOK_AND_FEEL))) {
                return;
            }
            manager.previewLookAndFeel(runtimeLookAndFeel);
            manager.endLookAndFeelPreview();
        };
        if (appearancePreviewed) {
            restoreAppearance.accept(restored -> {
                restoreLookAndFeel.run();
                if (!restored) {
                    InformationDialog.showWarningDialog(getOwner(),
                            Translator.get("prefs_dialog.appearance_mode.restart"));
                }
            });
        } else {
            restoreLookAndFeel.run();
        }
    }

    private void previewLookAndFeel(Entry selection) {
        lookAndFeelPreviewed = true;
        WindowManager.getInstance().previewLookAndFeel(selection.getClassNameForOverride());
    }

    private void previewAppearance() {
        appearancePreviewed = true;
        AppearanceMode mode = (AppearanceMode) appearanceComboBox.getSelectedItem();
        if (!AquaDarkMode.applyAtRuntime(mode, applied -> {
            if (!applied) {
                showRestartWarning();
            }
        })) {
            showRestartWarning();
        }
    }

    private void showRestartWarning() {
        restartWarningShown = true;
        InformationDialog.showWarningDialog(this, Translator.get("prefs_dialog.appearance_mode.restart"));
        restartWarningShown = false;
        Runnable confirmation = deferredConfirmation;
        deferredConfirmation = null;
        if (confirmation != null) {
            confirmation.run();
        }
    }
}
