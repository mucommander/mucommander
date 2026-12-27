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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.swing.UIManager;

import com.mucommander.conf.AppearanceMode;
import com.mucommander.translator.Translator;

/** Builds display entries for installed look and feels and their known appearance variants. */
public final class LookAndFeelFamilies {
    private static final Family[] FAMILIES = {
            new Family("FlatLaf", "com.formdev.flatlaf.FlatLightLaf", "com.formdev.flatlaf.FlatDarkLaf"),
            new Family("FlatLaf IntelliJ", "com.formdev.flatlaf.FlatIntelliJLaf",
                    "com.formdev.flatlaf.FlatDarculaLaf"),
            new Family("FlatLaf macOS", "com.formdev.flatlaf.themes.FlatMacLightLaf",
                    "com.formdev.flatlaf.themes.FlatMacDarkLaf")
    };

    private LookAndFeelFamilies() {
    }

    /** A display name and its original representative, optionally encompassing both family variants. */
    public static final class Entry {
        private final String name;
        private final UIManager.LookAndFeelInfo info;
        private final String className;
        private final String alternateClassName;

        private Entry(String name, UIManager.LookAndFeelInfo info, String alternateClassName) {
            this.name = name;
            this.info = info;
            this.className = info.getClassName();
            this.alternateClassName = alternateClassName;
        }

        public String getName() {
            return name;
        }

        public String getClassName() {
            return className;
        }

        public UIManager.LookAndFeelInfo getInfo() {
            return info;
        }

        public boolean containsClass(String className) {
            return className != null
                    && (className.equals(this.className) || className.equals(alternateClassName));
        }

        public boolean isFamily() {
            return alternateClassName != null;
        }

        /**
         * Returns the appropriate variant when the application appearance is controlled externally.
         */
        public String getClassNameForOverride() {
            return isFamily() && AquaDarkMode.hasExplicitOverride()
                    ? forAppearance(className, AquaDarkMode.isCommittedDarkAppearance()) : className;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    /** Groups complete registered pairs and sorts the resulting entries by their display names. */
    public static List<Entry> entries(UIManager.LookAndFeelInfo[] options, boolean autoSupported) {
        Map<String, UIManager.LookAndFeelInfo> installed = new LinkedHashMap<>();
        for (UIManager.LookAndFeelInfo option : options) {
            installed.putIfAbsent(option.getClassName(), option);
        }

        List<Entry> result = new ArrayList<>();
        for (Family family : FAMILIES) {
            UIManager.LookAndFeelInfo light = installed.get(family.light);
            UIManager.LookAndFeelInfo dark = installed.get(family.dark);
            if (light != null && dark != null) {
                String annotation = Translator.get(autoSupported
                        ? "prefs_dialog.look_and_feel.modes_auto" : "prefs_dialog.look_and_feel.modes");
                result.add(new Entry(family.name + " (" + annotation + ")", light, family.dark));
                installed.remove(family.light);
                installed.remove(family.dark);
            }
        }
        for (UIManager.LookAndFeelInfo info : installed.values()) {
            result.add(new Entry(info.getName(), info, null));
        }
        result.sort(Comparator.comparing(Entry::getName));
        return result;
    }

    /** Returns the matching known variant, or the input unchanged for an unknown class. */
    public static String forAppearance(String className, boolean dark) {
        for (Family family : FAMILIES) {
            if (family.matches(className)) {
                return dark ? family.dark : family.light;
            }
        }
        return className;
    }

    /** Returns the appearance implied by a known class, or null for an unknown class. */
    public static AppearanceMode impliedAppearance(String className) {
        for (Family family : FAMILIES) {
            if (family.light.equals(className)) {
                return AppearanceMode.LIGHT;
            }
            if (family.dark.equals(className)) {
                return AppearanceMode.DARK;
            }
        }
        return null;
    }

    /** Finds the saved class, then the current class, or falls back to the first entry. */
    public static int findIndex(List<Entry> entries, String savedClass, String currentClass) {
        for (String className : new String[] { savedClass, currentClass }) {
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).containsClass(className)) {
                    return i;
                }
            }
        }
        if (currentClass != null && !currentClass.isEmpty()) {
            for (int i = 0; i < entries.size(); i++) {
                String className = entries.get(i).getClassName();
                if (currentClass.startsWith(className) || className.startsWith(currentClass)) {
                    return i;
                }
            }
        }
        return entries.isEmpty() ? -1 : 0;
    }

    private static final class Family {
        private final String name;
        private final String light;
        private final String dark;

        private Family(String name, String light, String dark) {
            this.name = name;
            this.light = light;
            this.dark = dark;
        }

        private boolean matches(String className) {
            return Objects.equals(light, className) || Objects.equals(dark, className);
        }
    }
}
