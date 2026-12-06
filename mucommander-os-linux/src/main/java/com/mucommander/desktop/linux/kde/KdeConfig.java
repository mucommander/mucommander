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

    /** Folders in which KDE configuration files are looked up, relative to the user's home folder */
    private static final String[] CONFIG_FOLDERS = {".config", ".kde4/share/config", ".kde/share/config"};

    /**
     * Returns the value of the given key in the given group of a KDE configuration file.
     * <p>
     * The file is looked up in the standard KDE configuration folders: <code>$XDG_CONFIG_HOME</code>
     * (if set) and, under the user's home folder, <code>~/.config</code>,
     * <code>~/.kde4/share/config</code> and <code>~/.kde/share/config</code>, without invoking any
     * external command.
     * </p>
     *
     * @param fileName name of the configuration file to read
     * @param group    name of the group (section) in which the key is defined
     * @param key      name of the key whose value should be retrieved
     * @return the value corresponding to the given key, <code>null</code> if it could not be found
     */
    public static String getValueFromFile(String fileName, String group, String key) {
        File file = findConfigFile(fileName);
        if (file == null)
            return null;

        try {
            return findValue(Files.readAllLines(file.toPath(), StandardCharsets.UTF_8), group, key);
        } catch (IOException e) {
            LOGGER.debug("Error while reading KDE configuration file "+file, e);
            return null;
        }
    }

    private static File findConfigFile(String fileName) {
        String xdgConfigHome = System.getenv("XDG_CONFIG_HOME");
        if (xdgConfigHome != null && !xdgConfigHome.isEmpty()) {
            File file = new File(xdgConfigHome, fileName);
            if (file.isFile())
                return file;
        }

        String home = System.getProperty("user.home");
        for (String folder : CONFIG_FOLDERS) {
            File file = new File(home+File.separator+folder+File.separator+fileName);
            if (file.isFile())
                return file;
        }
        return null;
    }

    private static String findValue(List<String> lines, String group, String key) {
        boolean inGroup = false;
        for (String line : lines) {
            if (!inGroup) {
                if (line.trim().equals("["+group+"]"))
                    inGroup = true;
                continue;
            }

            // A new group starts: the key is not defined in the requested group
            if (line.startsWith("["))
                return null;

            int equals = line.indexOf('=');
            if (equals > 0 && line.substring(0, equals).trim().equals(key))
                return line.substring(equals + 1).trim();
        }
        return null;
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
