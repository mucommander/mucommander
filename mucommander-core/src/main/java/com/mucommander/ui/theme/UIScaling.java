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

import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatSystemProperties;
import com.formdev.flatlaf.util.UIScale;
import com.mucommander.core.desktop.DesktopManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.Icon;
import javax.swing.LookAndFeel;
import javax.swing.UIDefaults;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;
import javax.swing.plaf.UIResource;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Determines the factor by which UI elements whose size is chosen by muCommander (theme fonts,
 * icons, explicit dimensions) should be scaled.
 * <p>
 * The following sources are used:
 * <ul>
 * <li>FlatLaf's user scale factor, which honors {@code flatlaf.uiScale} and a custom default font.
 * When {@code flatlaf.uiScale} is set explicitly, it is used as is and takes precedence over the
 * display scale below.</li>
 * <li>The scale reported by the current {@link com.mucommander.desktop.DesktopAdapter} when the JVM
 * does not scale window contents itself (JEP 263, e.g. Retina or a DPI-aware JVM).</li>
 * </ul>
 * </p>
 *
 * @author Arik Hadas
 */
public final class UIScaling {
    private static final Logger LOGGER = LoggerFactory.getLogger(UIScaling.class);

    /** Cached result of the JVM system scaling check. */
    private static volatile boolean systemScalingComputed;
    private static volatile boolean systemScaling;

    /** Whether the current look &amp; feel's fonts have been scaled by {@link #scaleLookAndFeelFonts()}. */
    private static volatile boolean lookAndFeelFontsScaled;

    /** Key used to mark the UI defaults of a look &amp; feel whose fonts have already been scaled. */
    private static final String FONTS_SCALED_KEY = "mucommander.fontsScaled";

    private UIScaling() {
    }

    /**
     * Returns the factor by which application-chosen sizes should be scaled.
     * <p>
     * A user scale configured explicitly through the {@code flatlaf.uiScale} system property is
     * honored as is, even when it is lower than the display scale, so that it can also be used to
     * reduce the scaling. Otherwise the larger of the user scale and the display scale is used.
     * </p>
     */
    public static float getScaleFactor() {
        float userScaleFactor = UIScale.getUserScaleFactor();
        if (isUserScaleFactorExplicitlyConfigured())
            return userScaleFactor;

        return Math.max(userScaleFactor, getDisplayScaleFactor());
    }

    /**
     * Returns whether the user scale factor was configured explicitly through the
     * {@code flatlaf.uiScale} system property rather than derived automatically from the default font.
     */
    private static boolean isUserScaleFactorExplicitlyConfigured() {
        return System.getProperty(FlatSystemProperties.UI_SCALE) != null
                && FlatSystemProperties.getBoolean(FlatSystemProperties.UI_SCALE_ENABLED, true);
    }

    /**
     * Scales the given dimension by the factor returned by {@link #getScaleFactor()}.
     */
    public static int scale(int value) {
        return Math.round(value * getScaleFactor());
    }

    /**
     * Scales the given dimension by the factor returned by {@link #getScaleFactor()}.
     */
    public static float scale(float value) {
        return value * getScaleFactor();
    }

    /**
     * Scales the given dimension by the factor returned by {@link #getScaleFactor()}.
     */
    public static Dimension scale(Dimension dimension) {
        if (dimension == null)
            return null;
        float scaleFactor = getScaleFactor();
        return new Dimension(Math.round(dimension.width * scaleFactor), Math.round(dimension.height * scaleFactor));
    }

    /**
     * Scales the given insets by the factor returned by {@link #getScaleFactor()}.
     */
    public static Insets scale(Insets insets) {
        if (insets == null)
            return null;
        float scaleFactor = getScaleFactor();
        return new Insets(Math.round(insets.top * scaleFactor), Math.round(insets.left * scaleFactor),
                Math.round(insets.bottom * scaleFactor), Math.round(insets.right * scaleFactor));
    }

