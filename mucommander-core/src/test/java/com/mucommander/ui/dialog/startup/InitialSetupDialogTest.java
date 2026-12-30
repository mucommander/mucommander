/*
 * This file is part of muCommander, http://www.mucommander.com
 *
 * muCommander is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */
package com.mucommander.ui.dialog.startup;

import static org.testng.Assert.*;

import java.awt.AWTEvent;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.AWTEventListener;
import java.awt.event.WindowEvent;
import java.io.File;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.ResourceBundle;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.testng.SkipException;
import org.testng.annotations.Test;

import com.mucommander.commons.file.FileFactory;
import com.mucommander.conf.AppearanceMode;
import com.mucommander.conf.MuConfigurations;
import com.mucommander.conf.MuPreference;
import com.mucommander.conf.MuPreferencesAPI;
import com.mucommander.conf.PlatformManager;
import com.mucommander.os.api.SystemThemeDetector;
import com.mucommander.translator.Translator;
import com.mucommander.ui.laf.AquaDarkMode;
import com.mucommander.ui.laf.LookAndFeelFamilies.Entry;
import com.mucommander.ui.main.WindowManager;
import com.mucommander.ui.theme.ThemeManager;

public class InitialSetupDialogTest {
    private static final String FLAT = "com.formdev.flatlaf.FlatLightLaf";
    private static final String FLAT_DARK = "com.formdev.flatlaf.FlatDarkLaf";
    private static final String INTELLIJ = "com.formdev.flatlaf.FlatIntelliJLaf";
    private static final String DARCULA = "com.formdev.flatlaf.FlatDarculaLaf";
    private static final String METAL = "javax.swing.plaf.metal.MetalLookAndFeel";
    private static final long TIMEOUT = 10;

    @Test
    public void previewAndQueuedCommitUseLastSelections() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.setPreferences(METAL, "light");
            CountDownLatch entered = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            AquaDarkMode.setNativeAppearanceApplier(mode -> {
                entered.countDown();
                try {
                    return release.await(TIMEOUT, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            });
            try {
                fixture.open();
                onEdt(() -> {
                    fixture.selectFamily(FLAT);
                    assertEquals(UIManager.getLookAndFeel().getClass().getName(), FLAT);
                    fixture.appearance().setSelectedItem(AppearanceMode.DARK);
                    fixture.assertPreferences(METAL, "light");
                });
                assertTrue(entered.await(TIMEOUT, TimeUnit.SECONDS), "appearance preview did not start");
                onEdt(() -> {
                    fixture.selectFamily(INTELLIJ);
                    fixture.appearance().setSelectedItem(AppearanceMode.LIGHT);
                    fixture.appearance().setSelectedItem(AppearanceMode.DARK);
                    fixture.assertPreferences(METAL, "light");
                    fixture.ok().doClick();
                    assertFalse(fixture.ok().isEnabled());
                    fixture.assertPreferences(METAL, "light");
                });
            } finally {
                release.countDown();
            }
            awaitAppearanceQueue();
            onEdt(() -> {
                fixture.assertPreferences(INTELLIJ, "dark");
                assertEquals(UIManager.getLookAndFeel().getClass().getName(), DARCULA);
                assertFalse(fixture.dialog.isDisplayable());
            });
        }
    }

    @Test
    public void confirmationSurvivesClosingWhileAppearanceIsPending() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.setPreferences(METAL, "light");
            CountDownLatch entered = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            AquaDarkMode.setNativeAppearanceApplier(mode -> {
                entered.countDown();
                try {
                    return release.await(TIMEOUT, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            });
            try {
                fixture.open();
                onEdt(() -> {
                    fixture.selectFamily(FLAT);
                    fixture.appearance().setSelectedItem(AppearanceMode.DARK);
                });
                assertTrue(entered.await(TIMEOUT, TimeUnit.SECONDS), "appearance preview did not start");
                onEdt(() -> {
                    fixture.ok().doClick();
                    fixture.dialog.dispose();
                    fixture.assertPreferences(METAL, "light");
                });
            } finally {
                release.countDown();
            }
            awaitAppearanceQueue();
            onEdt(() -> {
                fixture.assertPreferences(FLAT, "dark");
                assertEquals(UIManager.getLookAndFeel().getClass().getName(), FLAT_DARK);
                assertTrue(AquaDarkMode.isCommittedDarkAppearance());
            });
        }
    }

