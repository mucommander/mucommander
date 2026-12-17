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

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Provides access to the KDE configuration, either by invoking the <code>kreadconfig</code> command
 * or by reading KDE's configuration files directly.
 *
 * @author Maxence Bernard
 */
public class KdeConfig {
	private static final Logger LOGGER = LoggerFactory.getLogger(KdeConfig.class);
	
    /** Name of the command to invoke for retrieving configuration values */
    private static String CONFIG_COMMAND = "kreadconfig";

    /** Legacy configuration folder used by KDE 3, relative to the user's home folder */
    private static final String KDE3_CONFIG_FOLDER = ".kde/share/config";

    /** Legacy configuration folder used by KDE 4, relative to the user's home folder */
    private static final String KDE4_CONFIG_FOLDER = ".kde4/share/config";

    /** Environment variables that identify the KDE desktop version, as used by the configured adapters */
    private static final String KDE_FULL_SESSION_VAR = "KDE_FULL_SESSION";
    private static final String KDE_SESSION_VERSION_VAR = "KDE_SESSION_VERSION";

    /** System folders in which KDE configuration files are looked up when XDG_CONFIG_DIRS is not set */
    private static final String[] DEFAULT_CONFIG_DIRS = {"/etc/xdg"};

    /**
     * Returns the value of the given key in the given group of a KDE configuration file.
     * <p>
     * Configuration files are looked up in KDE's configuration folders, from the highest to the
     * lowest precedence: the XDG user configuration folder (<code>$XDG_CONFIG_HOME</code> when it
     * is set, <code>~/.config</code> otherwise), the legacy configuration folder of the KDE
     * version in use, if any (<code>~/.kde4/share/config</code> for KDE 4,
     * <code>~/.kde/share/config</code> for KDE 3), and finally the system folders listed in
     * <code>$XDG_CONFIG_DIRS</code> (or <code>/etc/xdg</code> if it is not set). The first file
     * that defines the requested key wins, so user values override system values while keys that
     * are only defined system-wide are still found. No external command is invoked.
     * </p>
     *
     * @param fileName name of the configuration file to read
     * @param group    name of the group (section) in which the key is defined
     * @param key      name of the key whose value should be retrieved
     * @return the value corresponding to the given key, <code>null</code> if it could not be found
     */
    public static String getValueFromFile(String fileName, String group, String key) {
        for (File file : findConfigFiles(fileName)) {
            try {
                String value = findValue(Files.readAllLines(file.toPath(), StandardCharsets.UTF_8), group, key);
                if (value != null)
                    return value;
            } catch (IOException e) {
                LOGGER.debug("Error while reading KDE configuration file "+file, e);
            }
        }
        return null;
    }

    /**
     * Returns the existing configuration files with the given name, ordered by decreasing
     * precedence.
     */
    private static List<File> findConfigFiles(String fileName) {
        List<File> files = new ArrayList<>();
        String home = System.getProperty("user.home");

        // The XDG user configuration folder replaces the default ~/.config when XDG_CONFIG_HOME is
        // set: the default location is inactive in that case and must not be read, as it may hold
        // stale values.
        String xdgConfigHome = System.getenv("XDG_CONFIG_HOME");
        File userConfigFolder = xdgConfigHome != null && !xdgConfigHome.isEmpty()
                ? new File(xdgConfigHome)
                : new File(home, ".config");
        addExistingFile(files, new File(userConfigFolder, fileName));

        // Legacy configuration folders only apply to the desktops that use them, so that values
        // left behind by an older KDE installation are not picked up.
        String legacyConfigFolder = getLegacyConfigFolder();
        if (legacyConfigFolder != null)
            addExistingFile(files, new File(home+File.separator+legacyConfigFolder+File.separator+fileName));

        String xdgConfigDirs = System.getenv("XDG_CONFIG_DIRS");
        String[] configDirs = xdgConfigDirs == null || xdgConfigDirs.isEmpty()
                ? DEFAULT_CONFIG_DIRS
                : xdgConfigDirs.split(File.pathSeparator);
        for (String folder : configDirs) {
            if (!folder.isEmpty())
                addExistingFile(files, new File(folder, fileName));
        }

        return files;
    }

