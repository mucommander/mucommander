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

package com.mucommander.conf;

/**
 * Appearance (light or dark) that the windows of muCommander use on macOS.
 *
 * <p>The appearance is passed to the JVM through the {@link #APPLE_APPEARANCE_PROPERTY} system property. The JVM
 * reads this property only once, when AWT is initialized, so the mode has to be applied at the very beginning of the
 * application start-up. A change of the preference is applied to the running application by the macOS module, which
 * sets the appearance of the application natively. An explicitly configured property takes precedence over this
 * preference.</p>
 *
 * @see MuPreferences#APPEARANCE_MODE
 */
public enum AppearanceMode {
    /** Always use the light appearance. This is the default, and it is also what the JVM uses when nothing is set. */
    LIGHT("light", null),

    /** Always use the dark appearance. */
    DARK("dark", "NSAppearanceNameDarkAqua"),

    /** Follow the appearance that is selected in the system settings. */
    SYSTEM("system", "system");

    /** Name of the system property that tells the macOS JVM which appearance to use. */
    public static final String APPLE_APPEARANCE_PROPERTY = "apple.awt.application.appearance";

    private final String name;
    private final String appleAppearance;

    AppearanceMode(String name, String appleAppearance) {
        this.name = name;
        this.appleAppearance = appleAppearance;
    }

    /**
     * Returns the value to set {@link #APPLE_APPEARANCE_PROPERTY} to in order to get this mode.
     *
     * @return the value of the system property, or {@code null} if the property should be left unset
     * (the JVM uses the light appearance when the property is not set)
     */
    public String toAppleAppearance() {
        return appleAppearance;
    }

    /**
     * Returns the mode that is described by the given configuration value.
     *
     * @param value the value that is stored in the configuration, see {@link #toString()}
     * @return the matching mode (the comparison ignores case and surrounding whitespace), or {@link #LIGHT} if the
     * value is {@code null} or unknown
     */
    public static AppearanceMode fromString(String value) {
        if (value != null) {
            String trimmed = value.trim();
            for (AppearanceMode mode : values()) {
                if (mode.name.equalsIgnoreCase(trimmed)) {
                    return mode;
                }
            }
        }
        return LIGHT;
    }

    /**
     * Returns the value that represents this mode in the configuration.
     *
     * @return the name of the mode in lower case
     */
    @Override
    public String toString() {
        return name;
    }
}
