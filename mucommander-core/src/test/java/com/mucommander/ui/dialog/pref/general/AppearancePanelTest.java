/*
 * This file is part of muCommander, http://www.mucommander.com
 *
 * muCommander is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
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

package com.mucommander.ui.dialog.pref.general;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.testng.annotations.Test;

import com.mucommander.conf.AppearanceMode;
import com.mucommander.conf.MuConfigurations;
import com.mucommander.conf.MuPreference;
import com.mucommander.conf.MuPreferences;
import com.mucommander.conf.MuPreferencesAPI;

public class AppearancePanelTest {
    private static final String LIGHT = "com.formdev.flatlaf.FlatLightLaf";
    private static final String DARK = "com.formdev.flatlaf.FlatDarkLaf";
    private static final UIManager.LookAndFeelInfo[] OPTIONS = {
            new UIManager.LookAndFeelInfo("Light", LIGHT),
            new UIManager.LookAndFeelInfo("Dark", DARK)
    };

    @Test
    public void unrelatedCommitPreservesSavedLookAndFeelAcrossReopening() throws Exception {
        MuPreferencesAPI preferences = MuConfigurations.getPreferences();
        String previous = preferences.getVariable(MuPreference.LOOK_AND_FEEL);
        try {
            SwingUtilities.invokeAndWait(() -> {
                for (String saved : new String[] { LIGHT, DARK }) {
                    String active = saved.equals(LIGHT) ? DARK : LIGHT;
                    preferences.setVariable(MuPreference.LOOK_AND_FEEL, saved);
                    for (int open = 0; open < 2; open++) {
                        AppearancePanel.LookAndFeelComboBox combo =
                                new AppearancePanel.LookAndFeelComboBox(() -> OPTIONS);
                        combo.populate(saved, active);
                        assertEquals(combo.getSelectedIndex(), saved.equals(LIGHT) ? 0 : 1);
                        assertFalse(combo.hasChanged());
                        assertFalse(combo.commit(preferences));
                        assertEquals(preferences.getVariable(MuPreference.LOOK_AND_FEEL), saved);
                    }
                }
            });
        } finally {
            restoreLookAndFeel(preferences, previous);
        }
    }

    @Test
    public void unavailableAndMissingLookAndFeelsAreNotSavedUntilChanged() throws Exception {
        MuPreferencesAPI preferences = MuConfigurations.getPreferences();
        String previous = preferences.getVariable(MuPreference.LOOK_AND_FEEL);
        try {
            SwingUtilities.invokeAndWait(() -> {
                preferences.setVariable(MuPreference.LOOK_AND_FEEL, "custom.MissingLaf");
                AppearancePanel.LookAndFeelComboBox combo =
                        new AppearancePanel.LookAndFeelComboBox(() -> OPTIONS);
                combo.populate("custom.MissingLaf", DARK);
                assertEquals(combo.getSelectedIndex(), 1);
                assertFalse(combo.commit(preferences));
                assertEquals(preferences.getVariable(MuPreference.LOOK_AND_FEEL), "custom.MissingLaf");
                combo.setSelectedIndex(0);
                assertTrue(combo.commit(preferences));
                assertEquals(preferences.getVariable(MuPreference.LOOK_AND_FEEL), LIGHT);

                preferences.removeVariable(MuPreferences.LOOK_AND_FEEL);
                combo.populate(null, DARK);
                assertFalse(combo.commit(preferences));
                assertEquals(preferences.getVariable(MuPreference.LOOK_AND_FEEL), null);
            });
        } finally {
            restoreLookAndFeel(preferences, previous);
        }
    }

    @Test
    public void reselectingDefaultLightIsAnExplicitAppearanceChoice() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AtomicReference<String> stored = new AtomicReference<>();
            AtomicInteger notifications = new AtomicInteger();
            AppearancePanel.AppearanceModeComboBox combo =
                    new AppearancePanel.AppearanceModeComboBox(stored::get, notifications::incrementAndGet);
            assertEquals(combo.getSelectedItem(), AppearanceMode.LIGHT);
            assertFalse(combo.hasChanged());
            combo.updateUI();
            assertFalse(combo.hasChanged());
            combo.setSelectedItem(AppearanceMode.LIGHT);
            assertTrue(combo.hasChanged());
            assertEquals(notifications.get(), 1);
            stored.set("light");
            combo.markCommitted();
            assertFalse(combo.hasChanged());
            combo.setSelectedItem(AppearanceMode.DARK);
            assertTrue(combo.hasChanged());
            combo.setSelectedItem(AppearanceMode.LIGHT);
            assertFalse(combo.hasChanged());
        });
    }

    private static void restoreLookAndFeel(MuPreferencesAPI preferences, String value) {
        if (value == null) {
            preferences.removeVariable(MuPreferences.LOOK_AND_FEEL);
        } else {
            preferences.setVariable(MuPreference.LOOK_AND_FEEL, value);
        }
    }
}
