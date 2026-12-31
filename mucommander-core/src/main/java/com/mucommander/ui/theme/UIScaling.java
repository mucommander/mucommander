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
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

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

    /** Key under which the UI defaults of a look &amp; feel hold the state of the scaling of their fonts. */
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
        if (isUserScaleFactorExplicitlyConfigured())
            return UIScale.getUserScaleFactor();

        return Math.max(getFontDerivedUserScaleFactor(), getDisplayScaleFactor());
    }

    /**
     * Returns FlatLaf's user scale factor as derived from the look &amp; feel's original fonts.
     * <p>
     * FlatLaf derives its user scale factor from the fonts of the current look &amp; feel's defaults, whichever look
     * &amp; feel it is. Once {@link #scaleLookAndFeelFonts()} has replaced them, the factor is recomputed from the
     * replacements, which would make the scaling compound on itself on each refresh. The factor measured on the
     * original fonts, which is remembered with them, is used instead.
     * </p>
     */
    private static float getFontDerivedUserScaleFactor() {
        Object state = UIManager.getLookAndFeelDefaults().get(FONTS_SCALED_KEY);
        if (state instanceof FontScalingState)
            return ((FontScalingState) state).userScaleFactor;
        return UIScale.getUserScaleFactor();
    }

    /**
     * Returns the user scale factor that FlatLaf derives from the given font, as it does for the fonts of the defaults
     * (see its <code>UIScale#updateScaleFactor</code>): the ratio of the font to the platform's default size, rounded to
     * quarter steps above 1, and 1 below it unless {@code flatlaf.uiScale.allowScaleDown} is set, in which case it is
     * rounded to tenths; never below 0.1. This is the value that FlatLaf's live factor takes for that font, which is
     * what the factor measured on the original fonts must be to match it, whether it is refreshed or restarted with.
     * FlatLaf derives nothing from the fonts when its UI scaling is disabled ({@code flatlaf.uiScale.enabled}), and its
     * factor stays 1, which is then the factor.
     */
    private static float computeFontDerivedUserScaleFactor(Font font) {
        if (!FlatSystemProperties.getBoolean(FlatSystemProperties.UI_SCALE_ENABLED, true))
            return 1f;

        float factor = UIScale.computeFontScaleFactor(font);
        if (factor < 1f)
            factor = FlatSystemProperties.getBoolean(FlatSystemProperties.UI_SCALE_ALLOW_SCALE_DOWN, false)
                    ? Math.round(factor * 10f) / 10f : 1f;
        else if (factor > 1f)
            factor = Math.round(factor * 4f) / 4f;
        return Math.max(factor, 0.1f);
    }

    /**
     * Returns whether the user scale factor was configured explicitly through the
     * {@code flatlaf.uiScale} system property rather than derived automatically from the default font.
     */
    private static boolean isUserScaleFactorExplicitlyConfigured() {
        String value = System.getProperty(FlatSystemProperties.UI_SCALE);
        if (value == null || !FlatSystemProperties.getBoolean(FlatSystemProperties.UI_SCALE_ENABLED, true))
            return false;
        return isValidUiScale(value);
    }

    /**
     * Validates {@code flatlaf.uiScale} using FlatLaf-compatible rules. Valid values may carry
     * {@code x}, {@code dpi} or {@code %} suffixes and may be below 1; invalid values must not
     * bypass desktop scaling.
     */
    private static boolean isValidUiScale(String value) {
        if (value == null)
            return false;
        String s = value;
        float divisor = 1f;
        if (s.endsWith("x")) {
            s = s.substring(0, s.length() - 1);
        } else if (s.endsWith("dpi")) {
            divisor = 96f;
            s = s.substring(0, s.length() - 3);
        } else if (s.endsWith("%")) {
            divisor = 100f;
            s = s.substring(0, s.length() - 1);
        }
        try {
            float v = Float.parseFloat(s);
            return v > 0 && v / divisor > 0;
        } catch (NumberFormatException e) {
            return false;
        }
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
     * Scales margins that the application sets on a component (e.g. through {@code AbstractButton.setMargin}) so that
     * they follow the UI scaling.
     * <p>
     * FlatLaf already scales custom margins by its user scale factor when it computes the border insets, so scaling
     * them fully here would apply that part twice: only the remaining ratio is applied, which is none when FlatLaf's
     * scale matches the application's. Other look &amp; feels do not scale custom margins, so they are scaled by the
     * full factor.
     * </p>
     *
     * @param insets margins in unscaled pixels, may be <code>null</code>
     * @return the margins to set on the component
     */
    public static Insets scaleLookAndFeelMargin(Insets insets) {
        if (insets == null)
            return null;

        float scalingRatio = getLookAndFeelIconScalingRatio();
        if (scalingRatio == 1f)
            return insets;

        return new Insets(Math.round(insets.top * scalingRatio), Math.round(insets.left * scalingRatio),
                Math.round(insets.bottom * scalingRatio), Math.round(insets.right * scalingRatio));
    }

    /**
     * Scales a gap that the application sets on a component (e.g. through {@code JLabel.setIconTextGap}) so that it
     * follows the UI scaling.
     * <p>
     * FlatLaf already scales such gaps by its user scale factor when laying out the component, so only the remaining
     * ratio is applied here. Other look &amp; feels do not scale them, so they are scaled by the full factor.
     * </p>
     *
     * @param gap gap in unscaled pixels
     * @return the gap to set on the component
     */
    public static int scaleLookAndFeelGap(int gap) {
        return Math.round(gap * getLookAndFeelIconScalingRatio());
    }

    /**
     * Scales an icon provided by the look &amp; feel's defaults so that it follows the UI scaling.
     * <p>
     * FlatLaf scales its own icons by its user scale factor. When the application's scale differs from that factor
     * they are left wrongly sized, so the remaining ratio is applied here, recomputed whenever the icon is sized or
     * painted as FlatLaf's factor may change while the icon is retained. Other look &amp; feels do not scale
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

        // FlatLaf's icons follow its live user scale factor, which changes when the look & feel is refreshed (e.g.
        // on a DPI change), so the compensation is recomputed whenever the icon is sized or painted rather than fixed
        // now. The icon is wrapped even when no compensation is needed yet, so that a retained icon still follows.
        if (UIManager.getLookAndFeel() instanceof FlatLaf)
            return new FlatLafScaledIcon(icon);

        float scalingRatio = getLookAndFeelIconScalingRatio();
        if (scalingRatio == 1f)
            return icon;

        // Synth icons (e.g. GTK stock icons) need a SynthContext to size and paint themselves, and Synth UIs only pass
        // it to icons that implement SynthIcon: a plain wrapper would hide the interface, and Synth would then see a
        // zero-sized icon that paints nothing.
        if (isSynthIcon(icon))
            return scaleSynthIcon(icon, scalingRatio);

        return new ScaledIcon(icon, scalingRatio);
    }

    /** Name of the interface of the icons that need a SynthContext, public API since recent JDKs only */
    private static final String PUBLIC_SYNTH_ICON_INTERFACE = "javax.swing.plaf.synth.SynthIcon";

    /** Name of the JDK-internal interface of the icons that need a SynthContext, used by older JDKs */
    private static final String INTERNAL_SYNTH_ICON_INTERFACE = "sun.swing.plaf.synth.SynthIcon";

    /**
     * Returns whether the given icon implements one of the <code>SynthIcon</code> interfaces. The check is done by
     * name, as the interface is not available to compile against on all the supported JDKs.
     */
    private static boolean isSynthIcon(Icon icon) {
        for (Class<?> c = icon.getClass(); c != null; c = c.getSuperclass()) {
            if (implementsSynthIcon(c))
                return true;
        }
        return false;
    }

    /**
     * Scales a Synth icon while keeping it a <code>SynthIcon</code>, so that its context is still forwarded to it.
     * <p>
     * The wrapper is a dynamic proxy, as <code>javax.swing.plaf.synth.SynthIcon</code> can only be referenced
     * reflectively. It is only possible when that interface is public API: on older JDKs it is internal and cannot be
     * implemented from here, so the icon is left as is, which is still better than an icon that does not paint. The
     * GTK look &amp; feel derives its sizes from the desktop's DPI anyway.
     * </p>
     */
    private static Icon scaleSynthIcon(Icon icon, float scalingRatio) {
        try {
            Class<?> synthIcon = Class.forName(PUBLIC_SYNTH_ICON_INTERFACE);
            if (!synthIcon.isInstance(icon))
                return icon;

            return (Icon) Proxy.newProxyInstance(UIScaling.class.getClassLoader(), new Class<?>[] {synthIcon},
                    new ScaledSynthIconHandler(icon, scalingRatio));
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.debug("Could not scale Synth icon {}", icon, e);
            return icon;
        }
    }

    private static boolean implementsSynthIcon(Class<?> c) {
        for (Class<?> i : c.getInterfaces()) {
            if (PUBLIC_SYNTH_ICON_INTERFACE.equals(i.getName())
                    || INTERNAL_SYNTH_ICON_INTERFACE.equals(i.getName()) || implementsSynthIcon(i))
                return true;
        }
        return false;
    }

    /**
     * Returns the ratio by which the icons provided by the look &amp; feel's defaults, or the margins and gaps set on its
     * components, should be scaled on top of the scaling the look &amp; feel has already applied to them.
     */
    private static float getLookAndFeelIconScalingRatio() {
        float scaleFactor = getScaleFactor();

        if (UIManager.getLookAndFeel() instanceof FlatLaf) {
            // FlatLaf scales them by its live user scale factor, which may differ from the application's in either
            // direction (e.g. it is recomputed from the fonts scaled by #scaleLookAndFeelFonts()), so the ratio is
            // applied even when it is below 1, to make them match the application's scale
            float userScaleFactor = UIScale.getUserScaleFactor();
            return userScaleFactor > 0 ? scaleFactor / userScaleFactor : scaleFactor;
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

        // The font is already in its logical size, but it must not stay a UIResource: once the look & feel's fonts
        // are scaled later, scale(Font) would take a retained UIResource for an already scaled look & feel font
        if (!(UIManager.getLookAndFeel() instanceof FlatLaf || isGtkLookAndFeel() || lookAndFeelFontsScaled))
            return toPlainFont(font);

        float scaleFactor = getScaleFactor();
        if (scaleFactor == 1f)
            return toPlainFont(font);

        int logicalSize = Math.round(font.getSize() / scaleFactor);
        if (logicalSize == font.getSize())
            return toPlainFont(font);

        LOGGER.trace("Font '{}' converted from {}pt to logical {}pt (scale factor {})", font.getFontName(), font.getSize(), logicalSize, scaleFactor);
        return font.deriveFont((float) logicalSize);
    }

    /**
     * Returns the given font as a plain {@link Font}, so that a font retained as a logical font (e.g. by a font
     * chooser) is not mistaken for a look &amp; feel-provided {@link UIResource} and skipped by {@link #scale(Font)}
     * when it is scaled later.
     */
    private static Font toPlainFont(Font font) {
        return font.deriveFont((float) font.getSize());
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
     * Brings the remembered scaling of the look &amp; feel fonts back in line with the defaults that are in use, which
     * hold the state of their own scaling.
     * <p>
     * {@link #resetLookAndFeelFontScaling()} is called before a look &amp; feel is installed, on the assumption that its
     * new defaults replace the current ones. If the installation fails, the current defaults remain in use with their
     * fonts already scaled: this must be called then, so that these fonts are not taken for unscaled and scaled a
     * second time by {@link #scale(Font)}. After a successful installation the new defaults have not been scaled
     * yet, which is the state that the reset has set already.
     * </p>
     */
    public static void syncLookAndFeelFontScaling() {
        Object state = UIManager.getLookAndFeelDefaults().get(FONTS_SCALED_KEY);
        lookAndFeelFontsScaled = state instanceof FontScalingState && ((FontScalingState) state).appliedRatio != 1f;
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
        // Use the look & feel's own defaults rather than UIManager.getDefaults(): puts there would go to the
        // user defaults, which outlive a look & feel change and would shadow the new look & feel's fonts
        // (and keep the FONTS_SCALED_KEY state set).
        UIDefaults defaults = UIManager.getLookAndFeelDefaults();
        FontScalingState state = defaults.get(FONTS_SCALED_KEY) instanceof FontScalingState
                ? (FontScalingState) defaults.get(FONTS_SCALED_KEY) : null;

        // Fonts that the look & feel has replaced since they were scaled (e.g. GTK refreshing its own fonts when its
        // theme or DPI change) are not scaled anymore: they become the original fonts that the scaling starts from,
        // instead of being left as the look & feel set them because the ratio that was applied is still the right one.
        // The scale factors that were measured on the fonts they replace are measured again on them, which must
        // precede the use of the scale factor below, as it relies on the saved one.
        Set<Object> replacedFonts = state != null ? state.adoptReplacedFonts(defaults) : Set.of();
        if (state != null && isGtkLookAndFeel())
            state.measureReplacedFonts(replacedFonts);

        float scaleFactor = getScaleFactor();

        float gtkFontScaleFactor = 1f;
        // Replacing the fonts makes FlatLaf recompute its user scale factor from them, so the factor
        // must be the one it had for the original fonts, which is remembered with them
        float userScaleFactor = state != null ? state.userScaleFactor : UIScale.getUserScaleFactor();
        float scalingRatio;
        if (UIManager.getLookAndFeel() instanceof FlatLaf) {
            // When the scale does not exceed FlatLaf's, it has already scaled its fonts by the full factor
            scalingRatio = scaleFactor <= userScaleFactor ? 1f : scaleFactor / userScaleFactor;
        }
        else if (isGtkLookAndFeel()) {
            // GTK has already scaled its fonts by the display DPI: its PangoFonts derives their size
            // from GTK's Xft DPI. Apply only the ratio that GTK has not applied. The ratio is computed
            // before deciding whether there is anything to do, so that an explicit user scale lower
            // than GTK's own scaling still compensates for it.
            // The factor must be the one of GTK's own fonts: once they have been replaced, the fonts of the defaults
            // are scaled, so it is read from the original ones, which are remembered with them.
            gtkFontScaleFactor = state != null ? state.gtkFontScaleFactor : getGtkFontScaleFactor();
            scalingRatio = scaleFactor / gtkFontScaleFactor;
        }
        else {
            scalingRatio = scaleFactor;
        }

        if (state == null) {
            // Nothing to do when the scaling the look & feel still needs is the identity
            if (scalingRatio == 1f)
                return;

            // Mark the defaults and the scaling state before modifying them: putting a font fires a UIManager
            // property change that may make themes resolve their default fonts, and those must not be scaled
            // a second time by #scaleFont(Font).
            state = new FontScalingState(gtkFontScaleFactor, userScaleFactor);
            defaults.put(FONTS_SCALED_KEY, state);
            lookAndFeelFontsScaled = true;

            // Resolve all eligible fonts before replacing any of them: replacing a default fires a
            // UIManager property change that may make themes resolve other defaults, and those must be
            // scaled from their original values. Applying the replacements in a second pass makes sure
            // that every font is scaled exactly once.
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
                if (value instanceof Font)
                    state.originalFonts.put(key, (Font) value);
            }
        }
        else if (state.appliedRatio == scalingRatio && replacedFonts.isEmpty()) {
            // The fonts are already scaled for this ratio, and are still the ones that were scaled
            lookAndFeelFontsScaled = scalingRatio != 1f;
            SystemDefaultFont.refreshAll();
            return;
        }

        // The scale has changed since the fonts were scaled: rebuild them from the original values rather than
        // from the scaled ones, so that they are not scaled on top of the previous scaling. The original fonts
        // are restored when the look & feel does not need any more scaling.
        lookAndFeelFontsScaled = scalingRatio != 1f;
        state.appliedRatio = scalingRatio;

        int scaledFonts = 0;
        Map<Object, Font> fontReplacements = new LinkedHashMap<>();
        for (Map.Entry<Object, Font> original : state.originalFonts.entrySet()) {
            Font font = original.getValue();
            int scaledSize = Math.round(font.getSize() * scalingRatio);

            Font replacement;
            if (scaledSize != font.getSize()) {
                replacement = new FontUIResource(font.deriveFont((float) scaledSize));
                scaledFonts++;
            }
            else if (!(font instanceof UIResource)) {
                // Mark unscaled fonts as UI resources too, so that #scaleFont does not scale them twice
                replacement = new FontUIResource(font);
            }
            else {
                replacement = font;
            }
            state.appliedFonts.put(original.getKey(), replacement);

            // Fonts are equal whether they are UI resources or not, which must still be set on the defaults
            Font current = defaults.getFont(original.getKey());
            if (current == null || !replacement.equals(current) || (replacement instanceof UIResource) != (current instanceof UIResource))
                fontReplacements.put(original.getKey(), replacement);
        }

        fontReplacements.forEach(defaults::put);

        LOGGER.debug("Scaled {} look & feel fonts by {}", scaledFonts, scalingRatio);

        // Make cached theme default fonts pick up the replaced fonts
        SystemDefaultFont.refreshAll();
    }

    /**
     * What is remembered about the scaling of the fonts of a look &amp; feel's defaults, which is stored in them: the
     * original fonts, which each scaling starts from, and the ratio they are currently scaled by.
     */
    private static final class FontScalingState {
        /** The fonts as the look &amp; feel defined them, before any scaling, by key */
        final Map<Object, Font> originalFonts = new LinkedHashMap<>();

        /** The fonts that the scaling has set in the defaults, by key, to tell when the look &amp; feel replaces them */
        final Map<Object, Font> appliedFonts = new LinkedHashMap<>();

        /**
         * The scale factor of the GTK look &amp; feel's own fonts, as measured on the original fonts, 1 otherwise. It is
         * measured again when the look &amp; feel replaces them.
         */
        float gtkFontScaleFactor;

        /** The ratio the fonts of the defaults are currently scaled by, 1 if they are the original ones */
        float appliedRatio = 1f;

        /**
         * FlatLaf's user scale factor, as measured on the original fonts, whichever the look &amp; feel. It is measured
         * again when the look &amp; feel replaces them.
         */
        float userScaleFactor;

        FontScalingState(float gtkFontScaleFactor, float userScaleFactor) {
            this.gtkFontScaleFactor = gtkFontScaleFactor;
            this.userScaleFactor = userScaleFactor;
        }

        /**
         * Takes the fonts that the look &amp; feel has replaced in the defaults since the scaling set them as the original
         * fonts, which the scaling starts from. A font that is the one that was set is left alone, whether it is the
         * same instance or an equal one.
         *
         * @return the keys of the fonts that were replaced, empty if none was
         */
        Set<Object> adoptReplacedFonts(UIDefaults defaults) {
            Set<Object> replaced = new HashSet<>();
            for (Map.Entry<Object, Font> applied : appliedFonts.entrySet()) {
                Font current = defaults.getFont(applied.getKey());
                if (current != null && !isSameFont(current, applied.getValue())) {
                    originalFonts.put(applied.getKey(), current);
                    replaced.add(applied.getKey());
                }
            }
            return replaced;
        }

        /**
         * Measures the scale factors again on the fonts that the look &amp; feel has replaced, which are the native ones:
         * the fonts that the scaling has set are not used, as they are scaled already and would make the scaling
         * compound on itself. This is why FlatLaf's live user scale factor is not read either, as it is recomputed from
         * whichever fonts are in the defaults: it is derived from the native font in the same way instead, so that it is
         * the value that FlatLaf's factor takes for that font.
         * <p>
         * The GTK factor is the raw ratio of its font to the platform's default size, as it is when it is first
         * measured, whereas the user scale factor is FlatLaf's adjusted one.
         * </p>
         *
         * @param replacedFonts the keys of the fonts that were replaced, see {@link #adoptReplacedFonts(UIDefaults)}
         */
        void measureReplacedFonts(Set<Object> replacedFonts) {
            if (replacedFonts.contains("Label.font"))
                gtkFontScaleFactor = UIScale.computeFontScaleFactor(originalFonts.get("Label.font"));

            // FlatLaf derives its user scale factor from its default font when it is the look & feel in use, or else
            // from the label font
            String key = UIManager.getLookAndFeel() instanceof FlatLaf && originalFonts.get("defaultFont") != null
                    ? "defaultFont" : "Label.font";
            if (replacedFonts.contains(key) && originalFonts.get(key) != null)
                userScaleFactor = computeFontDerivedUserScaleFactor(originalFonts.get(key));
        }

        /** Fonts are equal whether they are UI resources or not, which makes a difference for the scaling. */
        private static boolean isSameFont(Font a, Font b) {
            return a.equals(b) && (a instanceof UIResource) == (b instanceof UIResource);
        }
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

    /**
     * Overrides whether the JVM is considered to scale window contents itself, for tests that must control the
     * display scale factor whatever the environment they run in. <code>null</code> restores the detection.
     */
    static void setSystemScalingForTesting(Boolean scaling) {
        systemScaling = scaling != null && scaling;
        systemScalingComputed = scaling != null;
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
    private static class ScaledIcon implements Icon {
        private final Icon icon;
        private final float scaleFactor;

        ScaledIcon(Icon icon, float scaleFactor) {
            this.icon = icon;
            this.scaleFactor = scaleFactor;
        }

        /** Returns the factor by which the icon is scaled */
        float getScaleFactor() {
            return scaleFactor;
        }

        @Override
        public int getIconWidth() {
            return Math.round(icon.getIconWidth() * getScaleFactor());
        }

        @Override
        public int getIconHeight() {
            return Math.round(icon.getIconHeight() * getScaleFactor());
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            float scaleFactor = getScaleFactor();
            if (scaleFactor == 1f) {
                icon.paintIcon(c, g, x, y);
                return;
            }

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

    /**
     * Scales an icon provided by FlatLaf, which scales itself by FlatLaf's live user scale factor, by the ratio of the
     * application's scale to that factor, both read when the icon is sized or painted.
     */
    private static final class FlatLafScaledIcon extends ScaledIcon {
        FlatLafScaledIcon(Icon icon) {
            super(icon, 1f);
        }

        @Override
        float getScaleFactor() {
            float userScaleFactor = UIScale.getUserScaleFactor();
            return userScaleFactor > 0 ? UIScaling.getScaleFactor() / userScaleFactor : 1f;
        }
    }

    /**
     * Scales a <code>SynthIcon</code>, forwarding the Synth context to it: its sizes are scaled and it is painted
     * with a scaled graphics, in the same way as {@link ScaledIcon}.
     */
    private static final class ScaledSynthIconHandler implements InvocationHandler {
        private final Icon icon;
        private final float scaleFactor;

        ScaledSynthIconHandler(Icon icon, float scaleFactor) {
            this.icon = icon;
            this.scaleFactor = scaleFactor;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            switch (method.getName()) {
            case "equals":
                return proxy == args[0];
            case "hashCode":
                return System.identityHashCode(proxy);
            case "toString":
                return "Scaled(" + icon + ", " + scaleFactor + ")";
            case "getIconWidth":
            case "getIconHeight":
                // Both the context-free and the contextual variants
                return Math.round((Integer) call(method, args) * scaleFactor);
            case "paintIcon":
                paint(method, args);
                return null;
            default:
                return call(method, args);
            }
        }

        private void paint(Method method, Object[] args) throws Throwable {
            // paintIcon(Component, Graphics, x, y) or paintIcon(SynthContext, Graphics, x, y, w, h)
            Graphics2D g2 = (Graphics2D) ((Graphics) args[1]).create();
            try {
                g2.translate((Integer) args[2], (Integer) args[3]);
                g2.scale(scaleFactor, scaleFactor);
                Object[] delegateArgs = args.clone();
                delegateArgs[1] = g2;
                delegateArgs[2] = 0;
                delegateArgs[3] = 0;
                if (args.length == 6) {
                    delegateArgs[4] = Math.round((Integer) args[4] / scaleFactor);
                    delegateArgs[5] = Math.round((Integer) args[5] / scaleFactor);
                }
                call(method, delegateArgs);
            } finally {
                g2.dispose();
            }
        }

        private Object call(Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(icon, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }
}
