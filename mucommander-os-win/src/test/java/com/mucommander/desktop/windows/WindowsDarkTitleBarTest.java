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

package com.mucommander.desktop.windows;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;

class WindowsDarkTitleBarTest {
    @AfterEach
    void resetDwmApi() {
        WindowsDarkTitleBar.setDwmApiForTests(null);
    }

    @Test
    void requiresWindows11Build22000() {
        assertFalse(WindowsDarkTitleBar.isSupportedBuild("10.0.19045"));
        assertFalse(WindowsDarkTitleBar.isSupportedBuild("10.0"));
        assertFalse(WindowsDarkTitleBar.isSupportedBuild("unknown"));
        assertTrue(WindowsDarkTitleBar.isSupportedBuild("10.0.22000"));
        assertTrue(WindowsDarkTitleBar.isSupportedBuild("10.0.26100.1"));
    }

    @Test
    void setsDocumentedDwmAttribute() {
        AtomicBoolean called = new AtomicBoolean();
        WindowsDarkTitleBar.setDwmApiForTests((window, attribute, value, size) -> {
            called.set(true);
            assertEquals(20, attribute);
            assertEquals(1, value.getValue());
            assertEquals(Integer.BYTES, size);
            return 0;
        });

        assertTrue(WindowsDarkTitleBar.apply(new Pointer(1), true));
        assertTrue(called.get());
    }

    @Test
    void reportsDwmFailure() {
        WindowsDarkTitleBar.setDwmApiForTests((window, attribute, value, size) -> 0x80070005);

        assertFalse(WindowsDarkTitleBar.apply(new Pointer(1), false));
    }
}
