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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mucommander.conf.AppearanceMode;
import com.mucommander.ui.main.WindowManager;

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

    /** Changes the appearance of the whole application natively; registered by the macOS module. */
    private static volatile Predicate<AppearanceMode> nativeApplier;

    private static volatile boolean runtimeDark;
    private static volatile boolean followsSystem;

    private static volatile boolean explicitOverride;

    private static final AtomicLong changeSequence = new AtomicLong();
    private static final AtomicBoolean listenerRegistered = new AtomicBoolean();
    private static final ExecutorService APPEARANCE_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Appearance-Updates");
        thread.setDaemon(true);
        return thread;
    });

    private AquaDarkMode() {
    }

    /**
     * Records whether the JVM appearance was explicitly configured before the preferences were applied.
     *
     * @param overridden whether an explicit system property takes precedence over the preference
     */
    public static void setExplicitOverride(boolean overridden) {
        explicitOverride = overridden;
    }

    /**
     * @return whether the JVM appearance was explicitly configured
     */
    public static boolean hasExplicitOverride() {
        return explicitOverride;
    }

    /**
     * Resolves the startup appearance after the property is set but before AWT is initialized.
     * This method must not be called on the Swing event dispatch thread.
     */
    public static void initializeStartupAppearance() {
        initializeStartupAppearance(System.getProperty(AppearanceMode.APPLE_APPEARANCE_PROPERTY), AquaDarkMode::osIsDark);
    }

    static void initializeStartupAppearance(String appearance, BooleanSupplier osIsDark) {
        followsSystem = isSystemAppearance(appearance);
        runtimeDark = isDark(appearance, osIsDark);
    }

    /**
     * Registers the function that changes the appearance of the application while it is running. It is provided by the
     * macOS module, which is the one that can talk to the native toolkit.
     *
     * @param applier applies the given appearance and tells whether it could do so
     */
    public static void setNativeAppearanceApplier(Predicate<AppearanceMode> applier) {
        nativeApplier = applier;
    }

    /**
     * Queues an appearance change without blocking the Swing event dispatch thread.
     *
     * @param mode the appearance to apply
     * @param completion receives the result on the Swing event dispatch thread
     * @return <code>false</code> if the request cannot be queued
     */
    public static boolean applyAtRuntime(AppearanceMode mode, Consumer<Boolean> completion) {
        if (explicitOverride) {
            return false;
        }
        Predicate<AppearanceMode> applier = nativeApplier;
        if (applier == null) {
            return false;
        }

        long sequence = changeSequence.incrementAndGet();
        APPEARANCE_EXECUTOR.execute(() -> {
            if (sequence != changeSequence.get()) {
                return;
            }
            boolean applied;
            try {
                applied = applier.test(mode);
            } catch (RuntimeException | LinkageError e) {
                LOGGER.warn("Could not change the application appearance", e);
                applied = false;
            }
            if (applied) {
                followsSystem = mode == AppearanceMode.SYSTEM;
                runtimeDark = mode == AppearanceMode.DARK || (followsSystem && osIsDark());
                refreshOnEventThread();
            }
            boolean result = applied;
            SwingUtilities.invokeLater(() -> {
                if (sequence == changeSequence.get()) {
                    completion.accept(result);
                }
            });
        });
        return true;
    }

    /**
     * Registers the macOS system appearance listener and synchronizes the startup state.
     *
     * @param isDark reads the current system appearance
     * @param registerListener registers a listener for changes
     */
    public static void registerSystemAppearanceListener(BooleanSupplier isDark,
            Consumer<Consumer<Boolean>> registerListener) {
        if (!listenerRegistered.compareAndSet(false, true)) {
            return;
        }
        APPEARANCE_EXECUTOR.execute(() -> {
            try {
                registerListener.accept(dark -> APPEARANCE_EXECUTOR.execute(() -> systemAppearanceChanged(dark)));
            } catch (RuntimeException | LinkageError e) {
                listenerRegistered.set(false);
                LOGGER.warn("Could not monitor the system appearance", e);
                return;
            }
            try {
                systemAppearanceChanged(isDark.getAsBoolean());
            } catch (RuntimeException | LinkageError e) {
                LOGGER.warn("Could not read the system appearance", e);
            }
        });
    }

    private static void systemAppearanceChanged(boolean dark) {
        if (followsSystem && runtimeDark != dark) {
            runtimeDark = dark;
            refreshOnEventThread();
        }
    }

    private static void refreshOnEventThread() {
        SwingUtilities.invokeLater(() -> {
            install();
            if (java.awt.Window.getWindows().length > 0) {
                WindowManager.refreshWindowsUI();
            }
        });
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
        return isAquaLookAndFeel() && isDarkAppearance();
    }

    static boolean isDarkAppearance() {
        return runtimeDark;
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
        if (isSystemAppearance(appearance)) {
            return osIsDark.getAsBoolean();
        }

        // NSAppearanceNameDarkAqua, NSAppearanceNameVibrantDark, ...; NSAppearanceNameAqua and unknown values are light
        return appearance.toLowerCase(Locale.ROOT).contains("dark");
    }

    private static boolean isSystemAppearance(String appearance) {
        return appearance != null && appearance.trim().equalsIgnoreCase(AppearanceMode.SYSTEM.toAppleAppearance());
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
            if (!process.waitFor(OS_APPEARANCE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                LOGGER.warn("Timed out while reading the system appearance");
                return false;
            }
            if (process.exitValue() != 0) {
                return false;
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line = reader.readLine();
                return line != null && "dark".equalsIgnoreCase(line.trim());
            }
        } catch (IOException e) {
            LOGGER.warn("Could not read the system appearance", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (process != null) {
                process.destroyForcibly();
            }
        }
        return false;
    }

}
