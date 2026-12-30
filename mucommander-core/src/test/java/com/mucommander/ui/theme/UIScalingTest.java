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

package com.mucommander.ui.theme;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

import java.awt.Font;

import javax.swing.Icon;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;
import javax.swing.plaf.UIResource;
import javax.swing.plaf.metal.DefaultMetalTheme;
import javax.swing.plaf.metal.MetalLookAndFeel;

import org.testng.SkipException;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.util.UIScale;
import com.mucommander.core.desktop.DesktopManager;
import com.mucommander.desktop.DefaultDesktopAdapter;

/**
 * Tests {@link UIScaling}.
 */
public class UIScalingTest {

    /** The desktop scale factor reported by {@link FixedScaleDesktopAdapter}. */
    private static final float DISPLAY_SCALE = 1.5f;

    /** Reports a fixed desktop scale factor. */
    private static class FixedScaleDesktopAdapter extends DefaultDesktopAdapter {
        @Override
        public boolean isAvailable() {
            return true;
        }

        @Override
        public float getDesktopScaleFactor() {
            return DISPLAY_SCALE;
        }
    }

    /** Reports a desktop scale factor that can be changed, to simulate a DPI change. */
    private static class MutableScaleDesktopAdapter extends DefaultDesktopAdapter {
        private volatile float scaleFactor;

        MutableScaleDesktopAdapter(float scaleFactor) {
            this.scaleFactor = scaleFactor;
        }

        @Override
        public boolean isAvailable() {
            return true;
        }

        @Override
        public float getDesktopScaleFactor() {
            return scaleFactor;
        }
    }

    /**
     * The tests rely on the desktop adapters' scale factor, which is ignored when the JVM scales window contents
     * itself (e.g. on a HiDPI display when not headless): rule that out whatever the environment.
     */
    @BeforeMethod
    public void disableSystemScaling() {
        UIScaling.setSystemScalingForTesting(false);
    }

    @AfterMethod(alwaysRun = true)
    public void restoreSystemScaling() {
        UIScaling.setSystemScalingForTesting(null);
    }

    /**
     * Refreshing the fonts repeatedly at the same scale must give the same font sizes: FlatLaf recomputes its user
     * scale factor when its fonts are replaced, which must not change the ratio applied to the original fonts.
     */
    @Test
    public void testFlatLafFontScalingIsIdempotent() throws Exception {
        System.clearProperty("flatlaf.uiScale");
        UIManager.setLookAndFeel(new FlatLightLaf());
        DesktopManager.registerAdapter(new FixedScaleDesktopAdapter());
        DesktopManager.init(false);

        UIScaling.resetLookAndFeelFontScaling();
        // The size before any scaling, so that the first refresh is checked on its own rather than being taken as the
        // expectation of the others: a refresh that scales nothing would otherwise pass the repeated-refresh checks
        int baseline = UIManager.getFont("Label.font").getSize();
        float userScaleFactor = UIScale.getUserScaleFactor();
        assertEquals(UIScaling.getDisplayScaleFactor(), DISPLAY_SCALE);
        // FlatLaf has already scaled its fonts by its own factor, so only the remaining ratio is applied
        float ratio = DISPLAY_SCALE <= userScaleFactor ? 1f : DISPLAY_SCALE / userScaleFactor;
        int expected = Math.round(baseline * ratio);
        // FlatLaf derives its user scale factor from the host's default font, which cannot be pinned without making
        // the display scale irrelevant (an explicit flatlaf.uiScale is used as is): on a host where it reaches the
        // display scale there is nothing left to apply, and the first refresh could not be told from a no-op
        if (expected <= baseline)
            throw new SkipException("FlatLaf's user scale factor " + userScaleFactor + " leaves no scaling to apply "
                    + "at the display scale " + DISPLAY_SCALE);

        UIScaling.scaleLookAndFeelFonts();
        Font first = UIManager.getFont("Label.font");
        assertEquals(first.getSize(), expected, "first refresh");

        for (int i = 0; i < 4; i++) {
            UIScaling.scaleLookAndFeelFonts();
            assertEquals(UIManager.getFont("Label.font").getSize(), first.getSize(), "refresh #" + (i + 2));
        }
    }

