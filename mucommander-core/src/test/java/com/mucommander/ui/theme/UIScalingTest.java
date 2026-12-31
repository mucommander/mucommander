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
import com.formdev.flatlaf.FlatSystemProperties;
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
        // The effective scale is the larger of the display scale and FlatLaf's user scale, which comes from the host's
        // default font and cannot be pinned without making the display scale irrelevant (an explicit flatlaf.uiScale
        // is used as is): both display scales must exceed it, or the scale would not change as intended
        float userScaleFactor = UIScale.getUserScaleFactor();
        float scaleBefore = Math.max(1.5f, userScaleFactor + 0.5f);
        float scaleAfter = scaleBefore + 0.5f;
        MutableScaleDesktopAdapter adapter = new MutableScaleDesktopAdapter(scaleBefore);
        DesktopManager.registerAdapter(adapter);
        DesktopManager.init(false);
        UIScaling.resetLookAndFeelFontScaling();

        Icon retained = UIScaling.scaleLookAndFeelIcon(UIManager.getIcon("OptionPane.informationIcon"));

        UIScaling.scaleLookAndFeelFonts();
        assertEquals(UIScaling.getDisplayScaleFactor(), scaleBefore);
        assertEquals(UIScaling.getScaleFactor(), scaleBefore);
        Icon freshBefore = UIScaling.scaleLookAndFeelIcon(UIManager.getIcon("OptionPane.informationIcon"));
        assertSameSize(retained, freshBefore);
        // The icons follow the scale, so their sizes at this scale are remembered for the comparison below
        int widthBefore = freshBefore.getIconWidth();
        int heightBefore = freshBefore.getIconHeight();

        adapter.scaleFactor = scaleAfter;
        UIScaling.scaleLookAndFeelFonts();
        // Make sure that the change of the desktop's scale took effect, so that the comparison below is meaningful
        assertEquals(UIScaling.getDisplayScaleFactor(), scaleAfter);
        assertEquals(UIScaling.getScaleFactor(), scaleAfter);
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

    /**
     * The font scaling is reset before a look &amp; feel is installed. When the installation fails, the defaults that remain
     * in use have their fonts scaled already: they must not be taken for unscaled and scaled a second time. After a
     * successful installation, whose defaults are not scaled yet, the reset state must be kept.
     */
    @Test
    public void testSyncingFontScalingAfterAFailedInstallationKeepsTheScaledFontsAsScaled() throws Exception {
        System.clearProperty("flatlaf.uiScale");
        UIManager.setLookAndFeel(new MetalLookAndFeel());
        DesktopManager.registerAdapter(new FixedScaleDesktopAdapter());
        DesktopManager.init(false);
        UIScaling.resetLookAndFeelFontScaling();
        UIScaling.scaleLookAndFeelFonts();
        Font scaled = UIManager.getFont("Label.font");
        assertTrue(scaled instanceof UIResource, "a look & feel font");
        assertEquals(UIScaling.scale(scaled).getSize(), scaled.getSize(), "a scaled font is left as it is");

        // What a look & feel switch does before installing the new one
        UIScaling.resetLookAndFeelFontScaling();
        assertTrue(UIScaling.scale(scaled).getSize() > scaled.getSize(),
                "without the sync, the fonts that remain in use would be scaled a second time");

        // The installation failed: the same defaults remain in use
        UIScaling.syncLookAndFeelFontScaling();
        assertEquals(UIScaling.scale(scaled).getSize(), scaled.getSize(), "the fonts in use are not scaled again");

        // The installation succeeded: the new defaults are not scaled yet
        UIScaling.resetLookAndFeelFontScaling();
        UIManager.setLookAndFeel(new MetalLookAndFeel());
        UIScaling.syncLookAndFeelFontScaling();
        Font unscaled = UIManager.getFont("Label.font");
        assertTrue(UIScaling.scale(unscaled).getSize() > unscaled.getSize(),
                "the fonts of new defaults are scaled until their scaling has been applied");
    }

    /**
     * A look &amp; feel may replace some of its fonts after they were scaled, e.g. GTK refreshing its own fonts when its
     * theme or DPI change. The ratio that was applied is still the right one, but the replacements were not scaled by it:
     * they must be, while the fonts that were not replaced must not be scaled a second time.
     */
    @Test
    public void testFontsReplacedByTheLookAndFeelAreScaledAgain() throws Exception {
        System.clearProperty("flatlaf.uiScale");
        UIManager.setLookAndFeel(new MetalLookAndFeel());
        DesktopManager.registerAdapter(new FixedScaleDesktopAdapter());
        DesktopManager.init(false);
        UIScaling.resetLookAndFeelFontScaling();
        int labelSize = UIManager.getFont("Label.font").getSize();
        int buttonSize = UIManager.getFont("Button.font").getSize();

        UIScaling.scaleLookAndFeelFonts();
        float scaleFactor = UIScaling.getScaleFactor();
        int scaledButtonSize = Math.round(buttonSize * scaleFactor);
        assertEquals(UIManager.getFont("Label.font").getSize(), Math.round(labelSize * scaleFactor), "first refresh");
        assertEquals(UIManager.getFont("Button.font").getSize(), scaledButtonSize, "first refresh");

        // Nothing was replaced: the fonts are left as they are rather than scaled again
        UIScaling.scaleLookAndFeelFonts();
        assertEquals(UIManager.getFont("Label.font").getSize(), Math.round(labelSize * scaleFactor), "second refresh");
        assertEquals(UIManager.getFont("Button.font").getSize(), scaledButtonSize, "second refresh");

        // The look & feel replaces one of its fonts, with a font that is not scaled
        int replacementSize = labelSize + 2;
        UIManager.getLookAndFeelDefaults().put("Label.font", new FontUIResource(Font.DIALOG, Font.PLAIN, replacementSize));
        UIScaling.scaleLookAndFeelFonts();
        assertEquals(UIManager.getFont("Label.font").getSize(), Math.round(replacementSize * scaleFactor),
                "the replaced font is scaled by the ratio that is required");
        assertEquals(UIManager.getFont("Button.font").getSize(), scaledButtonSize,
                "the fonts that were not replaced are not scaled again");

        // And the replacement is not scaled again either
        UIScaling.scaleLookAndFeelFonts();
        assertEquals(UIManager.getFont("Label.font").getSize(), Math.round(replacementSize * scaleFactor),
                "the replacement is not scaled again");
    }

    /** A look &amp; feel that identifies itself as GTK, to exercise what applies to the fonts that GTK scales itself. */
    private static class FakeGtkLookAndFeel extends MetalLookAndFeel {
        @Override
        public String getID() {
            return "GTK";
        }
    }

    /**
     * When GTK replaces its fonts (e.g. its DPI changed), the scale factors that were measured on the fonts they
     * replace are measured again on the native fonts, before the scale that applies is determined from them. Fonts that
     * the scaling has set are not native ones: refreshing again must not take them for native fonts.
     */
    @Test
    public void testScaleFactorsAreMeasuredAgainOnTheFontsThatGtkReplaces() throws Exception {
        // FlatLaf's live user scale factor is what this test takes the expected one from: it derives it from the fonts
        // only when its automatic UI scaling is enabled, and keeps it at 1 otherwise, which would leave nothing to check
        if (!FlatSystemProperties.getBoolean(FlatSystemProperties.UI_SCALE_ENABLED, true))
            throw new SkipException("FlatLaf's UI scaling is disabled (" + FlatSystemProperties.UI_SCALE_ENABLED
                    + "), so it derives no user scale factor from the fonts");

        System.clearProperty("flatlaf.uiScale");
        UIManager.setLookAndFeel(new FakeGtkLookAndFeel());
        DesktopManager.registerAdapter(new FixedScaleDesktopAdapter());
        DesktopManager.init(false);
        UIScaling.resetLookAndFeelFontScaling();
        UIScaling.scaleLookAndFeelFonts();

        // GTK's DPI rose well above the display scale, and its fonts with it: they have the whole scale already
        int bigSize = 37;
        Font bigNativeFont = new FontUIResource(Font.DIALOG, Font.PLAIN, bigSize);
        UIManager.getLookAndFeelDefaults().put("Label.font", bigNativeFont);
        // FlatLaf recomputes its user scale factor from the font that it is given, and adjusts it (to quarter steps
        // above 1): that is the factor it takes for this font, and the one that it starts from when restarted with it
        float bigNativeScale = UIScale.getUserScaleFactor();
        float rawBigNativeScale = UIScale.computeFontScaleFactor(bigNativeFont);
        assertTrue(bigNativeScale > DISPLAY_SCALE, "the native scale must exceed the display scale to tell it apart");
        assertTrue(bigNativeScale != rawBigNativeScale, "the ratio of the font must be adjusted by FlatLaf to be told apart");
        UIScaling.scaleLookAndFeelFonts();
        assertEquals(UIScaling.getScaleFactor(), bigNativeScale, "the scale factor is the one that FlatLaf derives");
        // The GTK scale factor is the raw ratio of its fonts: the remaining ratio is the adjusted scale over it
        assertEquals(UIManager.getFont("Label.font").getSize(), Math.round(bigSize * (bigNativeScale / rawBigNativeScale)),
                "fonts that have the whole scale already are left, give or take the adjustment");

        // GTK's DPI fell below the display scale: the replacement needs the remaining ratio, which the scaling sets
        Font smallNativeFont = new FontUIResource(Font.DIALOG, Font.PLAIN, 15);
        float smallNativeScale = UIScale.computeFontScaleFactor(smallNativeFont);
        assertTrue(smallNativeScale < DISPLAY_SCALE, "the native scale must be below the display scale to be topped up");
        UIManager.getLookAndFeelDefaults().put("Label.font", smallNativeFont);
        UIScaling.scaleLookAndFeelFonts();
        int toppedUpSize = Math.round(15 * (DISPLAY_SCALE / smallNativeScale));
        assertEquals(UIScaling.getScaleFactor(), DISPLAY_SCALE, "the display scale applies again");
        assertEquals(UIManager.getFont("Label.font").getSize(), toppedUpSize, "topped up from the native font");

        // The font that the scaling has just set is not a native font: refreshing again leaves it, and the factors
        UIScaling.scaleLookAndFeelFonts();
        assertEquals(UIScaling.getScaleFactor(), DISPLAY_SCALE, "the scale factor is not derived from the scaled font");
        assertEquals(UIManager.getFont("Label.font").getSize(), toppedUpSize, "the scaled font is not scaled again");

        // A restart with the native font that replaced the others starts from the same scale factor
        MetalLookAndFeel.setCurrentTheme(new DefaultMetalTheme() {
            private final FontUIResource font = new FontUIResource(Font.DIALOG, Font.PLAIN, bigSize);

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
            UIManager.setLookAndFeel(new FakeGtkLookAndFeel());
            assertEquals(UIScaling.getScaleFactor(), bigNativeScale, "a restart with the native font gives the same scale");
        } finally {
            MetalLookAndFeel.setCurrentTheme(new DefaultMetalTheme());
        }
    }

    /**
     * FlatLaf derives no user scale factor from the fonts when its UI scaling is disabled, and keeps it at 1: a native
     * font that GTK replaces then has no bearing on the scale factor, which is the display scale.
     */
    @Test
    public void testReplacedFontsGiveNoUserScaleFactorWhenFlatLafScalingIsDisabled() throws Exception {
        System.clearProperty("flatlaf.uiScale");
        String enabled = System.getProperty("flatlaf.uiScale.enabled");
        UIManager.setLookAndFeel(new FakeGtkLookAndFeel());
        DesktopManager.registerAdapter(new FixedScaleDesktopAdapter());
        DesktopManager.init(false);
        UIScaling.resetLookAndFeelFontScaling();
        UIScaling.scaleLookAndFeelFonts();

        try {
            System.setProperty("flatlaf.uiScale.enabled", "false");
            int bigSize = 37;
            Font bigNativeFont = new FontUIResource(Font.DIALOG, Font.PLAIN, bigSize);
            float rawScale = UIScale.computeFontScaleFactor(bigNativeFont);
            assertTrue(rawScale > DISPLAY_SCALE, "the font must suggest a scale above the display scale to tell it apart");
            UIManager.getLookAndFeelDefaults().put("Label.font", bigNativeFont);
            UIScaling.scaleLookAndFeelFonts();

            assertEquals(UIScaling.getScaleFactor(), DISPLAY_SCALE, "no user scale factor is derived from the font");
            // GTK's scale factor is still measured on the font, so what GTK has applied is compensated for
            assertEquals(UIManager.getFont("Label.font").getSize(), Math.round(bigSize * (DISPLAY_SCALE / rawScale)));
        } finally {
            if (enabled == null)
                System.clearProperty("flatlaf.uiScale.enabled");
            else
                System.setProperty("flatlaf.uiScale.enabled", enabled);
        }
    }

    private static void assertSameSize(Icon actual, Icon expected) {
        assertEquals(actual.getIconWidth(), expected.getIconWidth(), "width");
        assertEquals(actual.getIconHeight(), expected.getIconHeight(), "height");
    }
}
