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

package com.mucommander.ui.theme;

import static org.testng.Assert.*;

import java.awt.Color;
import java.awt.Font;
import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mucommander.ui.theme.Theme.ThemeType;
import com.mucommander.ui.theme.UIScaling;

/**
 * Regression test for the FileTable font catch-up race.
 * <p>
 * A font change that fires between the catch-up's fetch and its application (FileTable.java:246-247 in the
 * pre-fix version) would let the catch-up overwrite the newer font with the stale one.
 * The current fix orders registration, fetch and application atomically with event delivery
 * via {@link ThemeManager#addCurrentThemeListenerAndApplyFont}.
 * </p>
 */
public class ThemeManagerFontCatchUpOrderingTest {

    private Theme originalTheme;
    private Font originalFont;
    private boolean originalWasUserThemeModified;
    private ThemeListener strongListener;

    @BeforeMethod
    public void setUp() throws Exception {
        // Ensure we have a current theme; load if necessary
        if (ThemeManager.getCurrentTheme() == null) {
            ThemeManager.loadCurrentTheme();
        }
        originalTheme = ThemeManager.getCurrentTheme();
        // setCurrentFont marks the user theme as modified; preserve the flag so the test does not
        // make a later save write the restored theme
        originalWasUserThemeModified = getWasUserThemeModifiedForTest();

        // Switch to a dedicated USER_THEME for the test so setCurrentFont is allowed
        Theme testTheme = new Theme(new ThemeListener() {
            public void fontChanged(FontChangedEvent e) {}
            public void colorChanged(ColorChangedEvent e) {}
        }, ThemeType.USER_THEME, "test-catchup-theme");
        // Copy current fonts into test theme to keep defaults, then install it
        // Use reflection to set private static currentTheme (setCurrentTheme would trigger events, we want silent install)
        setCurrentThemeForTest(testTheme);

        // Disable display scaling for deterministic font equality (scaled == raw)
        UIScaling.setSystemScalingForTesting(false);

        // Save original font for restoration
        originalFont = ThemeManager.getCurrentTheme().getFont(Theme.FILE_TABLE_FONT);
    }

    @AfterMethod(alwaysRun = true)
    public void tearDown() throws Exception {
        UIScaling.setSystemScalingForTesting(null);
        if (originalTheme != null) {
            setCurrentThemeForTest(originalTheme);
        }
        setWasUserThemeModifiedForTest(originalWasUserThemeModified);
    }

    private static void setCurrentThemeForTest(Theme theme) throws Exception {
        Field f = ThemeManager.class.getDeclaredField("currentTheme");
        f.setAccessible(true);
        f.set(null, theme);
    }

    private static boolean getWasUserThemeModifiedForTest() throws Exception {
        Field f = ThemeManager.class.getDeclaredField("wasUserThemeModified");
        f.setAccessible(true);
        return f.getBoolean(null);
    }

    private static void setWasUserThemeModifiedForTest(boolean value) throws Exception {
        Field f = ThemeManager.class.getDeclaredField("wasUserThemeModified");
        f.setAccessible(true);
        f.setBoolean(null, value);
    }

