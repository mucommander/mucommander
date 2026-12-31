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

package com.mucommander.desktop.linux.kde;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mucommander.command.Command;
import com.mucommander.command.CommandException;
import com.mucommander.command.CommandManager;
import com.mucommander.command.CommandType;
import com.mucommander.desktop.DefaultDesktopAdapter;
import com.mucommander.desktop.DesktopInitialisationException;
import com.mucommander.desktop.TrashProvider;

import java.awt.event.MouseEvent;

/**
 * @author Nicolas Rinaudo, Maxence Bernard
 */
abstract class KdeDesktopAdapter extends DefaultDesktopAdapter {
	private static final Logger LOGGER = LoggerFactory.getLogger(KdeDesktopAdapter.class);
    protected static final String CMD_OPENER_COMMAND = "konsole --workdir $f";

    private static final String KDE_GLOBALS_FILE = "kdeglobals";
    private static final String KCM_FONTS_FILE = "kcmfonts";
    private static final String KWINRC_FILE = "kwinrc";
    private static final String GENERAL_GROUP = "General";
    private static final String KSCREEN_GROUP = "KScreen";
    private static final String XWAYLAND_GROUP = "Xwayland";
    private static final String FONT_KEY = "font";
    private static final String FORCE_FONT_DPI_KEY = "forceFontDPI";
    private static final String KSCREEN_SCALE_FACTOR_KEY = "ScaleFactor";
    private static final String XWAYLAND_SCALE_KEY = "Scale";

    /** Environment variables that tell whether the session is a Wayland or an X11 one */
    private static final String XDG_SESSION_TYPE_VAR = "XDG_SESSION_TYPE";
    private static final String WAYLAND_DISPLAY_VAR = "WAYLAND_DISPLAY";
    private static final String DISPLAY_VAR = "DISPLAY";
    private static final String WAYLAND_SESSION = "wayland";
    private static final String X11_SESSION = "x11";

    /** KDE's default font point size, used when it cannot be read from the configuration */
    private static final double DEFAULT_FONT_POINT_SIZE = 10;

    /** Default and minimum font DPI values, as used by FlatLaf's KDE font policy */
    private static final int DEFAULT_FONT_DPI = 96;
    private static final int MIN_FONT_DPI = 50;

    /** Font size FlatLaf considers as the unscaled KDE font size */
    private static final float KDE_BASE_FONT_SIZE = 13f;

    /** Multi-click interval, cached to avoid polling the value every time {@link #getMultiClickInterval()} is called */
    private int multiClickInterval;

    /** Scale factor derived from KDE's configuration, -1 until computed */
    private volatile float desktopScaleFactor = -1;

    /** Key to the double-click interval value in the KDE configuration */
    private String DOUBLE_CLICK_CONFIG_KEY = "DoubleClickInterval";

    @Override
    public void init(boolean install) throws DesktopInitialisationException {
        // Registers KDE specific commands.
        try {
            String execCommand = getBaseCommand()+" exec $f";
            CommandManager.registerDefaultCommand(new Command(CommandManager.FILE_OPENER_ALIAS,  execCommand, CommandType.SYSTEM_COMMAND, null));
            CommandManager.registerDefaultCommand(new Command(CommandManager.URL_OPENER_ALIAS,   execCommand, CommandType.SYSTEM_COMMAND, null));
            CommandManager.registerDefaultCommand(new Command(CommandManager.FILE_MANAGER_ALIAS, execCommand, CommandType.SYSTEM_COMMAND, getFileManagerName()));
            CommandManager.registerDefaultCommand(new Command(CommandManager.CMD_OPENER_ALIAS, CMD_OPENER_COMMAND, CommandType.SYSTEM_COMMAND, null));

        }
        catch(CommandException e) {throw new DesktopInitialisationException(e);}

        // Multi-click interval retrieval
        try {
            String value = KdeConfig.getValue(DOUBLE_CLICK_CONFIG_KEY);
            if(value==null)
                multiClickInterval = super.getMultiClickInterval();

            multiClickInterval = Integer.parseInt(value);
        }
        catch(Exception e) {
            LOGGER.debug("Error while retrieving double-click interval from gconftool", e);
            multiClickInterval = super.getMultiClickInterval();
        }
    }

