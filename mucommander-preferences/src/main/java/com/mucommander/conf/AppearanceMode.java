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
 * Appearance (light or dark) that muCommander uses where the platform or Look and Feel supports it.
 *
 * @see MuPreferences#APPEARANCE_MODE
 */
public enum AppearanceMode {
    /** Always use the light appearance. This is the default. */
    LIGHT("light"),

    /** Always use the dark appearance. */
    DARK("dark"),

    /** Follow the appearance that is selected in the system settings. */
    SYSTEM("system");

    private final String name;

    AppearanceMode(String name) {
        this.name = name;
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