    /**
     * The fixed path: registration + fetch + application are executed while holding the same locks as
     * event delivery, so a concurrent font event cannot be interleaved between fetch and apply.
     * Result must be the newer font, not the stale catch-up.
     */
    @Test
    public void catchUpAppliedAtomicallyDoesNotOverwriteNewerFont() throws Exception {
        Font oldFont = new Font("Dialog", Font.PLAIN, 11);
        Font newFont = new Font("Dialog", Font.PLAIN, 22);

        ThemeManager.setCurrentFont(Theme.FILE_TABLE_FONT, oldFont);
        Font oldScaled = ThemeManager.getCurrentFont(Theme.FILE_TABLE_FONT);

        AtomicReference<Font> appliedByCatchUp = new AtomicReference<>();
        AtomicReference<Font> lastListenerFont = new AtomicReference<>();
        AtomicBoolean applierHeldListeners = new AtomicBoolean(true);
        AtomicBoolean applierHeldManager = new AtomicBoolean(false);

        ThemeListener listener = new ThemeListener() {
            public void fontChanged(FontChangedEvent e) {
                if (e.getFontId() == Theme.FILE_TABLE_FONT) lastListenerFont.set(e.getFont());
            }
            public void colorChanged(ColorChangedEvent e) {}
        };

        CountDownLatch applierEntered = new CountDownLatch(1);
        CountDownLatch allowApplierToFinish = new CountDownLatch(1);
        CountDownLatch eventDone = new CountDownLatch(1);

        Thread catchUpThread = new Thread(() -> {
            ThemeManager.addCurrentThemeListenerAndApplyFont(listener, Theme.FILE_TABLE_FONT, font -> {
                appliedByCatchUp.set(font);
                applierHeldListeners.set(Thread.holdsLock(getListenersMap()));
                applierHeldManager.set(Thread.holdsLock(ThemeManager.class));
                applierEntered.countDown();
                try {
                    // Hold ThemeManager locks while blocked to simulate long apply (e.g. setRowHeight)
                    // Event thread must block until we release
                    assertTrue(allowApplierToFinish.await(5, TimeUnit.SECONDS), "catch-up should be released");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                // Real FileTable would set font on editor and renderer here; we just record application
                // The fact we're still inside synchronized means event cannot have run yet
            });
        }, "catch-up-atomic");

        Thread eventThread = new Thread(() -> {
            try {
                assertTrue(applierEntered.await(5, TimeUnit.SECONDS), "catch-up should have entered applier");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            // Try to apply newer font while catch-up holds locks; should block until catch-up releases
            ThemeManager.setCurrentFont(Theme.FILE_TABLE_FONT, newFont);
            eventDone.countDown();
        }, "font-event");

        catchUpThread.start();
        // Wait until catch-up is inside applier holding locks
        assertTrue(applierEntered.await(5, TimeUnit.SECONDS), "catch-up applier should have started");
        eventThread.start();

        // Wait until the event thread has attempted its update, which makes it wait for the monitor of the manager that
        // the catch-up holds (setCurrentFont is synchronized on it): it cannot get further than that until the catch-up
        // releases it. This does not depend on how long the thread takes to get there, and stops if it did not block.
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (eventThread.getState() != Thread.State.BLOCKED && eventThread.getState() != Thread.State.TERMINATED
                && System.nanoTime() < deadline)
            Thread.sleep(1);
        assertEquals(eventThread.getState(), Thread.State.BLOCKED,
                "font event must be waiting for the manager lock that the catch-up holds");
        // Event should still be pending because catch-up holds locks
        assertEquals(eventDone.getCount(), 1, "font event must not have completed while catch-up holds locks");

        // Release catch-up
        allowApplierToFinish.countDown();

        assertTrue(eventDone.await(5, TimeUnit.SECONDS), "font event should complete after catch-up releases locks");
        catchUpThread.join(2000);
        eventThread.join(2000);

        assertTrue(applierHeldManager.get(), "catch-up must apply the font while holding the manager lock that orders events");
        assertFalse(applierHeldListeners.get(), "catch-up must not hold the listeners monitor while applying");
        assertEquals(appliedByCatchUp.get(), oldScaled, "catch-up should have applied the old scaled font it fetched");
        Font newScaled = ThemeManager.getCurrentFont(Theme.FILE_TABLE_FONT);
        // Listener should have seen the newer font last; final state must be newer, not stale catch-up
        assertEquals(lastListenerFont.get(), newScaled, "listener should have received newer font after catch-up");
        assertEquals(newScaled.getSize(), UIScaling.scale(newFont).getSize(), "final font should be the newer one, not stale");
        assertNotEquals(newScaled, oldScaled, "newer font must differ from stale");
    }

    /**
     * Demonstrates the bug that the fetch-then-apply-outside pattern would have:
     * fetch under lock, release, event applies newer, stale apply overwrites.
     * This test documents the interleaving that the fix prevents.
     */
    @Test
    public void staleFetchThenApplyOutsideLockWouldOverwriteNewerFont() throws Exception {
        Font oldFont = new Font("Dialog", Font.PLAIN, 13);
        Font newFont = new Font("Dialog", Font.PLAIN, 24);

        ThemeManager.setCurrentFont(Theme.FILE_TABLE_FONT, oldFont);

        AtomicReference<Font> lastListenerFont = new AtomicReference<>();

        ThemeListener listener = new ThemeListener() {
            public void fontChanged(FontChangedEvent e) {
                if (e.getFontId() == Theme.FILE_TABLE_FONT) lastListenerFont.set(e.getFont());
            }
            public void colorChanged(ColorChangedEvent e) {}
        };

        CountDownLatch fetchDone = new CountDownLatch(1);
        CountDownLatch eventDone = new CountDownLatch(1);
        CountDownLatch allowStaleApply = new CountDownLatch(1);

        // Simulate buggy pattern: fetch inside lock, release, then event, then stale apply
        AtomicReference<Font> fetchedStale = new AtomicReference<>();

        Thread buggyCatchUp = new Thread(() -> {
            // Fetch under same locks as ThemeManager.addCurrentThemeListenerAndGetFont
            Font fetched;
            synchronized (ThemeManager.class) {
                synchronized (getListenersMap()) {
                    getListenersMap().put(listener, null);
                    fetched = ThemeManager.getCurrentTheme() == null ? null : UIScaling.scale(ThemeManager.getCurrentTheme().getFont(Theme.FILE_TABLE_FONT));
                }
            }
            fetchedStale.set(fetched);
            fetchDone.countDown();
            try {
                assertTrue(allowStaleApply.await(5, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            // Apply outside locks – stale overwrites newer
            lastListenerFont.set(fetched); // simulate stale application
        }, "buggy-catch-up");

        Thread eventThread = new Thread(() -> {
            try {
                assertTrue(fetchDone.await(5, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            ThemeManager.setCurrentFont(Theme.FILE_TABLE_FONT, newFont);
            eventDone.countDown();
        }, "font-event-stale");

        buggyCatchUp.start();
        assertTrue(fetchDone.await(5, TimeUnit.SECONDS));
        eventThread.start();
        assertTrue(eventDone.await(5, TimeUnit.SECONDS));
        // Now allow stale apply to run after event
        allowStaleApply.countDown();
        buggyCatchUp.join(2000);
        eventThread.join(2000);

        // With buggy pattern, final listener font is stale old, not new
        Font oldScaled = UIScaling.scale(oldFont);
        assertEquals(lastListenerFont.get(), oldScaled, "buggy pattern leaves stale font as last applied");
        // This documents why atomic apply is required; fixed path would have new font here
    }

    /**
     * Default-color events are dispatched by ThemeData#setColor. They must not run while the
     * theme whose color is being set is still holding its monitor, otherwise a listener that
     * reads the theme and then notifies ThemeManager can deadlock with window construction.
     */
    @Test
    public void setColorReleasesThemeMonitorBeforeDefaultColorEvents() {
        AtomicReference<Theme> sourceTheme = new AtomicReference<>();
        AtomicReference<Theme> otherTheme = new AtomicReference<>();
        AtomicBoolean heldSourceMonitor = new AtomicBoolean(true);

        strongListener = new ThemeListener() {
            public void colorChanged(ColorChangedEvent event) {
                if (event.getSource() == otherTheme.get()
                        && event.getColorId() == Theme.FILE_TABLE_SELECTED_SECONDARY_BACKGROUND_COLOR) {
                    heldSourceMonitor.set(Thread.holdsLock(sourceTheme.get()));
                }
            }
            public void fontChanged(FontChangedEvent event) {}
        };
        ThemeListener noopListener = new ThemeListener() {
            public void colorChanged(ColorChangedEvent event) {}
            public void fontChanged(FontChangedEvent event) {}
        };

        Theme source = new Theme(noopListener, ThemeType.USER_THEME, "source-theme");
        Theme other = new Theme(strongListener, ThemeType.USER_THEME, "other-theme");
        sourceTheme.set(source);
        otherTheme.set(other);

        source.setColor(Theme.FILE_TABLE_SELECTED_SECONDARY_BACKGROUND_COLOR, Color.RED);

        assertFalse(heldSourceMonitor.get(),
                "default-color event must be dispatched after releasing the theme monitor");
    }

    @SuppressWarnings("unchecked")
    private static java.util.WeakHashMap<ThemeListener, Object> getListenersMap() {
        try {
            Field f = ThemeManager.class.getDeclaredField("listeners");
            f.setAccessible(true);
            return (java.util.WeakHashMap<ThemeListener, Object>) f.get(null);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