    /**
     * Returns the <code>DoubleClickInterval</code> KDE configuration value.
     * If the returned value is not defined or could not be retrieved, the value of
     * {@link DefaultDesktopAdapter#getMultiClickInterval()} is returned.<br/>
     * The value is retrieved on initialization and never updated thereafter.
     * <p>
     * Note under Java 1.6 or below, the returned value does not match the one used by Java for generating multi-clicks
     * (see {@link DefaultDesktopAdapter#getMultiClickInterval()}, as Java uses the multi-click speed declared in
     * X Window's configuration, not in KDE's. See <a href="http://bugs.sun.com/bugdatabase/view_bug.do?bug_id=5076635">
     * Java Bug 5076635</a> for more information.
     * </p>
     * @return the <code>DoubleClickInterval</code> KDE configuration value.
     */
    @Override
    public int getMultiClickInterval() {
        return multiClickInterval;
    }

    /**
     * Returns the scale factor derived from KDE's configuration: the font configuration used by
     * Plasma 5 (configured font point size combined with the configured font DPI) and the global
     * scale used by Plasma 6, whichever is larger.
     */
    @Override
    public synchronized float getDesktopScaleFactor() {
        if (desktopScaleFactor < 0) {
            desktopScaleFactor = computeDesktopScaleFactor();
        }
        return desktopScaleFactor;
    }

    @Override
    public synchronized void refreshDesktopScaleFactor() {
        desktopScaleFactor = -1;
    }

    private static float computeDesktopScaleFactor() {
        float fontScaleFactor = computeFontScaleFactor();
        float globalScaleFactor = computeGlobalScaleFactor();
        float scaleFactor = Math.max(fontScaleFactor, globalScaleFactor);

        if (scaleFactor > 1f) {
            // Round to the nearest quarter, like FlatLaf does for user scale factors
            scaleFactor = Math.round(scaleFactor * 4f) / 4f;
        }
        else {
            scaleFactor = 1f;
        }

        LOGGER.debug("KDE scaling: font-based factor {}, global scale factor {} -> scale factor {}",
                fontScaleFactor, globalScaleFactor, scaleFactor);
        return scaleFactor;
    }

    /**
     * Returns the scale factor derived from KDE's font configuration: the configured font point
     * size combined with the configured font DPI, relative to the font size FlatLaf considers
     * unscaled. This is how UI scaling was configured before Plasma 6.
     */
    private static float computeFontScaleFactor() {
        int dpi = getFontDpi();
        int fontSize = getFontPixelSize(dpi);
        return fontSize / KDE_BASE_FONT_SIZE;
    }

    /**
     * Returns the scale factor of Plasma 6's global scale setting.
     * <p>
     * Plasma 6 no longer scales the UI through the font DPI: the scale is configured globally
     * (System Settings &gt; Display &amp; Monitor &gt; Global Scale) and stored in
     * <code>kdeglobals</code> in X11 sessions. In Wayland sessions, X11 applications are expected
     * to scale themselves, and KWin publishes their scale as <code>[Xwayland] Scale</code> in
     * <code>kwinrc</code>. KWin deletes that entry when it scales X11 windows itself, in which
     * case no application-side scaling is needed.
     * </p>
     */
    private static float computeGlobalScaleFactor() {
        if (isWaylandSession())
            return getScaleFactorFrom(KWINRC_FILE, XWAYLAND_GROUP, XWAYLAND_SCALE_KEY);

        if (isX11Session())
            return getScaleFactorFrom(KDE_GLOBALS_FILE, KSCREEN_GROUP, KSCREEN_SCALE_FACTOR_KEY);

        // Unknown session type: use whichever of the two locations is configured
        return Math.max(
                getScaleFactorFrom(KDE_GLOBALS_FILE, KSCREEN_GROUP, KSCREEN_SCALE_FACTOR_KEY),
                getScaleFactorFrom(KWINRC_FILE, XWAYLAND_GROUP, XWAYLAND_SCALE_KEY));
    }

    /**
     * Returns the value of <code>XDG_SESSION_TYPE</code>, or <code>null</code> if the variable is
     * not set or is empty. When it is available it is authoritative for telling whether the
     * session is a Wayland or an X11 one, which keeps an explicit X11 session from being treated
     * as Wayland because <code>WAYLAND_DISPLAY</code> is inherited.
     */
    private static String getSessionType() {
        String sessionType = System.getenv(XDG_SESSION_TYPE_VAR);
        if (sessionType == null)
            return null;

        sessionType = sessionType.trim();
        return sessionType.isEmpty() ? null : sessionType;
    }