    /**
     * Scales an icon provided by the look &amp; feel's defaults so that it follows the UI scaling.
     * <p>
     * FlatLaf scales its own icons by its user scale factor. When the display scale exceeds that factor
     * they are left too small, so the remaining ratio is applied here. Other look &amp; feels do not scale
     * their icons at all, so they are scaled by the full factor. The returned icon scales the given icon
     * when painting, which keeps vector icons sharp.
     * </p>
     *
     * @param icon icon to scale, may be <code>null</code>
     * @return the scaled icon, or the given icon if it requires no scaling
     */
    public static Icon scaleLookAndFeelIcon(Icon icon) {
        if (icon == null)
            return null;

        float scalingRatio = getLookAndFeelIconScalingRatio();
        if (scalingRatio == 1f)
            return icon;

        return new ScaledIcon(icon, scalingRatio);
    }

    /**
     * Returns the ratio by which the icons provided by the look &amp; feel's defaults should be scaled
     * on top of the scaling the look &amp; feel has already applied to them.
     */
    private static float getLookAndFeelIconScalingRatio() {
        float scaleFactor = getScaleFactor();
        if (scaleFactor == 1f)
            return 1f;

        if (UIManager.getLookAndFeel() instanceof FlatLaf) {
            float userScaleFactor = UIScale.getUserScaleFactor();
            if (scaleFactor <= userScaleFactor)
                return 1f; // FlatLaf has already scaled its icons by the full factor
            return scaleFactor / userScaleFactor;
        }

        return scaleFactor;
    }

    /**
     * Returns whether the current look &amp; feel is the GTK look &amp; feel.
     */
    private static boolean isGtkLookAndFeel() {
        LookAndFeel lookAndFeel = UIManager.getLookAndFeel();
        return lookAndFeel != null && "GTK".equals(lookAndFeel.getID());
    }

    /**
     * Returns the scale factor that the GTK look &amp; feel has already applied to its fonts.
     * <p>
     * The GTK look &amp; feel's <code>PangoFonts</code> derives the font size from GTK's Xft DPI,
     * so its default fonts are already scaled by the display. FlatLaf's font scale factor reflects
     * that size relative to the platform's unscaled font size, which makes it a measure of the
     * scaling GTK has applied.
     * </p>
     */
    private static float getGtkFontScaleFactor() {
        Font labelFont = UIManager.getFont("Label.font");
        return labelFont != null ? UIScale.computeFontScaleFactor(labelFont) : 1f;
    }

    /**
     * Scales a font so that it follows the UI scaling of the environment.
     * <p>
     * Fonts provided by the look &amp; feel's defaults are {@link UIResource}s and are already scaled:
     * FlatLaf and the GTK look &amp; feel scale them themselves, and for other look &amp; feels
     * {@link #scaleLookAndFeelFonts()} scales them. They are returned untouched to avoid scaling them
     * twice. Fonts chosen by the user (theme fonts) are not {@link UIResource}s and are scaled here.
     * </p>
     *
     * @param font font to scale, may be <code>null</code>
     * @return the scaled font, or the given font if it requires no scaling
     */
    public static Font scale(Font font) {
        if (font == null)
            return null;

        float scaleFactor = getScaleFactor();
        if (scaleFactor == 1f)
            return font;

        if (font instanceof UIResource && (UIManager.getLookAndFeel() instanceof FlatLaf || isGtkLookAndFeel() || lookAndFeelFontsScaled)) {
            LOGGER.trace("Font '{}' {}pt left unscaled: provided by the look & feel's defaults", font.getFontName(), font.getSize());
            return font;
        }

        int scaledSize = Math.round(font.getSize() * scaleFactor);
        if (scaledSize == font.getSize())
            return font;

        LOGGER.trace("Font '{}' scaled from {}pt to {}pt (scale factor {})", font.getFontName(), font.getSize(), scaledSize, scaleFactor);
        return font.deriveFont((float) scaledSize);
    }

