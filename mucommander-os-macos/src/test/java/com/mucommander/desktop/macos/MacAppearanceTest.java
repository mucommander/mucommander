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

package com.mucommander.desktop.macos;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.util.ServiceLoader;

import org.testng.SkipException;
import org.testng.annotations.Test;

import com.mucommander.commons.runtime.OsFamily;
import com.mucommander.commons.runtime.OsVersion;
import com.mucommander.conf.AppearanceMode;
import com.mucommander.ui.laf.SystemThemeDetector;
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;

public class MacAppearanceTest {
    public interface ObjC extends Library {
        Pointer objc_getClass(String name);
        Pointer sel_registerName(String name);
        Pointer objc_msgSend(Pointer receiver, Pointer selector);
    }

    @Test
    public void registersSystemThemeDetectorService() {
        assertTrue(ServiceLoader.load(SystemThemeDetector.class).stream()
                .anyMatch(provider -> provider.type() == MacSystemThemeDetector.class));
    }

    @Test(timeOut = 10000)
    public void changesNativeApplicationAppearance() {
        if (!OsFamily.MAC_OS.isCurrent() || OsVersion.MAC_OS_10_14.isCurrentLower()
                || GraphicsEnvironment.isHeadless()) {
            throw new SkipException("Requires a graphical macOS 10.14 or newer");
        }

        Toolkit.getDefaultToolkit();
        try {
            assertTrue(MacAppearance.apply(AppearanceMode.DARK));
            assertEquals(appearanceName(), "NSAppearanceNameDarkAqua");
            assertTrue(MacAppearance.apply(AppearanceMode.LIGHT));
            assertEquals(appearanceName(), "NSAppearanceNameAqua");
            assertTrue(MacAppearance.apply(AppearanceMode.SYSTEM));
        } finally {
            MacAppearance.apply(AppearanceMode.SYSTEM);
        }
    }

    private static String appearanceName() {
        ObjC objc = Native.load("objc", ObjC.class);
        Pointer app = objc.objc_msgSend(objc.objc_getClass("NSApplication"), objc.sel_registerName("sharedApplication"));
        Pointer appearance = objc.objc_msgSend(app, objc.sel_registerName("appearance"));
        Pointer name = objc.objc_msgSend(appearance, objc.sel_registerName("name"));
        return objc.objc_msgSend(name, objc.sel_registerName("UTF8String")).getString(0);
    }
}
