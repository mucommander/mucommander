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

import java.awt.AWTEvent;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.AWTEventListener;
import java.awt.event.WindowEvent;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.SwingUtilities;

import com.mucommander.commons.runtime.OsFamily;
import com.mucommander.conf.AppearanceMode;
import com.mucommander.ui.laf.AquaDarkMode;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Applies Windows dark-mode title bars to muCommander's native windows through the DWM API.
 * The system API is used only on Windows 11 build 22000 or newer; other versions keep their default title bars.
 */
final class WindowsDarkTitleBar {
    private static final Logger LOGGER = LoggerFactory.getLogger(WindowsDarkTitleBar.class);

    /** DWM attribute that enables the immersive dark title-bar appearance. */
    private static final int DWMWA_USE_IMMERSIVE_DARK_MODE = 20;

    /** First Windows build supported for the documented dark title-bar attribute. */
    private static final int WINDOWS_11_DARK_MODE_MIN_BUILD = 22000;

    /** Ensures the AWT window-open listener is registered only once. */
    private static final AtomicBoolean LISTENER_INSTALLED = new AtomicBoolean();

    /** Lazily loaded Java-to-native bridge for the Windows DWM API. */
    private static volatile DwmApi dwmApi;

    private WindowsDarkTitleBar() {
    }

    static boolean apply(AppearanceMode mode) {
        if (!isSupported()) {
            return true;
        }

        boolean dark = mode == AppearanceMode.SYSTEM ? AquaDarkMode.isDarkAppearance() : mode == AppearanceMode.DARK;
        boolean applied = true;
        for (Window window : Window.getWindows()) {
            if (window.isDisplayable()) {
                applied &= apply(window, dark);
            }
        }
        return applied;
    }

    static void install() {
        if (!isSupported() || !LISTENER_INSTALLED.compareAndSet(false, true)) {
            return;
        }
        AWTEventListener listener = event -> {
            if (event instanceof WindowEvent && ((WindowEvent) event).getID() == WindowEvent.WINDOW_OPENED) {
                Window window = ((WindowEvent) event).getWindow();
                if (window != null) {
                    // Wait for in-flight appearance changes so a failed change cannot leak its provisional state.
                    AquaDarkMode.runAfterPendingAppearanceChanges(
                            () -> apply(window, AquaDarkMode.isDarkAppearance()));
                }
            }
        };
        Toolkit.getDefaultToolkit().addAWTEventListener(listener, AWTEvent.WINDOW_EVENT_MASK);
        SwingUtilities.invokeLater(() -> apply(AppearanceMode.SYSTEM));
    }

    static boolean isSupportedBuild(String osVersion) {
        if (osVersion == null) {
            return false;
        }
        String[] versionParts = osVersion.split("\\.");
        if (versionParts.length < 3) {
            return false;
        }
        try {
            return Integer.parseInt(versionParts[2]) >= WINDOWS_11_DARK_MODE_MIN_BUILD;
        } catch (NumberFormatException e) {
            LOGGER.trace("Could not parse Windows build number from os.version '{}': {}",
                    osVersion, e.getMessage());
            return false;
        }
    }

    private static boolean isSupported() {
        return OsFamily.WINDOWS.isCurrent() && isSupportedBuild(System.getProperty("os.version"));
    }

    private static boolean apply(Window window, boolean dark) {
        if (!window.isDisplayable()) {
            return true;
        }
        try {
            Pointer hwnd = Native.getWindowPointer(window);
            return apply(hwnd, dark);
        } catch (RuntimeException | LinkageError e) {
            LOGGER.warn("Could not update the native title bar for window '{}'", window.getName(), e);
            return false;
        }
    }

    static boolean apply(Pointer hwnd, boolean dark) {
        try {
            DwmApi api = dwmApi;
            if (api == null) {
                api = Native.load("dwmapi", DwmApi.class, W32APIOptions.DEFAULT_OPTIONS);
                dwmApi = api;
            }
            int value = dark ? 1 : 0;
            int result = api.DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE,
                    new IntByReference(value), Integer.BYTES);
            if (result != 0) {
                LOGGER.warn("DwmSetWindowAttribute failed with HRESULT 0x{}", Integer.toHexString(result));
                return false;
            }
            return true;
        } catch (RuntimeException | LinkageError e) {
            LOGGER.warn("Could not update a native Windows title bar", e);
            return false;
        }
    }

    static void setDwmApiForTests(DwmApi api) {
        dwmApi = api;
    }

    /** JNA mapping of the native DWM functions used to update a window's title bar. */
    interface DwmApi extends StdCallLibrary {
        /**
         * Sets a DWM attribute on a native window.
         *
         * @param window native window handle
         * @param attribute DWM attribute identifier
         * @param value attribute value
         * @param size size of the attribute value in bytes
         * @return HRESULT result code; zero indicates success
         */
        int DwmSetWindowAttribute(Pointer window, int attribute, IntByReference value, int size);
    }
}