    /**
     * Converts a font back to its logical size, undoing the scaling that was applied to it.
     * <p>
     * This is the inverse of {@link #scale(Font)} for fonts provided by the look &amp; feel's defaults,
     * which are {@link UIResource}s and have already been scaled: FlatLaf and the GTK look &amp; feel
     * scale them themselves, and for other look &amp; feels {@link #scaleLookAndFeelFonts()} scales them.
     * Fonts chosen by the user (theme fonts) are not {@link UIResource}s and are already in logical
     * sizes, so they are returned untouched. This is used by components that edit or store fonts,
     * such as the theme editor's font choosers, which work with logical sizes and apply scaling only
     * when rendering a preview.
     * </p>
     *
     * @param font font to convert, may be <code>null</code>
     * @return the font in its logical size, or the given font if it is already logical
     */
    public static Font unscale(Font font) {
        if (font == null || !(font instanceof UIResource))
            return font;

        if (!(UIManager.getLookAndFeel() instanceof FlatLaf || isGtkLookAndFeel() || lookAndFeelFontsScaled))
            return font;

        float scaleFactor = getScaleFactor();
        if (scaleFactor == 1f)
            return font;

        int logicalSize = Math.round(font.getSize() / scaleFactor);
        if (logicalSize == font.getSize())
            return font;

        LOGGER.trace("Font '{}' converted from {}pt to logical {}pt (scale factor {})", font.getFontName(), font.getSize(), logicalSize, scaleFactor);
        return font.deriveFont((float) logicalSize);
    }

    /**
     * Must be called before a new look &amp; feel is installed: until
     * {@link #scaleLookAndFeelFonts()} runs for it, fonts resolved while it is being installed are
     * scaled by {@link #scale(Font)}.
     */
    public static void resetLookAndFeelFontScaling() {
        lookAndFeelFontsScaled = false;
    }

    /**
     * Scales all the fonts defined by the current look &amp; feel's UI defaults.
     * <p>
     * FlatLaf scales its fonts by its user scale factor. When the display scale exceeds that factor
     * (e.g. GNOME's Xft DPI with FlatLaf not picking it up), the remaining ratio is applied here.
     * The GTK look &amp; feel scales its fonts by the display DPI itself, so only the ratio that it
     * has not applied is applied here. Other look &amp; feels (e.g. Metal) do not scale their fonts at
     * all, so they are scaled by the full factor. This makes components - dialogs included - follow
     * the display scaling.
     * </p>
     */
    public static void scaleLookAndFeelFonts() {
        float scaleFactor = getScaleFactor();

        float scalingRatio;
        if (UIManager.getLookAndFeel() instanceof FlatLaf) {
            float userScaleFactor = UIScale.getUserScaleFactor();
            if (scaleFactor <= userScaleFactor)
                return; // FlatLaf has already scaled its fonts by the full factor
            scalingRatio = scaleFactor / userScaleFactor;
        }
        else if (isGtkLookAndFeel()) {
            // GTK has already scaled its fonts by the display DPI: its PangoFonts derives their size
            // from GTK's Xft DPI. Apply only the ratio that GTK has not applied. The ratio is computed
            // before deciding whether there is anything to do, so that an explicit user scale lower
            // than GTK's own scaling still compensates for it.
            scalingRatio = scaleFactor / getGtkFontScaleFactor();
        }
        else {
            scalingRatio = scaleFactor;
        }

        // Nothing to do when the scaling the look & feel still needs is the identity
        if (scalingRatio == 1f)
            return;

        // Use the look & feel's own defaults rather than UIManager.getDefaults(): puts there would go to the
        // user defaults, which outlive a look & feel change and would shadow the new look & feel's fonts
        // (and keep the FONTS_SCALED_KEY marker set).
        UIDefaults defaults = UIManager.getLookAndFeelDefaults();
        if (defaults.get(FONTS_SCALED_KEY) != null) {
            lookAndFeelFontsScaled = true;
            SystemDefaultFont.refreshAll();
            return;
        }

        // Mark the defaults and the scaling state before modifying them: putting a font fires a UIManager
        // property change that may make themes resolve their default fonts, and those must not be scaled
        // a second time by #scaleFont(Font).
        defaults.put(FONTS_SCALED_KEY, Boolean.TRUE);
        lookAndFeelFontsScaled = true;

        int scaledFonts = 0;
        // Resolve all eligible fonts before replacing any of them: replacing a default fires a
        // UIManager property change that may make themes resolve other defaults, and those must be
        // scaled from their original values. Applying the replacements in a second pass makes sure
        // that every font is scaled exactly once.
        Map<Object, Font> fontReplacements = new LinkedHashMap<>();
        for (Object key : defaults.keySet().toArray()) {
            // Only resolve keys that may hold a font, to avoid eagerly resolving unrelated lazy values
            if (!String.valueOf(key).toLowerCase(Locale.ROOT).contains("font"))
                continue;

            Object value;
            try {
                value = defaults.get(key);
            } catch (RuntimeException e) {
                // Ignore defaults that cannot be resolved (e.g. lazy values whose resources are missing)
                LOGGER.trace("Could not resolve UI default '{}'", key, e);
                continue;
            }
            if (!(value instanceof Font))
                continue;

            Font font = (Font) value;
            int scaledSize = Math.round(font.getSize() * scalingRatio);
            if (scaledSize != font.getSize()) {
                fontReplacements.put(key, new FontUIResource(font.deriveFont((float) scaledSize)));
                scaledFonts++;
            }
            else if (!(font instanceof UIResource)) {
                // Mark unscaled fonts as UI resources too, so that #scaleFont does not scale them twice
                fontReplacements.put(key, new FontUIResource(font));
            }
        }

        fontReplacements.forEach(defaults::put);

        LOGGER.debug("Scaled {} look & feel fonts by {}", scaledFonts, scalingRatio);

        // Make cached theme default fonts pick up the replaced fonts
        SystemDefaultFont.refreshAll();
    }