    /**
     * Returns the legacy configuration folder used by the KDE desktop in use, relative to the
     * user's home folder, or <code>null</code> if the desktop does not use one (e.g. KDE 5) or
     * its version cannot be determined.
     */
    private static String getLegacyConfigFolder() {
        String version = System.getenv(KDE_SESSION_VERSION_VAR);
        if (version != null && !version.trim().isEmpty())
            return "4".equals(version.trim()) ? KDE4_CONFIG_FOLDER : null;

        String fullSession = System.getenv(KDE_FULL_SESSION_VAR);
        return fullSession != null && !fullSession.trim().isEmpty() ? KDE3_CONFIG_FOLDER : null;
    }

    private static void addExistingFile(List<File> files, File file) {
        if (file.isFile())
            files.add(file);
    }

    private static String findValue(List<String> lines, String group, String key) {
        // As in KConfig, later definitions override earlier ones, and a group may appear several
        // times in a file: scan the whole file and keep the last matching value.
        boolean inGroup = false;
        String value = null;
        for (String line : lines) {
            String lineGroup = parseGroupName(line);
            if (lineGroup != null) {
                inGroup = group.equals(lineGroup);
                continue;
            }
            if (!inGroup)
                continue;

            int equals = line.indexOf('=');
            if (equals > 0 && stripOptions(line.substring(0, equals)).equals(key))
                value = line.substring(equals + 1).trim();
        }
        return value;
    }

    /**
     * Returns the name of the group defined by the given line, <code>null</code> if the line is
     * not a group header. Trailing group options, such as the <code>$i</code> immutable flag in
     * <code>[General][$i]</code>, are ignored, while subgroups are kept: <code>[General][Sub]</code>
     * yields <code>General\u001dSub</code> (KConfig's subgroup separator), distinct from
     * <code>General</code>.
     */
    private static String parseGroupName(String line) {
        String trimmed = line.trim();
        if (!trimmed.startsWith("["))
            return null;

        List<String> segments = new ArrayList<>();
        int pos = 0;
        while (pos < trimmed.length() && trimmed.charAt(pos) == '[') {
            int close = trimmed.indexOf(']', pos);
            if (close < 0)
                break;
            segments.add(trimmed.substring(pos + 1, close));
            pos = close + 1;
        }

        // Trailing "[$...]" segments are options of the group, not part of its name
        while (!segments.isEmpty() && segments.get(segments.size() - 1).startsWith("$"))
            segments.remove(segments.size() - 1);

        return segments.isEmpty() ? null : String.join("\u001d", segments);
    }

    /**
     * Returns the given option's name without the KConfig options that may follow it, such as
     * the <code>$i</code> immutable flag in <code>forceFontDPI[$i]</code> or a locale in a
     * localized entry.
     */
    private static String stripOptions(String name) {
        int optionsStart = name.indexOf('[');
        return (optionsStart >= 0 ? name.substring(0, optionsStart) : name).trim();
    }

    /**
     * Returns the KDE configuration value corresponding to the given key, <code>null</code> if this key has no value.
     *
     * @param key key to the configuration value to retrieve.
     * @return the configuration value corresponding to the given key, <code>null</code> if this key has no value.
     * @throws IOException if an error occurred while invoking the <code>kreadconfig</code> command, for instance if the
     * command isn't available in the path.
     */
    public static String getValue(String key) throws IOException {
        BufferedReader br = null;
        try {
            Process process = Runtime.getRuntime().exec(CONFIG_COMMAND+" --key "+key);

            br = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line = br.readLine();

            LOGGER.debug(CONFIG_COMMAND+" returned '"+line+"' for "+key);

            if(line==null || (line=line.trim()).equals(""))
                return null;

            return line;
        }
        catch(IOException e) {
            LOGGER.debug("Error while retrieving value for "+key, e);

            throw e;
        }
        finally {
            if(br!=null)
                try { br.close(); } catch(IOException e) {}
        }
    }
}
