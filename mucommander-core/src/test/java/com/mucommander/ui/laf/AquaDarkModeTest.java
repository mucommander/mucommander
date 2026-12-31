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

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import javax.swing.SwingUtilities;
import org.testng.annotations.Test;

import com.mucommander.conf.AppearanceMode;
import com.mucommander.os.api.SystemThemeDetector;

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
        String system = AquaDarkMode.toAppleAppearance(AppearanceMode.SYSTEM);

        assertTrue(AquaDarkMode.isDark(system, () -> true));
        assertFalse(AquaDarkMode.isDark(system, () -> false));
        assertTrue(AquaDarkMode.isDark(" " + system.toUpperCase() + " ", () -> true));
    }

    @Test
    public void startupAndRuntimeSystemAppearanceUseTheRegisteredDetector() throws Exception {
        String property = AquaDarkMode.APPLE_APPEARANCE_PROPERTY;
        String previousAppearance = System.getProperty(property);
        AtomicInteger queries = new AtomicInteger();
        AquaDarkMode.setSystemThemeDetector(new SystemThemeDetector() {
            @Override
            public boolean isSupported() {
                return true;
            }

            @Override
            public boolean isDark() {
                queries.incrementAndGet();
                return true;
            }

            @Override
            public void registerListener(Consumer<Boolean> listener) {
            }
        });
        System.setProperty(property, AquaDarkMode.toAppleAppearance(AppearanceMode.SYSTEM));
        AquaDarkMode.setExplicitOverride(false);
        AquaDarkMode.setNativeAppearanceApplier(mode -> true);
        try {
            AquaDarkMode.initializeStartupAppearance();
            assertTrue(AquaDarkMode.isDarkAppearance());
            assertTrue(queries.get() == 1);

            applyAndWait(AppearanceMode.SYSTEM);
            assertTrue(AquaDarkMode.isDarkAppearance());
            assertTrue(queries.get() == 2);
        } finally {
            AquaDarkMode.setNativeAppearanceApplier(null);
            AquaDarkMode.setSystemThemeDetector(null);
            if (previousAppearance == null) {
                System.clearProperty(property);
            } else {
                System.setProperty(property, previousAppearance);
            }
            AquaDarkMode.initializeStartupAppearance(null, () -> false);
        }
    }

    @Test
    public void appearanceModesMapToTheExpectedAppearance() {
        assertNull(AquaDarkMode.toAppleAppearance(AppearanceMode.LIGHT));
        assertEquals(AquaDarkMode.toAppleAppearance(AppearanceMode.DARK), "NSAppearanceNameDarkAqua");
        assertEquals(AquaDarkMode.toAppleAppearance(AppearanceMode.SYSTEM), "system");
        assertFalse(AquaDarkMode.isDark(AquaDarkMode.toAppleAppearance(AppearanceMode.LIGHT), () -> true));
        assertTrue(AquaDarkMode.isDark(AquaDarkMode.toAppleAppearance(AppearanceMode.DARK), () -> false));
    }

    @Test
    public void knownFlatLafPairsFollowTheAppearanceAndUnknownLafsStaySelected() {
        AquaDarkMode.initializeStartupAppearance(AppearanceMode.DARK);
        assertTrue(AquaDarkMode.getLookAndFeelForCurrentAppearance("com.formdev.flatlaf.FlatLightLaf")
                .equals("com.formdev.flatlaf.FlatDarkLaf"));
        assertTrue(AquaDarkMode.getLookAndFeelForCurrentAppearance("com.formdev.flatlaf.FlatIntelliJLaf")
                .equals("com.formdev.flatlaf.FlatDarculaLaf"));
        assertTrue(AquaDarkMode.getLookAndFeelForCurrentAppearance("custom.LookAndFeel").equals("custom.LookAndFeel"));

        AquaDarkMode.initializeStartupAppearance(AppearanceMode.LIGHT);
        assertTrue(AquaDarkMode.getLookAndFeelForCurrentAppearance("com.formdev.flatlaf.FlatDarkLaf")
                .equals("com.formdev.flatlaf.FlatLightLaf"));
        assertTrue(AquaDarkMode.getLookAndFeelForCurrentAppearance("com.formdev.flatlaf.FlatDarculaLaf")
                .equals("com.formdev.flatlaf.FlatIntelliJLaf"));
    }

    @Test
    public void missingAppearancePreservesSavedLookAndFeelUntilExplicitSelection() throws Exception {
        String dark = "com.formdev.flatlaf.FlatDarkLaf";
        String darcula = "com.formdev.flatlaf.FlatDarculaLaf";
        AquaDarkMode.setExplicitOverride(false);
        AquaDarkMode.setNativeAppearanceApplier(null);
        try {
            AquaDarkMode.initializeStartupAppearance(AppearanceMode.LIGHT, false);
            assertEquals(AquaDarkMode.getLookAndFeelForCurrentAppearance(dark), dark);
            assertEquals(AquaDarkMode.getLookAndFeelForCurrentAppearance(darcula), darcula);

            applyAndWait(AppearanceMode.LIGHT);
            assertEquals(AquaDarkMode.getLookAndFeelForCurrentAppearance(dark), "com.formdev.flatlaf.FlatLightLaf");
            assertEquals(AquaDarkMode.getLookAndFeelForCurrentAppearance(darcula), "com.formdev.flatlaf.FlatIntelliJLaf");

            AquaDarkMode.initializeStartupAppearance(AppearanceMode.LIGHT, false);
            assertEquals(AquaDarkMode.getLookAndFeelForCurrentAppearance(dark), dark);
        } finally {
            AquaDarkMode.initializeStartupAppearance(null, () -> false);
        }
    }

    @Test
    public void failedAppearanceSelectionDoesNotEnableLookAndFeelMapping() throws Exception {
        String dark = "com.formdev.flatlaf.FlatDarkLaf";
        AquaDarkMode.initializeStartupAppearance(AppearanceMode.LIGHT, false);
        AquaDarkMode.setExplicitOverride(false);
        AquaDarkMode.setNativeAppearanceApplier(mode -> false);
        CountDownLatch completed = new CountDownLatch(1);
        AtomicBoolean applied = new AtomicBoolean(true);
        try {
            assertTrue(AquaDarkMode.applyAtRuntime(AppearanceMode.LIGHT, result -> {
                applied.set(result);
                completed.countDown();
            }));
            assertTrue(completed.await(5, TimeUnit.SECONDS));
            assertFalse(applied.get());
            assertEquals(AquaDarkMode.getLookAndFeelForCurrentAppearance(dark), dark);
        } finally {
            AquaDarkMode.setNativeAppearanceApplier(null);
            AquaDarkMode.initializeStartupAppearance(null, () -> false);
        }
    }

    @Test
    public void explicitSystemSelectionMapsLegacyDarkLookAndFeelWhenSystemIsLight() throws Exception {
        AquaDarkMode.initializeStartupAppearance(AppearanceMode.LIGHT, false);
        AquaDarkMode.setExplicitOverride(false);
        AquaDarkMode.setNativeAppearanceApplier(null);
        AquaDarkMode.setSystemThemeDetector(new SystemThemeDetector() {
            @Override
            public boolean isSupported() {
                return true;
            }

            @Override
            public boolean isDark() {
                return false;
            }

            @Override
            public void registerListener(Consumer<Boolean> listener) {
            }
        });
        try {
            applyAndWait(AppearanceMode.SYSTEM);
            assertEquals(AquaDarkMode.getLookAndFeelForCurrentAppearance("com.formdev.flatlaf.FlatDarkLaf"),
                    "com.formdev.flatlaf.FlatLightLaf");
        } finally {
            AquaDarkMode.setSystemThemeDetector(null);
            AquaDarkMode.initializeStartupAppearance(null, () -> false);
        }
    }

    @Test
    public void explicitApplePropertyDoesNotChangeLegacyLookAndFeel() {
        String property = AquaDarkMode.APPLE_APPEARANCE_PROPERTY;
        String previous = System.getProperty(property);
        try {
            System.setProperty(property, "NSAppearanceNameDarkAqua");
            AquaDarkMode.initializeStartupAppearance(false);
            assertTrue(AquaDarkMode.isDarkAppearance());
            assertEquals(AquaDarkMode.getLookAndFeelForCurrentAppearance("com.formdev.flatlaf.FlatLightLaf"),
                    "com.formdev.flatlaf.FlatLightLaf");
        } finally {
            if (previous == null) {
                System.clearProperty(property);
            } else {
                System.setProperty(property, previous);
            }
            AquaDarkMode.initializeStartupAppearance(null, () -> false);
        }
    }

    @Test
    public void runtimeChangeWorksWithoutNativeAppearanceApplier() throws InterruptedException {
        AquaDarkMode.setNativeAppearanceApplier(null);

        applyAndWait(AppearanceMode.DARK);
    }

    @Test
    public void explicitOverridePreventsRuntimeChanges() {
        AtomicBoolean called = new AtomicBoolean();
        AquaDarkMode.setNativeAppearanceApplier(mode -> {
            called.set(true);
            return true;
        });
        AquaDarkMode.setExplicitOverride(true);
        try {
            assertFalse(AquaDarkMode.applyAtRuntime(AppearanceMode.DARK, applied -> {}));
            assertFalse(called.get());
        } finally {
            AquaDarkMode.setExplicitOverride(false);
            AquaDarkMode.setNativeAppearanceApplier(null);
        }
    }

    @Test
    public void appearanceRefreshHookRunsOnEventThreadOnlyAfterSuccessfulChanges() throws Exception {
        AtomicInteger sequence = new AtomicInteger();
        AtomicBoolean hookOnEdt = new AtomicBoolean();
        AquaDarkMode.initializeStartupAppearance(AppearanceMode.LIGHT);
        AquaDarkMode.setExplicitOverride(false);
        AquaDarkMode.setNativeAppearanceApplier(mode -> {
            sequence.compareAndSet(0, 1);
            return true;
        });
        AquaDarkMode.setAppearanceRefreshHook(() -> {
            hookOnEdt.set(SwingUtilities.isEventDispatchThread());
            sequence.compareAndSet(1, 2);
        });
        try {
            applyAndWait(AppearanceMode.DARK);
            assertEquals(sequence.get(), 2);
            assertTrue(hookOnEdt.get());

            AquaDarkMode.setNativeAppearanceApplier(mode -> false);
            CountDownLatch completed = new CountDownLatch(1);
            assertTrue(AquaDarkMode.applyAtRuntime(AppearanceMode.LIGHT, applied -> {
                assertFalse(applied);
                completed.countDown();
            }));
            assertTrue(completed.await(5, TimeUnit.SECONDS));
            assertEquals(sequence.get(), 2);
            assertTrue(AquaDarkMode.isCommittedDarkAppearance());
        } finally {
            AquaDarkMode.setAppearanceRefreshHook(null);
            AquaDarkMode.setNativeAppearanceApplier(null);
            AquaDarkMode.initializeStartupAppearance(null, () -> false);
        }
    }

    @Test
    public void failingAppearanceRefreshHookDoesNotCancelAppearanceChange() throws Exception {
        AquaDarkMode.initializeStartupAppearance(AppearanceMode.LIGHT);
        AquaDarkMode.setExplicitOverride(false);
        AquaDarkMode.setNativeAppearanceApplier(mode -> true);
        AquaDarkMode.setAppearanceRefreshHook(() -> {
            throw new IllegalStateException("test failure");
        });
        try {
            applyAndWait(AppearanceMode.DARK);
            assertTrue(AquaDarkMode.isCommittedDarkAppearance());
        } finally {
            AquaDarkMode.setAppearanceRefreshHook(null);
            AquaDarkMode.setNativeAppearanceApplier(null);
            AquaDarkMode.initializeStartupAppearance(null, () -> false);
        }
    }

    @Test
    public void laterSelectionWinsWhenNativeChangeIsStillRunning() throws Exception {
        AquaDarkMode.initializeStartupAppearance(null, () -> false);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean staleCompletion = new AtomicBoolean();
        AquaDarkMode.setNativeAppearanceApplier(mode -> {
            if (mode == AppearanceMode.LIGHT) {
                entered.countDown();
                try {
                    if (!release.await(5, TimeUnit.SECONDS)) {
                        return false;
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
            return true;
        });
        try {
            assertTrue(AquaDarkMode.applyAtRuntime(AppearanceMode.LIGHT, applied -> staleCompletion.set(true)));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            CountDownLatch completed = new CountDownLatch(1);
            assertTrue(AquaDarkMode.applyAtRuntime(AppearanceMode.DARK, applied -> completed.countDown()));
            release.countDown();
            assertTrue(completed.await(5, TimeUnit.SECONDS));
            assertTrue(AquaDarkMode.isDarkAppearance());
            assertFalse(staleCompletion.get());
        } finally {
            release.countDown();
            AquaDarkMode.setNativeAppearanceApplier(null);
            AquaDarkMode.initializeStartupAppearance(null, () -> false);
        }
    }

    @Test
    public void lookAndFeelUsesCommittedAppearanceWhileNativeChangeIsPending() throws Exception {
        String light = "com.formdev.flatlaf.FlatLightLaf";
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch completed = new CountDownLatch(1);
        AquaDarkMode.initializeStartupAppearance(AppearanceMode.LIGHT);
        AquaDarkMode.setExplicitOverride(false);
        AquaDarkMode.setNativeAppearanceApplier(mode -> {
            entered.countDown();
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return false;
        });
        try {
            assertTrue(AquaDarkMode.applyAtRuntime(AppearanceMode.DARK, applied -> completed.countDown()));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            assertEquals(AquaDarkMode.getLookAndFeelForCurrentAppearance(light), light);
            release.countDown();
            assertTrue(completed.await(5, TimeUnit.SECONDS));
            assertEquals(AquaDarkMode.getLookAndFeelForCurrentAppearance(light), light);
        } finally {
            release.countDown();
            AquaDarkMode.setNativeAppearanceApplier(null);
            AquaDarkMode.initializeStartupAppearance(null, () -> false);
        }
    }

    @Test
    public void rejectedRestorationKeepsTheAppliedAppearance() throws Exception {
        AquaDarkMode.initializeStartupAppearance(AppearanceMode.LIGHT);
        AquaDarkMode.setExplicitOverride(false);
        AquaDarkMode.setNativeAppearanceApplier(mode -> mode == AppearanceMode.DARK);
        AtomicInteger refreshes = new AtomicInteger();
        AquaDarkMode.setAppearanceRefreshHook(refreshes::incrementAndGet);
        try {
            Consumer<Consumer<Boolean>> restore = AquaDarkMode.captureAppearance();
            applyAndWait(AppearanceMode.DARK);

            CountDownLatch completed = new CountDownLatch(1);
            AtomicBoolean failureOnEdt = new AtomicBoolean();
            restore.accept(restored -> {
                failureOnEdt.set(!restored && SwingUtilities.isEventDispatchThread());
                completed.countDown();
            });
            assertTrue(completed.await(5, TimeUnit.SECONDS));
            assertTrue(failureOnEdt.get());
            assertTrue(AquaDarkMode.isDarkAppearance());
            assertTrue(AquaDarkMode.isCommittedDarkAppearance());
            assertEquals(refreshes.get(), 1);
        } finally {
            AquaDarkMode.setAppearanceRefreshHook(null);
            AquaDarkMode.setNativeAppearanceApplier(null);
            AquaDarkMode.initializeStartupAppearance(null, () -> false);
        }
    }

    @Test
    public void successfulRestorationRunsAppearanceRefreshHook() throws Exception {
        AquaDarkMode.initializeStartupAppearance(AppearanceMode.LIGHT);
        AquaDarkMode.setExplicitOverride(false);
        AquaDarkMode.setNativeAppearanceApplier(mode -> true);
        AtomicInteger refreshes = new AtomicInteger();
        AquaDarkMode.setAppearanceRefreshHook(refreshes::incrementAndGet);
        try {
            Consumer<Consumer<Boolean>> restore = AquaDarkMode.captureAppearance();
            applyAndWait(AppearanceMode.DARK);
            CountDownLatch completed = new CountDownLatch(1);
            AtomicBoolean restored = new AtomicBoolean();
            restore.accept(result -> {
                restored.set(result);
                completed.countDown();
            });
            assertTrue(completed.await(5, TimeUnit.SECONDS));
            assertTrue(restored.get());
            assertEquals(refreshes.get(), 2);
            assertFalse(AquaDarkMode.isCommittedDarkAppearance());
        } finally {
            AquaDarkMode.setAppearanceRefreshHook(null);
            AquaDarkMode.setNativeAppearanceApplier(null);
            AquaDarkMode.initializeStartupAppearance(null, () -> false);
        }
    }

    @Test
    public void failedNativeChangeIsReportedOnEventThread() throws InterruptedException {
        CountDownLatch completed = new CountDownLatch(1);
        AtomicBoolean failureOnEdt = new AtomicBoolean();
        AquaDarkMode.setNativeAppearanceApplier(mode -> false);
        try {
            assertTrue(AquaDarkMode.applyAtRuntime(AppearanceMode.DARK, applied -> {
                failureOnEdt.set(!applied && SwingUtilities.isEventDispatchThread());
                completed.countDown();
            }));
            assertTrue(completed.await(5, TimeUnit.SECONDS));
            assertTrue(failureOnEdt.get());
        } finally {
            AquaDarkMode.setNativeAppearanceApplier(null);
        }
    }

    @Test
    public void systemChangesFollowStartupModeAndRespectFixedMode() throws Exception {
        AquaDarkMode.initializeStartupAppearance("system", () -> false);
        AquaDarkMode.setExplicitOverride(true);
        CompletableFuture<Consumer<Boolean>> listener = new CompletableFuture<>();
        AquaDarkMode.registerSystemAppearanceListener(() -> false, listener::complete);
        Consumer<Boolean> notifyChange;
        try {
            notifyChange = listener.get(5, TimeUnit.SECONDS);

            notifyChange.accept(true);
            awaitAppearance(true);
            notifyChange.accept(false);
            awaitAppearance(false);
        } finally {
            AquaDarkMode.setExplicitOverride(false);
        }

        AtomicBoolean applierOnEdt = new AtomicBoolean(true);
        AtomicInteger refreshes = new AtomicInteger();
        AquaDarkMode.setAppearanceRefreshHook(refreshes::incrementAndGet);
        AquaDarkMode.setNativeAppearanceApplier(mode -> {
            applierOnEdt.set(SwingUtilities.isEventDispatchThread());
            return true;
        });
        try {
            applyAndWait(AppearanceMode.DARK);
            assertTrue(AquaDarkMode.isDarkAppearance());
            assertFalse(applierOnEdt.get());

            notifyChange.accept(false);
            applyAndWait(AppearanceMode.DARK);
            assertTrue(AquaDarkMode.isDarkAppearance());

            applyAndWait(AppearanceMode.LIGHT);
            assertFalse(AquaDarkMode.isDarkAppearance());

            AquaDarkMode.initializeStartupAppearance("system", () -> false);
            notifyChange.accept(true);
            CountDownLatch systemApplied = new CountDownLatch(1);
            AquaDarkMode.runAfterPendingAppearanceChanges(() -> SwingUtilities.invokeLater(systemApplied::countDown));
            assertTrue(systemApplied.await(5, TimeUnit.SECONDS));
            assertTrue(AquaDarkMode.isCommittedDarkAppearance());
            assertEquals(refreshes.get(), 4);

            AquaDarkMode.setNativeAppearanceApplier(mode -> false);
            notifyChange.accept(false);
            CountDownLatch rejected = new CountDownLatch(1);
            AquaDarkMode.runAfterPendingAppearanceChanges(rejected::countDown);
            assertTrue(rejected.await(5, TimeUnit.SECONDS));
            assertTrue(AquaDarkMode.isDarkAppearance());
            assertTrue(AquaDarkMode.isCommittedDarkAppearance());
            assertEquals(refreshes.get(), 4);
        } finally {
            AquaDarkMode.setAppearanceRefreshHook(null);
            AquaDarkMode.setNativeAppearanceApplier(null);
            AquaDarkMode.initializeStartupAppearance(null, () -> false);
        }
    }

    private static void applyAndWait(AppearanceMode mode) throws InterruptedException {
        CountDownLatch completed = new CountDownLatch(1);
        AtomicBoolean successOnEdt = new AtomicBoolean();
        assertTrue(AquaDarkMode.applyAtRuntime(mode, applied -> {
            successOnEdt.set(applied && SwingUtilities.isEventDispatchThread());
            completed.countDown();
        }));
        assertTrue(completed.await(5, TimeUnit.SECONDS), "appearance change did not complete");
        assertTrue(successOnEdt.get());
    }

    private static void awaitAppearance(boolean dark) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (AquaDarkMode.isDarkAppearance() != dark && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertTrue(AquaDarkMode.isDarkAppearance() == dark, "system appearance was not synchronized");
    }
}
