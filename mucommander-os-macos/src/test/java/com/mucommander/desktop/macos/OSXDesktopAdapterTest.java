/*
 * This file is part of muCommander, http://www.mucommander.com
 *
 * muCommander is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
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

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.testng.SkipException;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mucommander.commons.runtime.OsFamily;

public class OSXDesktopAdapterTest {
    private static final String FINDER_INFO = "com.apple.FinderInfo";

    private Path source;
    private Path dest;

    @BeforeMethod
    public void setUp() throws IOException {
        if (!OsFamily.MAC_OS.isCurrent())
            throw new SkipException("Requires macOS");

        source = Files.createTempFile("source", ".txt");
        dest = Files.createTempFile("dest", ".txt");
    }

    @AfterMethod(alwaysRun = true)
    public void tearDown() throws IOException {
        if (source != null)
            Files.deleteIfExists(source);
        if (dest != null)
            Files.deleteIfExists(dest);
    }

    @Test
    public void copiesTagColor() {
        writeFinderInfo(source, 0x04);

        copyTagColor();

        assertEquals(readFinderInfo(dest)[9], 0x04);
    }

    @Test
    public void keepsOtherFinderFlagsOfDestination() {
        writeFinderInfo(source, 0x04);
        writeFinderInfo(dest, 0x13);

        copyTagColor();

        assertEquals(readFinderInfo(dest)[9], 0x15);
    }

    @Test
    public void addsNoFinderInfoWithoutTagColor() {
        copyTagColor();

        assertNull(readFinderInfo(dest));
    }

    private void copyTagColor() {
        try {
            var method = OSXDesktopAdapter.class.getDeclaredMethod("copyFileTagColor", String.class, String.class);
            method.setAccessible(true);
            method.invoke(new OSXDesktopAdapter(), source.toString(), dest.toString());
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static void writeFinderInfo(Path file, int flags) {
        byte[] info = new byte[32];
        info[9] = (byte) flags;
        XAttrUtils.write(file.toString(), FINDER_INFO, info);
    }

    private static byte[] readFinderInfo(Path file) {
        return XAttrUtils.read(file.toString(), FINDER_INFO);
    }
}