    private static boolean isWaylandSession() {
        String sessionType = getSessionType();
        if (sessionType != null)
            return WAYLAND_SESSION.equalsIgnoreCase(sessionType);

        return isSet(WAYLAND_DISPLAY_VAR);
    }

    private static boolean isX11Session() {
        String sessionType = getSessionType();
        if (sessionType != null)
            return X11_SESSION.equalsIgnoreCase(sessionType);

        return isSet(DISPLAY_VAR);
    }

    /**
     * Returns <code>true</code> if the given environment variable is set to a non-empty value.
     */
    private static boolean isSet(String name) {
        String value = System.getenv(name);
        return value != null && !value.trim().isEmpty();
    }

    /**
     * Returns the scale factor stored under the given key, 1 if it is not defined or cannot be
     * parsed.
     */
    private static float getScaleFactorFrom(String fileName, String group, String key) {
        String value = KdeConfig.getValueFromFile(fileName, group, key);
        if (value == null)
            return 1f;

        try {
            float scaleFactor = Float.parseFloat(value.trim());
            return Float.isFinite(scaleFactor) && scaleFactor > 1f ? scaleFactor : 1f;
        } catch (NumberFormatException e) {
            LOGGER.debug("Could not parse KDE's global scale factor: " + value, e);
            return 1f;
        }
    }

    private static int getFontDpi() {
        String value = KdeConfig.getValueFromFile(KCM_FONTS_FILE, GENERAL_GROUP, FORCE_FONT_DPI_KEY);
        if (value != null) {
            try {
                int dpi = Integer.parseInt(value);
                return dpi > 0 ? Math.max(dpi, MIN_FONT_DPI) : DEFAULT_FONT_DPI;
            } catch (NumberFormatException e) {
                LOGGER.debug("Could not parse KDE's forced font DPI: "+value, e);
            }
        }
        return DEFAULT_FONT_DPI;
    }

    /**
     * Returns the configured KDE font size in pixels.
     * <p>
     * The KDE font configuration contains the font's point size and, as a fallback, its pixel size.
     * When neither is available, the default point size is used.
     * </p>
     */
    private static int getFontPixelSize(int dpi) {
        double pointSize = DEFAULT_FONT_POINT_SIZE;
        double pixelSize = -1;
        String value = KdeConfig.getValueFromFile(KDE_GLOBALS_FILE, GENERAL_GROUP, FONT_KEY);
        if (value != null) {
            String[] attributes = value.split(",");
            if (attributes.length > 1)
                pointSize = parseDouble(attributes[1], pointSize);
            if (attributes.length > 2)
                pixelSize = parseDouble(attributes[2], pixelSize);
        }

        double fontPixelSize;
        if (pointSize > 0)
            fontPixelSize = pointSize * dpi / 72.0;
        else if (pixelSize > 0)
            fontPixelSize = pixelSize;
        else
            fontPixelSize = DEFAULT_FONT_POINT_SIZE * dpi / 72.0;

        return (int) Math.max(Math.round(fontPixelSize), 1);
    }

    private static double parseDouble(String value, double defaultValue) {
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }


    ////////////////////
    // Helper methods //
    ////////////////////

    /**
     * Returns the 'configured' value of the given environment variable, <code>null</code> if the variable has no value.
     *
     * @param name name of the environment variable to retrieve
     * @return the 'configured' value of the given environment variable, <code>null</code> if the variable has no value.
     */
    protected String getConfiguredEnvVariable(String name) {
        return System.getenv(name);
    }


    /////////////////////////////////
    // KDE version-specific values //
    /////////////////////////////////

    /**
     * Returns the name of KDE's file manager.
     *
     * @return the name of KDE's file manager.
     */
    protected abstract String getFileManagerName();

    /**
     * Returns the base command that is used for interacting with KDE.
     *
     * @return the base command that is used for interacting with KDE.
     */
    protected abstract String getBaseCommand();

    @Override
    public boolean isForwardMouseButton(MouseEvent e) {
        return e.getButton() == 7;
    }
    @Override
    public boolean isBackMouseButton(MouseEvent e) {
        return e.getButton() == 6;
    }
}
