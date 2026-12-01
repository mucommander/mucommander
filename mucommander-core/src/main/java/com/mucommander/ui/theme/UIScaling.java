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
import com.formdev.flatlaf.util.UIScale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.UIDefaults;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;
import javax.swing.plaf.UIResource;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Toolkit;
import java.util.Locale;

/**
 * Determines the factor by which UI elements whose size is chosen by muCommander (theme fonts,
 * icons, explicit dimensions) should be scaled.
 * <p>
 * Two sources are combined:
 * <ul>
 * <li>FlatLaf's user scale factor, which honors {@code flatlaf.uiScale} and a custom default font.</li>
 * <li>The display scale reported by the desktop when the JVM does not scale window contents itself
 * (JEP 263, e.g. Retina or a DPI-aware JVM): on GNOME, the {@code gnome.Xft/DPI} desktop property.
 * Non-FlatLaf look &amp; feels such as Metal ignore this scale.</li>
 * </ul>
 * </p>
 *
 * @author Arik Hadas
 */
public final class UIScaling {
    private static final Logger LOGGER = LoggerFactory.getLogger(UIScaling.class);

    /** Cached display scale factor, -1 until computed. The display scale does not change during a session. */
    private static volatile float displayScaleFactor = -1;

    /** Whether the current look &amp; feel's fonts have been scaled by {@link #scaleLookAndFeelFonts()}. */
    private static volatile boolean lookAndFeelFontsScaled;

    /** Key used to mark the UI defaults of a look &amp; feel whose fonts have already been scaled. */
    private static final String FONTS_SCALED_KEY = "mucommander.fontsScaled";

    private UIScaling() {
    }

    /**
     * Returns the factor by which application-chosen sizes should be scaled.
     */
    public static float getScaleFactor() {
        return Math.max(UIScale.getUserScaleFactor(), getDisplayScaleFactor());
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
     * Scales a font so that it follows the UI scaling of the environment.
     * <p>
     * Fonts provided by the look &amp; feel's defaults are {@link UIResource}s and are already scaled:
     * FlatLaf scales them itself, and for other look &amp; feels {@link #scaleLookAndFeelFonts()} scales
     * them. They are returned untouched to avoid scaling them twice. Fonts chosen by the user (theme
     * fonts) are not {@link UIResource}s and are scaled here.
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

        if (font instanceof UIResource && (UIManager.getLookAndFeel() instanceof FlatLaf || lookAndFeelFontsScaled)) {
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
     * Other look &amp; feels (e.g. Metal) do not scale their fonts at all, so they are scaled by the
     * full factor. This makes components - dialogs included - follow the display scaling.
     * </p>
     */
    public static void scaleLookAndFeelFonts() {
        float scaleFactor = getScaleFactor();
        if (scaleFactor == 1f)
            return;

        float scalingRatio;
        if (UIManager.getLookAndFeel() instanceof FlatLaf) {
            float userScaleFactor = UIScale.getUserScaleFactor();
            if (scaleFactor <= userScaleFactor)
                return; // FlatLaf has already scaled its fonts by the full factor
            scalingRatio = scaleFactor / userScaleFactor;
        }
        else {
            scalingRatio = scaleFactor;
        }

        UIDefaults defaults = UIManager.getDefaults();
        if (defaults.get(FONTS_SCALED_KEY) != null) {
            lookAndFeelFontsScaled = true;
            return;
        }

        // Mark the defaults and the scaling state before modifying them: putting a font fires a UIManager
        // property change that may make themes resolve their default fonts, and those must not be scaled
        // a second time by #scaleFont(Font).
        defaults.put(FONTS_SCALED_KEY, Boolean.TRUE);
        lookAndFeelFontsScaled = true;

        int scaledFonts = 0;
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
                defaults.put(key, new FontUIResource(font.deriveFont((float) scaledSize)));
                scaledFonts++;
            }
            else if (!(font instanceof UIResource)) {
                // Mark unscaled fonts as UI resources too, so that #scaleFont does not scale them twice
                defaults.put(key, new FontUIResource(font));
            }
        }

        LOGGER.debug("Scaled {} look & feel fonts by {}", scaledFonts, scalingRatio);
    }

    /**
     * Returns the display scale factor that the JVM does not apply to window contents itself.
     * <p>
     * If AWT is already scaling windows, the factor is 1 because every component, fonts and icons
     * included, is scaled when painted - scaling them as well would scale them twice. Otherwise the
     * scale reported by the desktop is used: on GNOME, the {@code gnome.Xft/DPI} desktop property,
     * relative to 96 DPI.
     * </p>
     */
    public static float getDisplayScaleFactor() {
        if (displayScaleFactor >= 0)
            return displayScaleFactor;

        displayScaleFactor = computeDisplayScaleFactor();
        return displayScaleFactor;
    }

    private static float computeDisplayScaleFactor() {
        try {
            GraphicsConfiguration configuration = GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getDefaultScreenDevice().getDefaultConfiguration();
            if (configuration.getDefaultTransform().getScaleX() > 1.0)
                // AWT already scales window contents, scaling sizes as well would scale them twice.
                return 1f;
        } catch (Exception e) {
            LOGGER.debug("Could not determine the AWT scale factor", e);
        }

        Object xftDpi = Toolkit.getDefaultToolkit().getDesktopProperty("gnome.Xft/DPI");
        if (xftDpi instanceof Integer) {
            int dpi = ((Integer) xftDpi) / 1024;
            if (dpi > 96)
                return dpi / 96f;
        }

        return 1f;
    }
}
