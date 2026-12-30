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

import java.util.Locale;
import java.util.ServiceLoader;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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
import com.mucommander.os.api.SystemThemeDetector;
import com.mucommander.ui.main.WindowManager;

/**
 * Coordinates application appearance changes and provides workarounds for the built-in macOS Aqua Look and Feel.
 *
 * <p>In a dark appearance the native Aqua painters of the Java Look and Feel paint some components black, regardless
 * of the colors they are given. The workarounds are applied only when the built-in Aqua Look and Feel is active
 * <em>and</em> the application is effectively dark, so that the light appearance (the default) keeps the native Aqua
 * look and other Look and Feels are left untouched. System theme detection is shared across supported platforms;
 * native window decorations remain the responsibility of each platform integration.</p>
 *
 * @see #isActive()
 * @see #install()
 */
public final class AquaDarkMode {

    private static final Logger LOGGER = LoggerFactory.getLogger(AquaDarkMode.class);

    /** JVM property used to select the macOS application appearance before AWT starts. */
    public static final String APPLE_APPEARANCE_PROPERTY = "apple.awt.application.appearance";
    private static final String APPLE_SYSTEM_APPEARANCE = "system";
    private static final String APPLE_DARK_APPEARANCE = "NSAppearanceNameDarkAqua";

    /** Class name prefix shared by the Look and Feel classes bundled with the JDK on macOS. */
    private static final String AQUA_PACKAGE_PREFIX = "com.apple.laf";

    /** Key under which Swing looks up the UI delegate of {@link javax.swing.JSplitPane}. */
    private static final String SPLIT_PANE_UI_KEY = "SplitPaneUI";

    /** UI delegate that paints the split pane divider without the native Aqua painter. */
    private static final String BASIC_SPLIT_PANE_UI = "javax.swing.plaf.basic.BasicSplitPaneUI";

    /** Changes the appearance of the whole application natively; registered by the macOS module. */
    private static volatile Predicate<AppearanceMode> nativeApplier;

    /** Platform-specific work to perform on the event dispatch thread before refreshing the UI. */
    private static volatile Runnable appearanceRefreshHook;

    private static volatile SystemThemeDetector systemThemeDetector;

    private static volatile boolean runtimeDark;
    private static volatile boolean committedDark;
    private static volatile boolean followsSystem;
    private static volatile boolean mapLookAndFeel;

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
     * Maps a preference to the macOS JVM appearance property value.
     *
     * @param mode the selected appearance
     * @return the property value, or {@code null} for the JVM's default light appearance
     */
    public static String toAppleAppearance(AppearanceMode mode) {
        switch (mode) {
            case DARK:
                return APPLE_DARK_APPEARANCE;
            case SYSTEM:
                return APPLE_SYSTEM_APPEARANCE;
            case LIGHT:
                return null;
            default:
                throw new IllegalArgumentException("Unknown appearance mode: " + mode);
        }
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
        initializeStartupAppearance(true);
    }

    /**
     * Initializes macOS appearance and enables Look and Feel mapping only for a saved appearance selection.
     *
     * @param appearanceSelected whether an appearance preference was explicitly saved
     */
    public static void initializeStartupAppearance(boolean appearanceSelected) {
        initializeStartupAppearance(System.getProperty(APPLE_APPEARANCE_PROPERTY), AquaDarkMode::osIsDark);
        mapLookAndFeel = appearanceSelected;
    }

    /**
     * Initializes the appearance on platforms that do not use the macOS JVM appearance property.
     */
    public static void initializeStartupAppearance(AppearanceMode mode) {
        initializeStartupAppearance(mode, true);
    }

    /**
     * Initializes appearance and enables Look and Feel mapping only for a saved appearance selection.
     *
     * @param mode the startup appearance
     * @param appearanceSelected whether an appearance preference was explicitly saved
     */
    public static void initializeStartupAppearance(AppearanceMode mode, boolean appearanceSelected) {
        followsSystem = mode == AppearanceMode.SYSTEM;
        runtimeDark = mode == AppearanceMode.DARK || (followsSystem && osIsDark());
        committedDark = runtimeDark;
        mapLookAndFeel = appearanceSelected;
    }

