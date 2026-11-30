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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import javax.swing.UIManager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mucommander.conf.AppearanceMode;

/**
 * Workarounds for the built-in macOS Aqua Look and Feel when the application runs with a dark appearance
 * (see {@link AppearanceMode}).
 *
 * <p>In a dark appearance the native Aqua painters of the Java Look and Feel paint some components black, regardless
 * of the colors they are given. The workarounds are applied only when the built-in Aqua Look and Feel is active
 * <em>and</em> the application is effectively dark, so that the light appearance (the default) keeps the native Aqua
 * look and other Look and Feels are left untouched.</p>
 *
 * @see #isActive()
 * @see #install()
 */
public final class AquaDarkMode {

    private static final Logger LOGGER = LoggerFactory.getLogger(AquaDarkMode.class);

    /** Class name prefix shared by the Look and Feel classes bundled with the JDK on macOS. */
    private static final String AQUA_PACKAGE_PREFIX = "com.apple.laf";

    /** Key under which Swing looks up the UI delegate of {@link javax.swing.JSplitPane}. */
    private static final String SPLIT_PANE_UI_KEY = "SplitPaneUI";

    /** UI delegate that paints the split pane divider without the native Aqua painter. */
    private static final String BASIC_SPLIT_PANE_UI = "javax.swing.plaf.basic.BasicSplitPaneUI";

    /** Maximum time to wait for the <code>defaults</code> command that reads the system appearance. */
    private static final long OS_APPEARANCE_TIMEOUT_SECONDS = 2;

    private AquaDarkMode() {
    }

    /**
     * Returns whether the current Look and Feel is the built-in macOS Aqua one. Third-party Look and Feels (for
     * instance VAqua or FlatLaf) are not considered Aqua, as they handle the dark appearance on their own.
     *
     * @return <code>true</code> if the current Look and Feel comes from the <code>com.apple.laf</code> package
     */
    public static boolean isAquaLookAndFeel() {
        return UIManager.getLookAndFeel().getClass().getName().startsWith(AQUA_PACKAGE_PREFIX);
    }

    /**
     * Returns whether the Aqua dark-mode workarounds are needed right now: the current Look and Feel is the built-in
     * Aqua one and the application is running with a dark appearance.
     *
     * @return <code>true</code> if the workarounds should be applied
     */
    public static boolean isActive() {
        return isAquaLookAndFeel() && EffectiveAppearance.DARK;
    }

    /**
     * Installs (or removes) the workarounds that are applied through {@link UIManager}. It has to be called
     * after each change of the Look and Feel and before the components are updated, as values set through
     * {@link UIManager#put(Object, Object)} outlive a Look and Feel change and would otherwise leak into
     * other Look and Feels.
     *
     * <p>When active, the split panes use the basic UI delegate, whose divider is painted by Java rather than by the
     * native Aqua painter.</p>
     */
    public static void install() {
        UIManager.put(SPLIT_PANE_UI_KEY, isActive() ? BASIC_SPLIT_PANE_UI : null);
    }

    /**
     * Tells whether the given value of the <code>apple.awt.application.appearance</code> system property results in
     * a dark application appearance.
     *
     * @param appleAppearance value of the system property, <code>null</code> if it is not defined (which means a
     *                        light appearance)
     * @param osIsDark        tells whether the operating system is currently in dark mode; consulted only when the
     *                        appearance follows the system
     * @return <code>true</code> if the application appearance is dark
     */
    static boolean isDark(String appleAppearance, BooleanSupplier osIsDark) {
        if (appleAppearance == null) {
            return false;
        }

        String appearance = appleAppearance.trim();
        if (appearance.equalsIgnoreCase(AppearanceMode.SYSTEM.toAppleAppearance())) {
            return osIsDark.getAsBoolean();
        }

        // NSAppearanceNameDarkAqua, NSAppearanceNameVibrantDark, ...; NSAppearanceNameAqua and unknown values are light
        return appearance.toLowerCase(Locale.ROOT).contains("dark");
    }

    /**
     * Tells whether the operating system is currently in dark mode, by reading the <code>AppleInterfaceStyle</code>
     * global default, which is <code>Dark</code> in dark mode and not defined in light mode.
     *
     * @return <code>true</code> if the operating system is in dark mode; <code>false</code> in light mode or if it
     * could not be determined
     */
    private static boolean osIsDark() {
        Process process = null;
        try {
            process = new ProcessBuilder("/usr/bin/defaults", "read", "-g", "AppleInterfaceStyle")
                    .redirectErrorStream(true)
                    .start();
            if (!process.waitFor(OS_APPEARANCE_TIMEOUT_SECONDS, TimeUnit.SECONDS) || process.exitValue() != 0) {
                return false;
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line = reader.readLine();
                return line != null && "dark".equalsIgnoreCase(line.trim());
            }
        } catch (IOException e) {
            LOGGER.debug("Could not read the system appearance", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (process != null) {
                process.destroyForcibly();
            }
        }
        return false;
    }

    /**
     * Holds the appearance the application was started with. It cannot change while the application is running, as
     * the Java runtime reads the <code>apple.awt.application.appearance</code> system property only once, when AWT
     * is initialized. Resolved lazily so that the system is queried only when it matters.
     */
    private static final class EffectiveAppearance {
        static final boolean DARK = resolve();

        private static boolean resolve() {
            boolean dark = isDark(System.getProperty(AppearanceMode.APPLE_APPEARANCE_PROPERTY), AquaDarkMode::osIsDark);
            LOGGER.debug("Effective application appearance is {}", dark ? "dark" : "light");
            return dark;
        }
    }
}