    /**
     * Refreshing the fonts repeatedly at the same scale must give the same font sizes and scale factor with a look
     * &amp; feel other than FlatLaf too: FlatLaf's user scale factor is derived from the fonts of any look &amp; feel,
     * so it changes when the fonts are replaced, which must not feed back into the target scale. A large default font
     * makes that factor exceed 1, where it would otherwise compound.
     */
    @Test
    public void testMetalFontScalingWithLargeDefaultFontIsIdempotent() throws Exception {
        System.clearProperty("flatlaf.uiScale");
        MetalLookAndFeel.setCurrentTheme(new DefaultMetalTheme() {
            private final FontUIResource font = new FontUIResource(Font.DIALOG, Font.PLAIN, 20);

            @Override
            public FontUIResource getControlTextFont() {
                return font;
            }

            @Override
            public FontUIResource getUserTextFont() {
                return font;
            }

            @Override
            public FontUIResource getSystemTextFont() {
                return font;
            }

            @Override
            public FontUIResource getMenuTextFont() {
                return font;
            }
        });
        try {
            UIManager.setLookAndFeel(new MetalLookAndFeel());
            DesktopManager.registerAdapter(new FixedScaleDesktopAdapter());
            DesktopManager.init(false);

            UIScaling.resetLookAndFeelFontScaling();
            // The size before any scaling, so that the first refresh is checked on its own: see the FlatLaf test above
            int baseline = UIManager.getFont("Label.font").getSize();
            assertEquals(baseline, 20, "the theme's font");
            assertEquals(UIScaling.getDisplayScaleFactor(), DISPLAY_SCALE);
            // FlatLaf derives its user scale factor from these fonts, and the larger of it and the display scale
            // applies in full as this look & feel does not scale its fonts itself
            float expectedScaleFactor = Math.max(UIScale.getUserScaleFactor(), DISPLAY_SCALE);
            int expected = Math.round(baseline * expectedScaleFactor);

            UIScaling.scaleLookAndFeelFonts();
            Font first = UIManager.getFont("Label.font");
            float firstScaleFactor = UIScaling.getScaleFactor();
            assertEquals(first.getSize(), expected, "first refresh");
            assertEquals(firstScaleFactor, expectedScaleFactor, "scale factor after the first refresh");

            for (int i = 0; i < 4; i++) {
                UIScaling.scaleLookAndFeelFonts();
                assertEquals(UIManager.getFont("Label.font").getSize(), first.getSize(), "refresh #" + (i + 2));
                assertEquals(UIScaling.getScaleFactor(), firstScaleFactor, "refresh #" + (i + 2));
            }
        } finally {
            MetalLookAndFeel.setCurrentTheme(new DefaultMetalTheme());
        }
    }

    /**
     * An icon of FlatLaf that is retained (e.g. by a label of an open dialog) must keep matching the application's
     * scale after refreshes that change FlatLaf's live user scale factor, by which FlatLaf sizes the icon itself. The
     * icon is retained while that factor still differs from the application's scale, before the fonts are scaled.
     */
    @Test
    public void testRetainedFlatLafIconFollowsScaleChange() throws Exception {
        System.clearProperty("flatlaf.uiScale");
        UIManager.setLookAndFeel(new FlatLightLaf());
        MutableScaleDesktopAdapter adapter = new MutableScaleDesktopAdapter(1.5f);
        DesktopManager.registerAdapter(adapter);
        DesktopManager.init(false);
        UIScaling.resetLookAndFeelFontScaling();

        Icon retained = UIScaling.scaleLookAndFeelIcon(UIManager.getIcon("OptionPane.informationIcon"));

        UIScaling.scaleLookAndFeelFonts();
        assertEquals(UIScaling.getDisplayScaleFactor(), 1.5f);
        assertEquals(UIScaling.getScaleFactor(), 1.5f);
        Icon freshBefore = UIScaling.scaleLookAndFeelIcon(UIManager.getIcon("OptionPane.informationIcon"));
        assertSameSize(retained, freshBefore);
        // The icons follow the scale, so their sizes at this scale are remembered for the comparison below
        int widthBefore = freshBefore.getIconWidth();
        int heightBefore = freshBefore.getIconHeight();

        adapter.scaleFactor = 2f;
        UIScaling.scaleLookAndFeelFonts();
        // Make sure that the change of the desktop's scale took effect, so that the comparison below is meaningful
        assertEquals(UIScaling.getDisplayScaleFactor(), 2f);
        assertEquals(UIScaling.getScaleFactor(), 2f);
        Icon freshAfter = UIScaling.scaleLookAndFeelIcon(UIManager.getIcon("OptionPane.informationIcon"));
        assertTrue(freshAfter.getIconWidth() > widthBefore,
                "icon width " + freshAfter.getIconWidth() + " should exceed " + widthBefore);
        assertTrue(freshAfter.getIconHeight() > heightBefore,
                "icon height " + freshAfter.getIconHeight() + " should exceed " + heightBefore);
        assertSameSize(retained, freshAfter);
    }

    /**
     * A font retained in its logical size (e.g. by the theme editor's font chooser) must not remain a UIResource: when
     * the scale increases later, scale(Font) would take it for an already scaled look &amp; feel font and leave it at its
     * logical size. This covers the identity cases of unscale(Font): the scale is 1 and the look &amp; feel's fonts are
     * not scaled yet.
     */
    @Test
    public void testUnscaledUIResourceFontIsScaledWhenScaleIncreasesLater() throws Exception {
        System.clearProperty("flatlaf.uiScale");
        UIManager.setLookAndFeel(new MetalLookAndFeel());
        MutableScaleDesktopAdapter adapter = new MutableScaleDesktopAdapter(1f);
        DesktopManager.registerAdapter(adapter);
        DesktopManager.init(false);
        UIScaling.resetLookAndFeelFontScaling();
        UIScaling.scaleLookAndFeelFonts();
        assertEquals(UIScaling.getScaleFactor(), 1f);

        Font retained = UIScaling.unscale(new FontUIResource(Font.DIALOG, Font.PLAIN, 12));
        assertFalse(retained instanceof UIResource, "a retained logical font must not be a UIResource");
        assertEquals(retained.getSize(), 12);

        adapter.scaleFactor = 2f;
        UIScaling.scaleLookAndFeelFonts();
        assertEquals(UIScaling.getScaleFactor(), 2f);

        assertEquals(UIScaling.scale(retained).getSize(), 24);
    }

    private static void assertSameSize(Icon actual, Icon expected) {
        assertEquals(actual.getIconWidth(), expected.getIconWidth(), "width");
        assertEquals(actual.getIconHeight(), expected.getIconHeight(), "height");
    }
}