    /**
     * Returns the display scale factor that the JVM does not apply to window contents itself.
     * <p>
     * If AWT is already scaling windows, the factor is 1 because every component, fonts and icons
     * included, is scaled when painted - scaling them as well would scale them twice. Otherwise the
     * factor reported by the current desktop adapter is used (e.g. Xft DPI on GNOME, font DPI on KDE).
     * </p>
     */
    public static float getDisplayScaleFactor() {
        if (isSystemScaling())
            return 1f;

        return DesktopManager.getDesktopAdapter().getDesktopScaleFactor();
    }

    private static boolean isSystemScaling() {
        if (!systemScalingComputed) {
            systemScaling = computeSystemScaling();
            systemScalingComputed = true;
        }
        return systemScaling;
    }

    private static boolean computeSystemScaling() {
        try {
            GraphicsConfiguration configuration = GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getDefaultScreenDevice().getDefaultConfiguration();
            return configuration.getDefaultTransform().getScaleX() > 1.0;
        } catch (Exception e) {
            LOGGER.debug("Could not determine the AWT scale factor", e);
            return false;
        }
    }

    /**
     * {@link Icon} wrapper that scales another icon when painting it.
     */
    private static final class ScaledIcon implements Icon {
        private final Icon icon;
        private final float scaleFactor;

        ScaledIcon(Icon icon, float scaleFactor) {
            this.icon = icon;
            this.scaleFactor = scaleFactor;
        }

        @Override
        public int getIconWidth() {
            return Math.round(icon.getIconWidth() * scaleFactor);
        }

        @Override
        public int getIconHeight() {
            return Math.round(icon.getIconHeight() * scaleFactor);
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.translate(x, y);
                g2.scale(scaleFactor, scaleFactor);
                icon.paintIcon(c, g2, 0, 0);
            } finally {
                g2.dispose();
            }
        }
    }
}
