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

/**
 * @author Nicolas Rinaudo, Maxence Bernard
 */
abstract class KdeDesktopAdapter extends DefaultDesktopAdapter {
	private static final Logger LOGGER = LoggerFactory.getLogger(KdeDesktopAdapter.class);
    protected static final String CMD_OPENER_COMMAND = "konsole --workdir $f";

    private static final String KDE_GLOBALS_FILE = "kdeglobals";
    private static final String KCM_FONTS_FILE = "kcmfonts";
    private static final String GENERAL_GROUP = "General";
    private static final String FONT_KEY = "font";
    private static final String FORCE_FONT_DPI_KEY = "forceFontDPI";

    /** KDE's default font point size, used when it cannot be read from the configuration */
    private static final double DEFAULT_FONT_POINT_SIZE = 10;

    /** Default and minimum font DPI values, as used by FlatLaf's KDE font policy */
    private static final int DEFAULT_FONT_DPI = 96;
    private static final int MIN_FONT_DPI = 50;

    /** Font size FlatLaf considers as the unscaled KDE font size */
    private static final float KDE_BASE_FONT_SIZE = 13f;

    /** Multi-click interval, cached to avoid polling the value every time {@link #getMultiClickInterval()} is called */
    private int multiClickInterval;

    /** Scale factor derived from KDE's font configuration, -1 until computed */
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
     * Returns the scale factor derived from KDE's font configuration: the configured font point size
     * combined with the configured font DPI, relative to the font size FlatLaf considers unscaled.
     */
    @Override
    public float getDesktopScaleFactor() {
        float scaleFactor = desktopScaleFactor;
        if (scaleFactor < 0) {
            scaleFactor = computeDesktopScaleFactor();
            desktopScaleFactor = scaleFactor;
        }
        return scaleFactor;
    }

    private static float computeDesktopScaleFactor() {
        int dpi = getFontDpi();
        int fontSize = getFontPixelSize(dpi);
        float scaleFactor = fontSize / KDE_BASE_FONT_SIZE;
        if (scaleFactor <= 1f)
            return 1f;

        // Round to the nearest quarter, like FlatLaf does for user scale factors
        float roundedScaleFactor = Math.round(scaleFactor * 4f) / 4f;
        LOGGER.debug("KDE font configuration: font size={}px, DPI={} -> scale factor {}", fontSize, dpi, roundedScaleFactor);
        return roundedScaleFactor;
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
}
