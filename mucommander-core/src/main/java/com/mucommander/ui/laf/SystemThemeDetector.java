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

import java.util.function.Consumer;

/**
 * Provides system theme state and change notifications to the appearance integration.
 * The current implementation is scoped to macOS. If appearance support is extended
 * to Windows or Linux, prefer one shared jSystemThemeDetector-backed provider: the
 * library selects the platform implementation itself.
 */
public interface SystemThemeDetector {
    boolean isSupported();

    boolean isDark();

    void registerListener(Consumer<Boolean> listener);
}
