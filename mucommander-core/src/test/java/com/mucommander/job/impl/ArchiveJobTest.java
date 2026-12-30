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

package com.mucommander.job.impl;

import java.nio.file.Path;

import com.mucommander.commons.file.FileFactory;
import com.mucommander.commons.file.archiver.Archiver;
import com.mucommander.commons.file.util.FileSet;
import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;

public class ArchiveJobTest {
    @Test
    public void preservesEntryNamesAtTheRootAndBelowIt() {
        Path root = Path.of("").toAbsolutePath().getRoot();
        Path directory = root.resolve("Resized5");
        Path child = directory.resolve("photo.jpg");

        assertEntryPath(root, directory, "Resized5");
        assertEntryPath(root, child, Path.of("Resized5", "photo.jpg").toString());
        assertEntryPath(directory, child, "photo.jpg");
    }

    private void assertEntryPath(Path base, Path file, String expected) {
        FileSet files = new FileSet(FileFactory.getFile(base.toString()));
        ArchiveJob job = new ArchiveJob(null, null, files, null, Archiver.ZIP_FORMAT, null);
        assertEquals(job.getEntryRelativePath(FileFactory.getFile(file.toString())), expected);
    }
}
