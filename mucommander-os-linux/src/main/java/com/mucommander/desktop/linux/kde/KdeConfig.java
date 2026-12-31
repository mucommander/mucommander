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
import java.util.Locale;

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
     * are only defined system-wide are still found, unless a lower-precedence file marks the key,
     * its group or the whole file as immutable (<code>$i</code>), in which case its value is final.
     * No external command is invoked.
     * </p>
     *
     * @param fileName name of the configuration file to read
     * @param group    name of the group (section) in which the key is defined
     * @param key      name of the key whose value should be retrieved
     * @return the value corresponding to the given key, <code>null</code> if it could not be found
     */
    public static String getValueFromFile(String fileName, String group, String key) {
        List<File> files = findConfigFiles(fileName);

        // As in KConfig, the unlocalized entry and each localized variant of the key are merged
        // separately across files, and the most specific variant for the current locale is only
        // selected once all files have been merged: a user's unlocalized value must not discard
        // a system-wide localized one.
        //
        // Files are walked from the lowest to the highest precedence so that immutable ("$i")
        // settings, which can be defined at the key, group or file level, stop any later (higher
        // precedence) file from overriding the value.
        String[] merged = new String[LOCALE_RANKS];
        boolean[] locked = new boolean[LOCALE_RANKS];
        // Whether the unlocalized entry was deleted by the lower-precedence files and not defined again since: the
        // deletion leaves a marker, which keeps standing for an existing (deleted) entry when a later file defines it
        boolean baseDeleted = false;
        for (int i = files.size() - 1; i >= 0; i--) {
            File file = files.get(i);
            try {
                // An unlocalized value inherited from the lower-precedence files can still be replaced or deleted by
                // this file unless it is immutable, and so can be defined again over a deletion that it inherited
                boolean inheritedValue = merged[0] != null && !locked[0];
                boolean inheritedDeletion = baseDeleted && !locked[0];
                Entry entry = findEntry(Files.readAllLines(file.toPath(), StandardCharsets.UTF_8), group, key,
                        inheritedValue, inheritedDeletion);
                // Updating or deleting an existing unlocalized entry invalidates the localized values inherited from
                // the lower-precedence files (as KConfig does), unless they are immutable. Whether the file did, at
                // any point, is tracked as it is read: what is left of the entry at the end does not tell, as an entry
                // that this file inserted and then updated ends up as a plain value. A deleted entry still exists as
                // far as defining it again goes, but there is nothing left to delete in it.
                // Inserting an unlocalized entry that was never defined preserves them, and so does deleting one
                // that does not exist, and so do the localized values defined by this file, which are applied below.
                if (!locked[0] && entry.updatedExisting) {
                    for (int rank = 1; rank < LOCALE_RANKS; rank++) {
                        if (!locked[rank])
                            merged[rank] = null;
                    }
                }
                for (int rank = 0; rank < LOCALE_RANKS; rank++) {
                    if (locked[rank])
                        continue;
                    if (entry.values[rank] != null) {
                        merged[rank] = entry.values[rank];
                        if (rank == 0)
                            baseDeleted = false;
                    }
                    else if (entry.valueDeleted[rank]) {
                        merged[rank] = null; // "key[$d]" removes the value inherited from lower-precedence files
                        if (rank == 0)
                            baseDeleted = true;
                    }
                }
                for (int rank = 0; rank < LOCALE_RANKS; rank++) {
                    if (entry.valueLocked[rank])
                        locked[rank] = true;
                }
                if (entry.lockAll)
                    break;
            } catch (IOException e) {
                LOGGER.debug("Error while reading KDE configuration file "+file, e);
            }
        }

        for (int rank = LOCALE_RANKS - 1; rank >= 0; rank--) {
            if (merged[rank] != null)
                return merged[rank];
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

    /** Number of locale specificity levels, see {@link #localeRank(List)} */
    private static final int LOCALE_RANKS = 3;

    /** Result of a lookup in one file. */
    private static class Entry {
        /** Value of the key for each locale specificity: 0 if unlocalized, higher is more specific */
        final String[] values = new String[LOCALE_RANKS];
        /** Whether each of the values is immutable, in which case it cannot be replaced */
        final boolean[] valueLocked = new boolean[LOCALE_RANKS];
        /** Whether each of the variants is explicitly deleted ("key[$d]"), hiding the inherited values */
        final boolean[] valueDeleted = new boolean[LOCALE_RANKS];
        /** Whether the group or the file is immutable, which locks all the variants of the key */
        boolean lockAll;
        /**
         * Whether the file updated or deleted an existing unlocalized entry, whether it was defined earlier in the file
         * or by the lower-precedence files: the localized values inherited from them are invalidated. It is not
         * set by the first definition of an entry, nor by the deletion of an entry that does not exist.
         */
        boolean updatedExisting;
    }

    /**
     * @param inheritedValue    whether an unlocalized value that this file may still replace or delete was inherited
     *                          from the lower-precedence files; replacing or deleting it invalidates the localized
     *                          values defined earlier in this file, even if the file has no unlocalized value yet
     * @param inheritedDeletion whether the lower-precedence files deleted the unlocalized entry and left it deleted:
     *                          defining it again is an update of an existing entry too, which invalidates the localized
     *                          values defined earlier in this file, but there is nothing left to delete
     */
    private static Entry findEntry(List<String> lines, String group, String key, boolean inheritedValue,
                                   boolean inheritedDeletion) {
        // As in KConfig, later definitions override earlier ones, and a group may appear several
        // times in a file: scan the whole file and keep the last value of each locale variant.
        Entry entry = new Entry();
        boolean inGroup = false;
        boolean seenGroup = false;
        boolean fileLocked = false;
        boolean groupLocked = false;
        for (String line : lines) {
            List<String> header = parseHeader(line);
            if (header != null) {
                int nameEnd = header.size();
                while (nameEnd > 0 && header.get(nameEnd - 1).startsWith("$"))
                    nameEnd--;
                boolean immutable = hasImmutableOption(header.subList(nameEnd, header.size()));

                if (nameEnd == 0) {
                    // "[$i]" before any group locks the whole file
                    if (!seenGroup && immutable) {
                        entry.lockAll = true;
                        fileLocked = true;
                    }
                    inGroup = false;
                } else {
                    seenGroup = true;
                    inGroup = group.equals(String.join("\u001d", header.subList(0, nameEnd)));
                    groupLocked = inGroup && immutable;
                    if (groupLocked)
                        entry.lockAll = true;
                }
                continue;
            }
            if (!inGroup)
                continue;

            int equals = line.indexOf('=');
            if (equals == 0)
                continue;
            // A deleted entry ("key[$d]") may be written without a value, hence without '='
            String name = equals > 0 ? line.substring(0, equals) : line;
            if (stripOptions(name).equals(key)) {
                List<String> options = parseOptions(name);
                boolean deleted = hasDeletedOption(options);
                if (equals < 0 && !deleted)
                    continue;
                int rank = localeRank(options);
                if (rank < 0)
                    continue; // entry for another locale

                // An immutable definition (of the key, its group or the file) is final: later
                // ones cannot replace it.
                if (entry.valueLocked[rank])
                    continue;

                // Updating or deleting an existing unlocalized entry, whether defined earlier in this file or
                // inherited from the lower-precedence files, invalidates the localized values defined before the
                // change (as KConfig does), unless they are immutable; a localized definition that follows the
                // change is preserved. A deleted entry keeps standing for an existing one when it is defined again,
                // whether it was deleted earlier in this file or by the lower-precedence files, but it has nothing
                // left to delete: deleting it again changes nothing. Only an entry that was never defined is
                // inserted, which leaves the localized values as they are.
                boolean baseExists = deleted
                        ? entry.values[0] != null || (inheritedValue && !entry.valueDeleted[0])
                        : entry.values[0] != null || entry.valueDeleted[0] || inheritedValue || inheritedDeletion;
                if (rank == 0 && baseExists) {
                    // Recorded for the merge of the localized values that this file does not define itself
                    entry.updatedExisting = true;
                    for (int r = 1; r < LOCALE_RANKS; r++) {
                        if (!entry.valueLocked[r])
                            entry.values[r] = null;
                    }
                }

                // The last definition wins among the definitions with the same locale
                entry.valueDeleted[rank] = deleted;
                String value = deleted ? null : line.substring(equals + 1).trim();
                if (value != null && hasExpandOption(options))
                    value = expandEnvironment(value);
                entry.values[rank] = value;
                entry.valueLocked[rank] = fileLocked || groupLocked || hasImmutableOption(options);
            }
        }
        return entry;
    }

    /**
     * Returns the bracketed segments of the given group header line, <code>null</code> if the line
     * is not a group header. For instance <code>[General][Sub][$i]</code> yields
     * <code>General</code>, <code>Sub</code> and <code>$i</code>; the trailing segments starting
     * with <code>$</code> are options, the others make up the (sub)group name, whose levels are
     * separated by KConfig's <code>\u001d</code> separator.
     */
    private static List<String> parseHeader(String line) {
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
        return segments.isEmpty() ? null : segments;
    }

    /** Returns the bracketed segments following the name of an entry, e.g. <code>$i</code> in <code>key[$i]</code>. */
    private static List<String> parseOptions(String name) {
        List<String> options = new ArrayList<>();
        int pos = name.indexOf('[');
        while (pos >= 0) {
            int close = name.indexOf(']', pos);
            if (close < 0)
                break;
            options.add(name.substring(pos + 1, close));
            pos = name.indexOf('[', close);
        }
        return options;
    }

    /**
     * Returns how well the locale of an entry, given as one of its options, matches the current
     * locale: -1 if it is for another locale, 0 if the entry is unlocalized, 1 if it matches the
     * language and 2 if it matches the language and the country.
     */
    private static int localeRank(List<String> options) {
        String entryLocale = null;
        for (String option : options) {
            if (!option.startsWith("$"))
                entryLocale = option;
        }
        if (entryLocale == null)
            return 0;

        Locale locale = Locale.getDefault();
        String language = locale.getLanguage();
        if (language.isEmpty())
            return -1;
        if (!locale.getCountry().isEmpty() && entryLocale.equals(language+"_"+locale.getCountry()))
            return 2;
        return entryLocale.equals(language) ? 1 : -1;
    }

    /** Returns whether the given options include the deleted flag, e.g. <code>$d</code>. */
    private static boolean hasDeletedOption(List<String> options) {
        for (String option : options) {
            if (option.startsWith("$") && option.indexOf('d') > 0)
                return true;
        }
        return false;
    }

    /** Returns whether the given options include the expand flag, e.g. <code>$e</code> or <code>$ie</code>. */
    private static boolean hasExpandOption(List<String> options) {
        for (String option : options) {
            if (option.startsWith("$") && option.indexOf('e') > 0)
                return true;
        }
        return false;
    }

    /**
     * Expands the environment variable references (<code>$VAR</code> and <code>${VAR}</code>) of the value of an
     * entry carrying the <code>$e</code> option, as KConfig does. References to undefined variables are replaced by
     * an empty string. Command substitutions (<code>$(command)</code>) are deliberately not supported, as that would
     * require executing shell commands: they are left as they are.
     */
    static String expandEnvironment(String value) {
        StringBuilder result = new StringBuilder();
        int length = value.length();
        int pos = 0;
        while (pos < length) {
            char c = value.charAt(pos);
            if (c != '$' || pos + 1 >= length) {
                result.append(c);
                pos++;
                continue;
            }

            char next = value.charAt(pos + 1);
            if (next == '{') {
                int close = value.indexOf('}', pos + 2);
                if (close > 0) {
                    String env = System.getenv(value.substring(pos + 2, close));
                    result.append(env != null ? env : "");
                    pos = close + 1;
                    continue;
                }
            } else if (Character.isLetter(next) || next == '_') {
                int end = pos + 1;
                while (end < length && (Character.isLetterOrDigit(value.charAt(end)) || value.charAt(end) == '_'))
                    end++;
                String env = System.getenv(value.substring(pos + 1, end));
                result.append(env != null ? env : "");
                pos = end;
                continue;
            }
            result.append(c);
            pos++;
        }
        return result.toString();
    }

    /** Returns whether the given options include the immutable flag, e.g. <code>$i</code> or <code>$ie</code>. */
    private static boolean hasImmutableOption(List<String> options) {
        for (String option : options) {
            if (option.startsWith("$") && option.indexOf('i') > 0)
                return true;
        }
        return false;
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
