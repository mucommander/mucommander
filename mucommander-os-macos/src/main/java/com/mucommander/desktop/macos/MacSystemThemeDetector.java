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

package com.mucommander.desktop.macos;

import java.util.function.Consumer;

import com.jthemedetecor.OsThemeDetector;
import com.mucommander.commons.runtime.OsFamily;
import com.mucommander.commons.runtime.OsVersion;
import com.mucommander.ui.laf.SystemThemeDetector;

/**
 * Exposes jSystemThemeDetector to the core from the macOS module without adding its
 * dependency to core. The library already selects its platform-specific implementation.
 */
public class MacSystemThemeDetector implements SystemThemeDetector {
    @Override
    public boolean isSupported() {
        return OsFamily.MAC_OS.isCurrent()
                && OsVersion.MAC_OS_10_14.isCurrentOrHigher()
                && OsThemeDetector.isSupported();
    }

    @Override
    public boolean isDark() {
        return OsThemeDetector.getDetector().isDark();
    }

    @Override
    public void registerListener(Consumer<Boolean> listener) {
        OsThemeDetector.getDetector().registerListener(listener);
    }
}
