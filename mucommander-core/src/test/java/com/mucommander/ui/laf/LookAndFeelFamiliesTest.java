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

package com.mucommander.ui.laf;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertTrue;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.ListResourceBundle;
import java.util.ResourceBundle;

import javax.swing.UIManager.LookAndFeelInfo;

import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import com.mucommander.conf.AppearanceMode;
import com.mucommander.translator.Translator;
import com.mucommander.ui.laf.LookAndFeelFamilies.Entry;

public class LookAndFeelFamiliesTest {
    private static final String LIGHT = "com.formdev.flatlaf.FlatLightLaf";
    private static final String DARK = "com.formdev.flatlaf.FlatDarkLaf";
    private static final String INTELLIJ = "com.formdev.flatlaf.FlatIntelliJLaf";
    private static final String DARCULA = "com.formdev.flatlaf.FlatDarculaLaf";
    private static final String MAC_LIGHT = "com.formdev.flatlaf.themes.FlatMacLightLaf";
    private static final String MAC_DARK = "com.formdev.flatlaf.themes.FlatMacDarkLaf";

    private final String[] translatorFields = { "dictionaryBundle", "languagesBundle", "availableLanguages" };
    private final Object[] previousTranslatorValues = new Object[translatorFields.length];

    @BeforeClass
    public void initializeTranslations() throws Exception {
        for (int i = 0; i < translatorFields.length; i++) {
            Field field = Translator.class.getDeclaredField(translatorFields[i]);
            field.setAccessible(true);
            previousTranslatorValues[i] = field.get(null);
        }
        ResourceBundle bundle = new ListResourceBundle() {
            @Override
            protected Object[][] getContents() {
                return new Object[][] {
                        { "prefs_dialog.look_and_feel.modes", "light / dark" },
                        { "prefs_dialog.look_and_feel.modes_auto", "light / dark / auto" }
                };
            }
        };
        Translator.init(bundle, bundle, Collections.emptyList());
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
    public void completePairsAreGroupedAndSortedUsingOriginalLightInfo() {
        LookAndFeelInfo light = info("Original light", LIGHT);
        LookAndFeelInfo intellij = info("Original IntelliJ", INTELLIJ);
        LookAndFeelInfo macLight = info("Original Mac", MAC_LIGHT);
        LookAndFeelInfo custom = info("A custom theme", "custom.FlatDarkLaf");
        List<Entry> entries = LookAndFeelFamilies.entries(new LookAndFeelInfo[] {
                info("Dark", DARK), macLight, info("Darcula", DARCULA), custom, light,
                info("Mac dark", MAC_DARK), intellij, info("Duplicate", DARK), info("Duplicate", LIGHT)
        }, true);

        assertEquals(entries.size(), 4);
        assertEquals(entries.get(0).getName(), "A custom theme");
        assertSame(entries.get(0).getInfo(), custom);
        assertFalse(entries.get(0).isFamily());
        assertFamily(entries.get(1), "FlatLaf (light / dark / auto)", light, DARK);
        assertFamily(entries.get(2), "FlatLaf IntelliJ (light / dark / auto)", intellij, DARCULA);
        assertFamily(entries.get(3), "FlatLaf macOS (light / dark / auto)", macLight, MAC_DARK);
        assertFalse(entries.get(1).containsClass(null));
        assertFalse(entries.get(1).containsClass("custom.FlatDarkLaf"));

        List<Entry> withoutAuto = LookAndFeelFamilies.entries(new LookAndFeelInfo[] { light, info("Dark", DARK) },
                false);
        assertEquals(withoutAuto.get(0).getName(), "FlatLaf (light / dark)");
    }

    @Test
    public void incompletePairsAndCustomClassesStayIndividual() {
        LookAndFeelInfo light = info("Unpaired light", LIGHT);
        LookAndFeelInfo dark = info("Unpaired darcula", DARCULA);
        LookAndFeelInfo custom = info("Custom", "custom.FlatLightLaf");
        List<Entry> entries = LookAndFeelFamilies.entries(new LookAndFeelInfo[] { light, dark, custom }, false);

        assertEquals(entries.size(), 3);
        assertEquals(entries.get(0).getName(), "Custom");
        assertEquals(entries.get(1).getName(), "Unpaired darcula");
        assertEquals(entries.get(2).getName(), "Unpaired light");
        for (Entry entry : entries) {
            assertFalse(entry.isFamily());
            assertTrue(entry.containsClass(entry.getClassName()));
            assertEquals(entry.getClassName(), entry.getInfo().getClassName());
        }
        assertFalse(entries.get(2).containsClass(DARK));
    }

    @Test
    public void findsLegacyClassesBeforeCurrentOrFallback() {
        List<Entry> entries = LookAndFeelFamilies.entries(new LookAndFeelInfo[] {
                info("Custom", "custom.Theme"), info("Dark", DARK), info("Light", LIGHT)
        }, false);
        assertEquals(LookAndFeelFamilies.findIndex(entries, LIGHT, "custom.Theme"), 1);
        assertEquals(LookAndFeelFamilies.findIndex(entries, DARK, "custom.Theme"), 1);
        assertEquals(LookAndFeelFamilies.findIndex(entries, "custom.Theme", DARK), 0);
        assertEquals(LookAndFeelFamilies.findIndex(entries, "missing.Theme", DARK), 1);
        assertEquals(LookAndFeelFamilies.findIndex(entries, "missing.Theme", LIGHT + "$Adaptive"), 1);
        assertEquals(LookAndFeelFamilies.findIndex(entries, null, null), 0);
        assertEquals(LookAndFeelFamilies.findIndex(Collections.emptyList(), DARK, LIGHT), -1);
    }

    @DataProvider
    public Object[][] pairs() {
        return new Object[][] { { LIGHT, DARK }, { INTELLIJ, DARCULA }, { MAC_LIGHT, MAC_DARK } };
    }

    @Test(dataProvider = "pairs")
    public void mapsBothDirectionsAndInfersAppearance(String light, String dark) {
        assertEquals(LookAndFeelFamilies.forAppearance(light, false), light);
        assertEquals(LookAndFeelFamilies.forAppearance(light, true), dark);
        assertEquals(LookAndFeelFamilies.forAppearance(dark, false), light);
        assertEquals(LookAndFeelFamilies.forAppearance(dark, true), dark);
        assertEquals(LookAndFeelFamilies.impliedAppearance(light), AppearanceMode.LIGHT);
        assertEquals(LookAndFeelFamilies.impliedAppearance(dark), AppearanceMode.DARK);
    }

    @Test
    public void unknownAndNullClassesAreUnchanged() {
        for (String value : new String[] { null, "custom.FlatDarkLaf", LIGHT + "Subclass", "" }) {
            assertEquals(LookAndFeelFamilies.forAppearance(value, true), value);
            assertEquals(LookAndFeelFamilies.forAppearance(value, false), value);
            assertNull(LookAndFeelFamilies.impliedAppearance(value));
        }
    }

    @Test
    public void explicitOverrideSelectsTheMatchingFamilyVariant() {
        List<Entry> entries = LookAndFeelFamilies.entries(new LookAndFeelInfo[] {
                info("Light", LIGHT), info("Dark", DARK)
        }, false);
        AquaDarkMode.setExplicitOverride(true);
        try {
            AquaDarkMode.initializeStartupAppearance(AppearanceMode.DARK);
            assertEquals(entries.get(0).getClassNameForOverride(), DARK);
            AquaDarkMode.initializeStartupAppearance(AppearanceMode.LIGHT);
            assertEquals(entries.get(0).getClassNameForOverride(), LIGHT);
        } finally {
            AquaDarkMode.setExplicitOverride(false);
            AquaDarkMode.initializeStartupAppearance(AppearanceMode.LIGHT);
        }
    }

    private static LookAndFeelInfo info(String name, String className) {
        return new LookAndFeelInfo(name, className);
    }

    private static void assertFamily(Entry entry, String name, LookAndFeelInfo light, String dark) {
        assertTrue(entry.isFamily());
        assertEquals(entry.getName(), name);
        assertEquals(entry.toString(), name);
        assertSame(entry.getInfo(), light);
        assertEquals(entry.getClassName(), light.getClassName());
        assertTrue(entry.containsClass(light.getClassName()));
        assertTrue(entry.containsClass(dark));
    }
}
