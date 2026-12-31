/*
 * This file is part of muCommander, http://www.mucommander.com
 *
 * muCommander is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.mucommander.ui.main.toolbar;

import java.awt.Dimension;
import java.awt.Insets;
import java.awt.image.BufferedImage;

import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JToolBar;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.testng.SkipException;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import com.mucommander.ui.button.NonFocusableButton;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertSame;

public class ToolBarAppearanceTest {
    @DataProvider
    public Object[][] otherLookAndFeels() {
        return new Object[][] {
                {"javax.swing.plaf.metal.MetalLookAndFeel", "javax.swing.plaf.metal.MetalLookAndFeel"},
                {"javax.swing.plaf.nimbus.NimbusLookAndFeel", "javax.swing.plaf.nimbus.NimbusLookAndFeel"},
                {"com.formdev.flatlaf.FlatLightLaf", "javax.swing.plaf.nimbus.NimbusLookAndFeel"},
                {"javax.swing.plaf.nimbus.NimbusLookAndFeel", "com.formdev.flatlaf.FlatLightLaf"},
                {"com.formdev.flatlaf.FlatLightLaf", "com.formdev.flatlaf.FlatDarkLaf"},
                {"com.formdev.flatlaf.FlatDarkLaf", "com.formdev.flatlaf.FlatLightLaf"},
                {"com.formdev.flatlaf.themes.FlatMacLightLaf", "com.formdev.flatlaf.themes.FlatMacDarkLaf"},
                {"com.formdev.flatlaf.themes.FlatMacDarkLaf", "com.formdev.flatlaf.themes.FlatMacLightLaf"}
        };
    }

    @Test(dataProvider = "otherLookAndFeels")
    public void otherLookAndFeelsKeepToolbarButtonSizes(String from, String to) throws Exception {
        if (!UIManager.getSystemLookAndFeelClassName().startsWith("com.apple.laf.")) {
            throw new SkipException("Requires macOS");
        }

        SwingUtilities.invokeAndWait(() -> {
            LookAndFeel previous = UIManager.getLookAndFeel();
            try {
                UIManager.setLookAndFeel(from);
                JToolBar existing = createToolbar();
                if (!from.equals(to) && UIManager.getLookAndFeel() instanceof javax.swing.plaf.nimbus.NimbusLookAndFeel) {
                    SwingUtilities.updateComponentTreeUI(existing);
                    ToolBar.restoreButtonAppearance(existing);
                }
                if (!from.equals(to)) {
                    UIManager.setLookAndFeel(to);
                }
                SwingUtilities.updateComponentTreeUI(existing);
                ToolBar.restoreButtonAppearance(existing);
                ToolBar.restoreButtonAppearance(existing);
                JToolBar fresh = createToolbar();
                for (int i = 0; i < existing.getComponentCount(); i++) {
                    assertEquals(existing.getComponent(i).getPreferredSize(), fresh.getComponent(i).getPreferredSize(),
                            from + " -> " + to);
                }
                if (UIManager.getLookAndFeel() instanceof javax.swing.plaf.nimbus.NimbusLookAndFeel) {
                    JButton button = (JButton) existing.getComponent(0);
                    Insets customMargin = new Insets(1, 2, 3, 4);
                    button.setMargin(customMargin);
                    ToolBar.restoreButtonAppearance(existing);
                    assertEquals(button.getMargin(), customMargin);
                }
            } catch (Exception e) {
                throw new AssertionError(e);
            } finally {
                try {
                    UIManager.setLookAndFeel(previous);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            }
        });
    }

    private static JToolBar createToolbar() {
        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        toolbar.putClientProperty("JToolBar.isRollover", Boolean.TRUE);
        int iconSize = 16;
        for (String position : new String[] {"first", "last"}) {
            ImageIcon icon = new ImageIcon(new BufferedImage(iconSize, iconSize, BufferedImage.TYPE_INT_ARGB));
            JButton button = new NonFocusableButton(icon);
            button.putClientProperty("JButton.buttonType", "segmentedTextured");
            button.setRolloverEnabled(true);
            toolbar.add(button);
            button.putClientProperty("JButton.segmentPosition", position);
            iconSize = 32;
        }
        return toolbar;
    }

    @Test
    public void aquaSegmentedButtonsKeepTheirSizeAfterUIRefresh() throws Exception {
        if (!UIManager.getSystemLookAndFeelClassName().startsWith("com.apple.laf.")) {
            throw new SkipException("Requires native macOS Aqua");
        }

        SwingUtilities.invokeAndWait(() -> {
            LookAndFeel previous = UIManager.getLookAndFeel();
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                JToolBar toolbar = new JToolBar();
                ImageIcon icon = new ImageIcon(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB));
                JButton first = new JButton(icon);
                JButton last = new JButton(icon);
                first.putClientProperty("JButton.buttonType", "segmentedTextured");
                last.putClientProperty("JButton.buttonType", "segmentedTextured");
                toolbar.add(first);
                toolbar.add(last);
                first.putClientProperty("JButton.segmentPosition", "first");
                last.putClientProperty("JButton.segmentPosition", "last");
                Dimension firstSize = first.getPreferredSize();
                Dimension lastSize = last.getPreferredSize();
                assertNotNull(first.getBorder());
                assertNotNull(last.getBorder());

                for (int i = 0; i < 2; i++) {
                    SwingUtilities.updateComponentTreeUI(toolbar);
                    ToolBar.restoreButtonAppearance(toolbar);
                    assertNotNull(first.getBorder());
                    assertNotNull(last.getBorder());
                    assertEquals(first.getPreferredSize(), firstSize);
                    assertEquals(last.getPreferredSize(), lastSize);
                    assertSame(first.getIcon(), icon);
                    assertSame(last.getIcon(), icon);
                }
            } catch (Exception e) {
                throw new AssertionError(e);
            } finally {
                try {
                    UIManager.setLookAndFeel(previous);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            }
        });
    }
}
