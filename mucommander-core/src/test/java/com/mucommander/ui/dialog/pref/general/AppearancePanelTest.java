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

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.ResourceBundle;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.JComboBox;

import org.testng.annotations.Test;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;

import com.mucommander.conf.AppearanceMode;
import com.mucommander.conf.MuConfigurations;
import com.mucommander.conf.MuPreference;
import com.mucommander.conf.MuPreferences;
import com.mucommander.conf.MuPreferencesAPI;
import com.mucommander.translator.Translator;
import com.mucommander.ui.laf.AppearanceModeControl;

public class AppearancePanelTest {
    private final String[] translatorFields = { "dictionaryBundle", "languagesBundle", "availableLanguages" };
    private final Object[] previousTranslatorValues = new Object[translatorFields.length];
    private static final String LIGHT = "com.formdev.flatlaf.FlatLightLaf";
    private static final String DARK = "com.formdev.flatlaf.FlatDarkLaf";
    private static final String CUSTOM = "custom.LookAndFeel";
    private static final UIManager.LookAndFeelInfo[] OPTIONS = {
            new UIManager.LookAndFeelInfo("Light", LIGHT),
            new UIManager.LookAndFeelInfo("Dark", DARK),
            new UIManager.LookAndFeelInfo("Other", CUSTOM)
    };

    @BeforeClass
    public void initializeTranslations() throws Exception {
        for (int i = 0; i < translatorFields.length; i++) {
            Field field = Translator.class.getDeclaredField(translatorFields[i]);
            field.setAccessible(true);
            previousTranslatorValues[i] = field.get(null);
        }
        ResourceBundle dictionary = ResourceBundle.getBundle("dictionary");
        Translator.init(dictionary, dictionary, Collections.emptyList());
    }

    @AfterClass(alwaysRun = true)
    public void restoreTranslations() throws Exception {
        for (int i = 0; i < translatorFields.length; i++) {
            Field field = Translator.class.getDeclaredField(translatorFields[i]);
            field.setAccessible(true);
            field.set(null, previousTranslatorValues[i]);
        }
    }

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
                        assertTrue(combo.getSelectedItem().containsClass(saved));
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
                assertTrue(combo.getSelectedItem().containsClass(DARK));
                assertFalse(combo.commit(preferences));
                assertEquals(preferences.getVariable(MuPreference.LOOK_AND_FEEL), "custom.MissingLaf");
                for (int i = 0; i < combo.getItemCount(); i++) {
                    if (combo.getItemAt(i).containsClass(CUSTOM)) {
                        combo.setSelectedIndex(i);
                        break;
                    }
                }
                assertTrue(combo.commit(preferences));
                assertEquals(preferences.getVariable(MuPreference.LOOK_AND_FEEL), CUSTOM);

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
                    new AppearancePanel.AppearanceModeComboBox(stored::get, null, notifications::incrementAndGet);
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

    @Test
    public void missingAppearanceInfersLegacyDarkWithoutChangingPreferences() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AtomicReference<String> stored = new AtomicReference<>();
            AppearancePanel.AppearanceModeComboBox combo =
                    new AppearancePanel.AppearanceModeComboBox(stored::get, DARK, () -> {});
            assertEquals(combo.getSelectedItem(), AppearanceMode.DARK);
            assertFalse(combo.hasChanged());
            combo.updateUI();
            assertFalse(combo.hasChanged());
            assertEquals(stored.get(), null);
            combo.setSelectedItem(AppearanceMode.LIGHT);
            assertTrue(combo.hasChanged());
        });
    }

    @Test
    public void unsupportedSystemModeRemainsVisibleUntilChanged() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JComboBox<AppearanceMode> combo = new JComboBox<>();
            AppearanceModeControl.configure(combo, AppearanceMode.SYSTEM, false);
            assertEquals(combo.getSelectedItem(), AppearanceMode.SYSTEM);
            assertEquals(combo.getItemCount(), 3);
            combo.setSelectedItem(AppearanceMode.DARK);
            assertEquals(combo.getSelectedItem(), AppearanceMode.DARK);
            assertEquals(combo.getItemCount(), 2);

            JComboBox<AppearanceMode> supported = new JComboBox<>();
            AppearanceModeControl.configure(supported, AppearanceMode.LIGHT, true);
            assertEquals(supported.getItemCount(), 3);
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
