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

import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;

import org.testng.annotations.Test;

import com.mucommander.conf.AppearanceMode;

/**
 * Tests the decision whether the application appearance is dark, which does not depend on the Look and Feel nor on
 * the operating system.
 */
public class AquaDarkModeTest {

    @Test
    public void undefinedAppearanceIsLight() {
        assertFalse(AquaDarkMode.isDark(null, () -> true));
    }

    @Test
    public void explicitAppearancesDoNotAskTheOperatingSystem() {
        AtomicInteger queries = new AtomicInteger();

        assertTrue(AquaDarkMode.isDark("NSAppearanceNameDarkAqua", () -> {
            queries.incrementAndGet();
            return false;
        }));
        assertFalse(AquaDarkMode.isDark("NSAppearanceNameAqua", () -> {
            queries.incrementAndGet();
            return true;
        }));

        assertTrue(queries.get() == 0, "the operating system must be queried only for the system appearance");
    }

    @Test
    public void darkVariantsAreDark() {
        assertTrue(AquaDarkMode.isDark("NSAppearanceNameVibrantDark", () -> false));
        assertTrue(AquaDarkMode.isDark(" nsappearancenamedarkaqua ", () -> false));
    }

    @Test
    public void unknownAppearanceIsLight() {
        assertFalse(AquaDarkMode.isDark("", () -> true));
        assertFalse(AquaDarkMode.isDark("something else", () -> true));
    }

    @Test
    public void systemAppearanceFollowsTheOperatingSystem() {
        String system = AppearanceMode.SYSTEM.toAppleAppearance();

        assertTrue(AquaDarkMode.isDark(system, () -> true));
        assertFalse(AquaDarkMode.isDark(system, () -> false));
        assertTrue(AquaDarkMode.isDark(" " + system.toUpperCase() + " ", () -> true));
    }

    @Test
    public void appearanceModesMapToTheExpectedAppearance() {
        assertFalse(AquaDarkMode.isDark(AppearanceMode.LIGHT.toAppleAppearance(), () -> true));
        assertTrue(AquaDarkMode.isDark(AppearanceMode.DARK.toAppleAppearance(), () -> false));
    }

    @Test
    public void runtimeChangeIsRefusedWithoutNativeSupport() {
        AquaDarkMode.setNativeAppearanceApplier(null);

        assertFalse(AquaDarkMode.applyAtRuntime(AppearanceMode.DARK));
    }
}