    @Test
    public void legacyAppearanceIsNotWrittenByUnrelatedConfirmation() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.setPreferences(FLAT_DARK, null);
            fixture.open();
            onEdt(() -> {
                assertEquals(fixture.appearance().getSelectedItem(), AppearanceMode.DARK);
                JComboBox<?> themes = (JComboBox<?>) fixture.get("themeComboBox");
                assertTrue(themes.getItemCount() > 1);
                themes.setSelectedIndex((themes.getSelectedIndex() + 1) % themes.getItemCount());
                fixture.assertPreferences(FLAT_DARK, null);
                fixture.ok().doClick();
            });
            awaitAppearanceQueue();
            onEdt(() -> {
                fixture.assertPreferences(FLAT_DARK, null);
                assertFalse(fixture.dialog.isDisplayable());
            });
        }
    }

    @Test
    public void firstRunSavesDefaultFamilyAndAppearanceOnConfirmation() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.setPreferences(null, null);
            fixture.open();
            onEdt(() -> {
                assertEquals(fixture.selectedFamily().getClassName(), METAL);
                fixture.assertPreferences(null, null);
                fixture.ok().doClick();
            });
            awaitAppearanceQueue();
            onEdt(() -> fixture.assertPreferences(METAL, "light"));
        }
    }

    @Test
    public void closingWithoutConfirmationRevertsPreview() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.setPreferences(METAL, "light");
            fixture.open();
            onEdt(() -> {
                fixture.selectFamily(FLAT);
                fixture.appearance().setSelectedItem(AppearanceMode.DARK);
                fixture.dialog.dispose();
            });
            awaitAppearanceQueue();
            onEdt(() -> {
                fixture.assertPreferences(METAL, "light");
                assertEquals(UIManager.getLookAndFeel().getClass().getName(), METAL);
                assertFalse(AquaDarkMode.isCommittedDarkAppearance());
                // the abandoned family must not come back on the next appearance refresh
                WindowManager.applySystemAppearance();
                assertEquals(UIManager.getLookAndFeel().getClass().getName(), METAL);
            });
        }
    }

    @Test
    public void deferredRevertKeepsNewerSelection() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.setPreferences(METAL, "light");
            fixture.open();
            onEdt(() -> {
                fixture.selectFamily(FLAT);
                fixture.appearance().setSelectedItem(AppearanceMode.DARK);
                fixture.dialog.dispose();
                // chosen before the queued restoration gets back to the event thread
                fixture.put(MuPreference.LOOK_AND_FEEL, INTELLIJ);
            });
            awaitAppearanceQueue();
            onEdt(() -> assertEquals(UIManager.getLookAndFeel().getClass().getName(), INTELLIJ));
        }
    }

    @Test
    public void failedRestorationWarnsAfterDialogCloses() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.setPreferences(METAL, "light");
            AquaDarkMode.setNativeAppearanceApplier(mode -> mode == AppearanceMode.DARK);
            fixture.open();
            onEdt(() -> {
                fixture.selectFamily(FLAT);
                fixture.appearance().setSelectedItem(AppearanceMode.DARK);
            });
            awaitAppearanceQueue();
            CountDownLatch warningShown = new CountDownLatch(1);
            AtomicBoolean ownedByMainWindow = new AtomicBoolean();
            AWTEventListener listener = event -> {
                if (event.getID() == WindowEvent.WINDOW_OPENED) {
                    Window warning = ((WindowEvent) event).getWindow();
                    ownedByMainWindow.set(warning.getOwner() == fixture.dialog.getOwner());
                    warningShown.countDown();
                    SwingUtilities.invokeLater(warning::dispose);
                }
            };
            Toolkit.getDefaultToolkit().addAWTEventListener(listener, AWTEvent.WINDOW_EVENT_MASK);
            try {
                onEdt(fixture.dialog::dispose);
                assertTrue(warningShown.await(TIMEOUT, TimeUnit.SECONDS), "restoration warning was not shown");
                awaitAppearanceQueue();
                assertTrue(ownedByMainWindow.get());
                assertTrue(AquaDarkMode.isCommittedDarkAppearance());
                onEdt(() -> fixture.assertPreferences(METAL, "light"));
            } finally {
                Toolkit.getDefaultToolkit().removeAWTEventListener(listener);
                AquaDarkMode.setNativeAppearanceApplier(mode -> true);
            }
        }
    }

    private static void onEdt(Runnable task) throws Exception {
        SwingUtilities.invokeAndWait(task);
    }

    private static void awaitAppearanceQueue() throws Exception {
        CountDownLatch drained = new CountDownLatch(1);
        AquaDarkMode.runAfterPendingAppearanceChanges(() -> SwingUtilities.invokeLater(drained::countDown));
        assertTrue(drained.await(TIMEOUT, TimeUnit.SECONDS), "appearance queue did not drain");
        onEdt(() -> {});
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static final class Fixture implements AutoCloseable {
        private final MuPreferencesAPI preferences;
        private final MuPreference[] keys = { MuPreference.LOOK_AND_FEEL, MuPreference.APPEARANCE_MODE,
                MuPreference.THEME_NAME, MuPreference.THEME_TYPE };
        private final String[] savedPreferences = new String[keys.length];
        private final Class<?>[] owners = { Translator.class, Translator.class, Translator.class,
                AquaDarkMode.class, AquaDarkMode.class, AquaDarkMode.class, AquaDarkMode.class,
                AquaDarkMode.class, AquaDarkMode.class, AquaDarkMode.class, ThemeManager.class, ThemeManager.class,
                PlatformManager.class, WindowManager.class, WindowManager.class };
        private final String[] names = { "dictionaryBundle", "languagesBundle", "availableLanguages",
                "nativeApplier", "systemThemeDetector", "runtimeDark", "committedDark", "followsSystem", "mapLookAndFeel",
                "explicitOverride", "currentTheme", "wasUserThemeModified", "prefFolder",
                "additionalLafsLoaded", "previewLookAndFeel" };
        private final Object[] savedGlobals = new Object[names.length];
        private final WindowManager manager;
        private UIManager.LookAndFeelInfo[] installed;
        private LookAndFeel oldLaf;
        private Object oldSplitPaneUi;
        private InitialSetupDialog dialog;

        Fixture() throws Exception {
            if (GraphicsEnvironment.isHeadless()) {
                throw new SkipException("Initial setup requires a graphical environment");
            }
            preferences = MuConfigurations.getPreferences();
            manager = WindowManager.getInstance();
            manager.loadAdditionalLookAndFeels();
            awaitAppearanceQueue();
            for (int i = 0; i < keys.length; i++) {
                savedPreferences[i] = preferences.getVariable(keys[i]);
            }
            for (int i = 0; i < names.length; i++) {
                savedGlobals[i] = field(owners[i], names[i]).get(owners[i] == WindowManager.class ? manager : null);
            }
            onEdt(() -> {
                installed = UIManager.getInstalledLookAndFeels();
                oldLaf = UIManager.getLookAndFeel();
                oldSplitPaneUi = UIManager.put("SplitPaneUI", null);
                UIManager.put("SplitPaneUI", oldSplitPaneUi);
            });
            ResourceBundle dictionary = ResourceBundle.getBundle("dictionary");
            Translator.init(dictionary, dictionary, Collections.emptyList());
            // A regular file prevents theme discovery from creating or reading user directories.
            field(PlatformManager.class, "prefFolder").set(null,
                    FileFactory.getFile(new File("build.gradle").getAbsolutePath()));
            field(ThemeManager.class, "currentTheme").set(null, null);
            field(ThemeManager.class, "wasUserThemeModified").setBoolean(null, false);
            field(WindowManager.class, "additionalLafsLoaded").setBoolean(manager, true);
            field(WindowManager.class, "previewLookAndFeel").set(manager, null);
            field(AquaDarkMode.class, "systemThemeDetector").set(null, new SystemThemeDetector() {
                public boolean isSupported() { return false; }
                public boolean isDark() { return false; }
                public void registerListener(Consumer<Boolean> listener) {}
            });
            AquaDarkMode.setExplicitOverride(false);
            AquaDarkMode.setNativeAppearanceApplier(mode -> true);
            AquaDarkMode.initializeStartupAppearance(AppearanceMode.LIGHT, false);
            onEdt(() -> {
                UIManager.setInstalledLookAndFeels(new UIManager.LookAndFeelInfo[] {
                        new UIManager.LookAndFeelInfo("Metal", METAL),
                        new UIManager.LookAndFeelInfo("Flat Light", FLAT),
                        new UIManager.LookAndFeelInfo("Flat Dark", FLAT_DARK),
                        new UIManager.LookAndFeelInfo("IntelliJ", INTELLIJ),
                        new UIManager.LookAndFeelInfo("Darcula", DARCULA)
                });
                try {
                    UIManager.setLookAndFeel(METAL);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });
        }

        void setPreferences(String laf, String mode) throws Exception {
            onEdt(() -> {
                put(MuPreference.LOOK_AND_FEEL, laf);
                put(MuPreference.APPEARANCE_MODE, mode);
            });
        }

        void put(MuPreference key, String value) {
            if (value == null) preferences.removeVariable(key.toString());
            else preferences.setVariable(key, value);
        }

        void open() throws Exception {
            onEdt(() -> {
                dialog = new InitialSetupDialog(null);
                try {
                    field(ThemeManager.class, "currentTheme").set(null,
                            ((JComboBox<?>) get("themeComboBox")).getSelectedItem());
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
                dialog.pack();
            });
        }

        @SuppressWarnings("unchecked")
        JComboBox<Entry> families() {
            return (JComboBox<Entry>) get("lfComboBox");
        }

        @SuppressWarnings("unchecked")
        JComboBox<AppearanceMode> appearance() {
            return (JComboBox<AppearanceMode>) get("appearanceComboBox");
        }

        JButton ok() { return (JButton) get("okButton"); }

        Object get(String name) {
            try {
                return field(InitialSetupDialog.class, name).get(dialog);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }

        Entry selectedFamily() { return (Entry) families().getSelectedItem(); }

        void selectFamily(String className) {
            for (int i = 0; i < families().getItemCount(); i++) {
                if (families().getItemAt(i).containsClass(className)) {
                    families().setSelectedIndex(i);
                    return;
                }
            }
            fail("Missing family: " + className);
        }

        void assertPreferences(String laf, String mode) {
            assertEquals(preferences.getVariable(MuPreference.LOOK_AND_FEEL), laf);
            assertEquals(preferences.getVariable(MuPreference.APPEARANCE_MODE), mode);
        }

        @Override
        public void close() throws Exception {
            awaitAppearanceQueue();
            onEdt(() -> {
                if (dialog != null) dialog.dispose();
            });
            awaitAppearanceQueue();
            onEdt(() -> {
                manager.endLookAndFeelPreview();
                for (int i = 0; i < keys.length; i++) put(keys[i], savedPreferences[i]);
                UIManager.setInstalledLookAndFeels(installed);
                try {
                    UIManager.setLookAndFeel(oldLaf);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
                UIManager.put("SplitPaneUI", oldSplitPaneUi);
            });
            for (int i = 0; i < names.length; i++) {
                field(owners[i], names[i]).set(owners[i] == WindowManager.class ? manager : null, savedGlobals[i]);
            }
        }
    }
}
