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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link AppearanceMode} and for the configuration entries that store it.
 */
public class AppearanceModeTest {

    /**
     * The values that are written to the configuration are parsed back to the matching modes.
     */
    @Test
    public void fromStringParsesKnownValues() {
        assertEquals(AppearanceMode.LIGHT, AppearanceMode.fromString("light"));
        assertEquals(AppearanceMode.DARK, AppearanceMode.fromString("dark"));
        assertEquals(AppearanceMode.SYSTEM, AppearanceMode.fromString("system"));
    }

    /**
     * A configuration file that was edited by hand may differ in case or contain whitespace.
     */
    @Test
    public void fromStringIgnoresCaseAndWhitespace() {
        assertEquals(AppearanceMode.DARK, AppearanceMode.fromString("DARK"));
        assertEquals(AppearanceMode.SYSTEM, AppearanceMode.fromString("  System\n"));
    }

    /**
     * Missing and unknown values fall back to the light appearance, which is what the JVM uses by default.
     */
    @Test
    public void fromStringFallsBackToLight() {
        assertEquals(AppearanceMode.LIGHT, AppearanceMode.fromString(null));
        assertEquals(AppearanceMode.LIGHT, AppearanceMode.fromString(""));
        assertEquals(AppearanceMode.LIGHT, AppearanceMode.fromString("NSAppearanceNameDarkAqua"));
        assertEquals(AppearanceMode.LIGHT, AppearanceMode.fromString("sepia"));
    }

    /**
     * Every mode survives being stored in the configuration and read back.
     */
    @Test
    public void toStringRoundTrips() {
        for (AppearanceMode mode : AppearanceMode.values()) {
            assertEquals(mode, AppearanceMode.fromString(mode.toString()));
        }
    }

    /**
     * The light mode leaves the JVM property unset, the other modes map to the values the macOS JVM understands.
     */
    @Test
    public void toAppleAppearanceMatchesValuesOfJvm() {
        assertNull(AppearanceMode.LIGHT.toAppleAppearance());
        assertEquals("NSAppearanceNameDarkAqua", AppearanceMode.DARK.toAppleAppearance());
        assertEquals("system", AppearanceMode.SYSTEM.toAppleAppearance());
        assertEquals("apple.awt.application.appearance", AppearanceMode.APPLE_APPEARANCE_PROPERTY);
    }

    /**
     * The preference is registered and by default it does not change the appearance for existing users.
     */
    @Test
    public void preferenceIsRegisteredWithLightAsDefault() {
        assertEquals(MuPreference.APPEARANCE_MODE, MuPreference.getByLabel(MuPreferences.APPEARANCE_MODE));
        assertEquals(AppearanceMode.LIGHT, AppearanceMode.fromString(MuPreferences.DEFAULT_APPEARANCE_MODE));
    }
}