    static void initializeStartupAppearance(String appearance, BooleanSupplier osIsDark) {
        followsSystem = isSystemAppearance(appearance);
        runtimeDark = isDark(appearance, osIsDark);
        committedDark = runtimeDark;
        mapLookAndFeel = true;
    }

    /**
     * Registers an optional platform-specific native appearance applier.
     *
     * @param applier applies the given appearance and tells whether it could do so
     */
    public static void setNativeAppearanceApplier(Predicate<AppearanceMode> applier) {
        nativeApplier = applier;
    }

    /**
     * Registers optional platform-specific work to run after an appearance change and before the UI is refreshed.
     *
     * @param hook work to run on the Swing event dispatch thread, or {@code null} to remove it
     */
    public static void setAppearanceRefreshHook(Runnable hook) {
        appearanceRefreshHook = hook;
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

        long sequence = changeSequence.incrementAndGet();
        APPEARANCE_EXECUTOR.execute(() -> {
            if (sequence != changeSequence.get()) {
                return;
            }
            boolean previousFollowsSystem = followsSystem;
            boolean previousRuntimeDark = runtimeDark;
            followsSystem = mode == AppearanceMode.SYSTEM;
            runtimeDark = mode == AppearanceMode.DARK || (followsSystem && osIsDark());
            boolean applied;
            try {
                applied = applier == null || applier.test(mode);
            } catch (RuntimeException | LinkageError e) {
                LOGGER.warn("Could not change the application appearance", e);
                applied = false;
            }
            if (applied) {
                committedDark = runtimeDark;
                mapLookAndFeel = true;
                refreshOnEventThread();
            } else {
                followsSystem = previousFollowsSystem;
                runtimeDark = previousRuntimeDark;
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
     * Captures the current appearance, so that later runtime changes can be reverted.
     *
     * @return a task that drops pending changes, restores the captured appearance and reports whether restoration
     * succeeded to the given callback on the Swing event dispatch thread
     */
    public static Consumer<Consumer<Boolean>> captureAppearance() {
        AppearanceMode mode = followsSystem ? AppearanceMode.SYSTEM
                : committedDark ? AppearanceMode.DARK : AppearanceMode.LIGHT;
        boolean mapped = mapLookAndFeel;
        return afterRestore -> {
            changeSequence.incrementAndGet();
            APPEARANCE_EXECUTOR.execute(() -> {
                boolean previousFollowsSystem = followsSystem;
                boolean previousRuntimeDark = runtimeDark;
                followsSystem = mode == AppearanceMode.SYSTEM;
                runtimeDark = mode == AppearanceMode.DARK || (followsSystem && osIsDark());
                boolean restored = applyNativeAppearance(mode);
                if (restored) {
                    committedDark = runtimeDark;
                    mapLookAndFeel = mapped;
                    refreshOnEventThread();
                } else {
                    LOGGER.warn("Could not restore the application appearance");
                    followsSystem = previousFollowsSystem;
                    runtimeDark = previousRuntimeDark;
                }
                SwingUtilities.invokeLater(() -> afterRestore.accept(restored));
            });
        };
    }

    /**
     * Runs a task after every appearance change queued so far has been committed or rolled back. Tasks run on the
     * same thread as appearance changes, so {@link #isDarkAppearance()} never reports a provisional value to them.
     *
     * @param task the task to run
     */
    public static void runAfterPendingAppearanceChanges(Runnable task) {
        APPEARANCE_EXECUTOR.execute(() -> {
            try {
                task.run();
            } catch (RuntimeException | LinkageError e) {
                LOGGER.warn("Could not apply the committed appearance", e);
            }
        });
    }

    /**
     * Registers the system appearance listener and synchronizes the startup state.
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

    /**
     * Registers the shared system theme provider when the current platform is supported.
     */
    public static void registerSystemAppearanceListener() {
        SystemThemeDetector detector = getSystemThemeDetector();
        try {
            if (detector == null || !detector.isSupported()) {
                LOGGER.warn("System appearance monitoring is not supported");
                return;
            }
        } catch (RuntimeException | LinkageError e) {
            LOGGER.warn("Could not initialize system appearance monitoring", e);
            return;
        }
        registerSystemAppearanceListener(detector::isDark, detector::registerListener);
    }

    /**
     * Returns whether the system appearance selector should be available on this platform.
     */
    public static boolean isSystemAppearanceSupported() {
        try {
            SystemThemeDetector detector = getSystemThemeDetector();
            return detector != null && detector.isSupported();
        } catch (RuntimeException | LinkageError e) {
            LOGGER.warn("Could not initialize system appearance monitoring", e);
            return false;
        }
    }

    private static void systemAppearanceChanged(boolean dark) {
        if (followsSystem && runtimeDark != dark) {
            runtimeDark = dark;
            if (applyNativeAppearance(AppearanceMode.SYSTEM)) {
                committedDark = runtimeDark;
                refreshOnEventThread();
            } else {
                runtimeDark = !dark;
            }
        }
    }

    private static boolean applyNativeAppearance(AppearanceMode mode) {
        Predicate<AppearanceMode> applier = nativeApplier;
        try {
            return applier == null || applier.test(mode);
        } catch (RuntimeException | LinkageError e) {
            LOGGER.warn("Could not update native window appearance", e);
            return false;
        }
    }

    private static void refreshOnEventThread() {
        SwingUtilities.invokeLater(() -> {
            Runnable hook = appearanceRefreshHook;
            if (hook != null) {
                try {
                    hook.run();
                } catch (RuntimeException | LinkageError e) {
                    LOGGER.warn("Could not prepare the UI for the appearance change", e);
                }
            }
            install();
            if (java.awt.Window.getWindows().length > 0) {
                WindowManager.applySystemAppearance();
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
        return isAquaLookAndFeel() && committedDark;
    }

    public static boolean isDarkAppearance() {
        return runtimeDark;
    }

    /**
     * Returns the last successfully applied appearance, excluding changes still being applied.
     */
    public static boolean isCommittedDarkAppearance() {
        return committedDark;
    }

    /**
     * Returns the built-in FlatLaf light/dark counterpart for the current appearance.
     * Other Look and Feels are kept unchanged.
     */
    public static String getLookAndFeelForCurrentAppearance(String lookAndFeelClass) {
        if (lookAndFeelClass == null || !mapLookAndFeel) {
            return lookAndFeelClass;
        }
        return LookAndFeelFamilies.forAppearance(lookAndFeelClass, committedDark);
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
        return appearance != null && appearance.trim().equalsIgnoreCase(APPLE_SYSTEM_APPEARANCE);
    }

    /**
     * Tells whether the operating system is currently in dark mode, using the detector supplied by the active OS
     * module.
     *
     * @return <code>true</code> if the operating system is in dark mode; <code>false</code> in light mode or if it
     * could not be determined
     */
    private static boolean osIsDark() {
        try {
            SystemThemeDetector detector = getSystemThemeDetector();
            if (detector == null || !detector.isSupported()) {
                LOGGER.warn("System appearance detection is not supported");
                return false;
            }
            return detector.isDark();
        } catch (RuntimeException | LinkageError e) {
            LOGGER.warn("Could not read the system appearance", e);
        }
        return false;
    }

    private static SystemThemeDetector getSystemThemeDetector() {
        SystemThemeDetector detector = systemThemeDetector;
        if (detector == null) {
            synchronized (AquaDarkMode.class) {
                detector = systemThemeDetector;
                if (detector == null) {
                    detector = ServiceLoader.load(SystemThemeDetector.class).findFirst().orElse(null);
                    systemThemeDetector = detector;
                }
            }
        }
        return detector;
    }

    static void setSystemThemeDetector(SystemThemeDetector detector) {
        systemThemeDetector = detector;
    }

}
