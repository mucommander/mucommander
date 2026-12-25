/**
 * This file is part of muCommander, http://www.mucommander.com
 *
 * muCommander is free software; you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * muCommander is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

import com.mucommander.module.OperatingSystemService;

/**
 * Windows operating system integration module.
 * <p>
 * Provides the Windows desktop adapter and its trash (Recycle Bin) provider.
 */
module org.mucommander.os.win {
    requires java.desktop;
    requires com.sun.jna;
    requires org.slf4j;
    requires org.mucommander.command;
    requires org.mucommander.commons.file;
    requires org.mucommander.commons.runtime;
    requires org.mucommander.core;
    requires org.mucommander.os.api;
    requires org.mucommander.preferences;

    exports com.mucommander.desktop.windows;
    opens com.mucommander.desktop.windows to com.sun.jna;

    provides OperatingSystemService
        with com.mucommander.desktop.windows.WindowsOperatingSystemServiceProvider;
}
