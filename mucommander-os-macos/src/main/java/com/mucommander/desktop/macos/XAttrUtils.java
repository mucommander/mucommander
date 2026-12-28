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
package com.mucommander.desktop.macos;

import com.sun.jna.Memory;

/**
 * Utility methods that complement the JNA library.
 *
 * @author Arik Hadas
 */
public class XAttrUtils {
    /** The key of the spotlight comment section */
    public static final String COMMENT = "com.apple.metadata:kMDItemFinderComment";

    private static final String FINDER_INFO = "com.apple.FinderInfo";
    private static final int FINDER_INFO_LENGTH = 32;
    private static final int COLOR_INDEX = 9;
    private static final int COLOR_MASK = 0x0E;

    /**
     * Reads the content of section in file's metadata.
     *
     * @param path Path to a file
     * @param key Key of a metadata section
     * @return The value associated with the given key in the file's metadata
     */
    public static byte[] read(String path, String key) {
        long bufferLength = MacXAttr.INSTANCE.getxattr(path, key, null, 0, 0, 0);
        if (bufferLength <= 0)
            return null;

        Memory valueBuffer = new Memory(bufferLength);
        valueBuffer.clear();
        long valueLength = MacXAttr.INSTANCE.getxattr(path, key, valueBuffer, bufferLength, 0, 0);

        if (valueLength < 0)
            return null;

        return valueBuffer.getByteArray(0, (int)valueLength);
    }

    /**
     * Writes the content to section in file's metadata.
     *
     * @param path Path to a file
     * @param key Key of a metadata section
     * @param value Content to write to the metadata section
     */
    public static void write(String path, String key, byte[] value) {
        Memory valueBuffer = new Memory(value.length);
        valueBuffer.write(0, value, 0, value.length);
        MacXAttr.INSTANCE.setxattr(path, key, valueBuffer, valueBuffer.size(), 0, 0);
    }

    public static void copyTagColor(String sourcePath, String destPath) {
        byte[] source = read(sourcePath, FINDER_INFO);
        if (source == null || source.length != FINDER_INFO_LENGTH || (source[COLOR_INDEX] & COLOR_MASK) == 0)
            return;

        byte[] dest = read(destPath, FINDER_INFO);
        if (dest == null || dest.length != FINDER_INFO_LENGTH)
            dest = new byte[FINDER_INFO_LENGTH];
        dest[COLOR_INDEX] = (byte) (dest[COLOR_INDEX] & ~COLOR_MASK | source[COLOR_INDEX] & COLOR_MASK);
        write(destPath, FINDER_INFO, dest);
    }
}
