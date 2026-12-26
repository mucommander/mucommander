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

package com.mucommander.command;

import com.mucommander.commons.file.AbstractFile;
import com.mucommander.commons.file.FileFactory;

import org.testng.annotations.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertSame;

/**
 * Runs tests on the commands reading/writing of {@link CommandManager}.
 */
public class CommandManagerTest {

    /** Stands for the platform specific commands, such as the Windows one. */
    private static class PlatformCommand extends Command {
        PlatformCommand(String alias, String command) {
            super(alias, command, CommandType.SYSTEM_COMMAND, null);
        }
    }

    private static File commandsFile(String content) throws IOException {
        File file = File.createTempFile("commands", ".yaml");
        file.deleteOnExit();
        Files.writeString(file.toPath(), content);
        CommandManager.setCommandFile(file);
        return file;
    }

    @Test
    public void testWrittenPlatformCommandsCanBeLoaded() throws Exception {
        File file = commandsFile("");
        Command platformCommand = new PlatformCommand("written", "run $f");
        CommandManager.registerDefaultCommand(platformCommand);
        CommandManager.registerCommand(new Command("writtenCustom", "custom $f"));

        CommandManager.writeCommands();
        assertFalse(Files.readString(file.toPath()).contains("!!"));
        CommandManager.loadCommands();

        // the platform specific instance is kept when the file merely repeats it
        assertSame(CommandManager.getCommandForAlias("written"), platformCommand);
    }

    @Test
    public void testLoadFileWithWindowsCommandTag() throws Exception {
        commandsFile("commands:\n"
                + "- !!com.mucommander.desktop.windows.WindowsCmdCommand\n"
                + "  alias: tagged\n"
                + "  command: cmd /c start \"\" \"$f\"\n"
                + "  displayName: tagged\n"
                + "  type: SYSTEM_COMMAND\n"
                + "- value: notepad $f\n"
                + "  display: Notepad\n"
                + "  alias: notepad\n"
                + "  type: NORMAL_COMMAND\n");

        CommandManager.loadCommands();

        assertEquals(CommandManager.getCommandForAlias("tagged"),
                new Command("tagged", "cmd /c start \"\" \"$f\"", CommandType.SYSTEM_COMMAND));
        assertEquals(CommandManager.getCommandForAlias("notepad"),
                new Command("notepad", "notepad $f", CommandType.NORMAL_COMMAND, "Notepad"));
    }

    @Test
    public void testLoadedFileOpenerIsUsedByDefault() throws Exception {
        File file = commandsFile("commands:\n"
                + "- value: platform-open $f\n"
                + "  alias: open\n"
                + "  type: SYSTEM_COMMAND\n");
        AbstractFile unassociatedFile = FileFactory.getFile(file.getAbsolutePath());
        Command platformCommand = new PlatformCommand(CommandManager.FILE_OPENER_ALIAS, "platform-open $f");
        CommandManager.registerDefaultCommand(platformCommand);

        // the platform specific instance is kept when the file merely repeats it
        CommandManager.loadCommands();
        assertSame(CommandManager.getCommandForFile(unassociatedFile, false), platformCommand);

        commandsFile("commands:\n"
                + "- value: custom-open $f\n"
                + "  alias: open\n"
                + "  type: SYSTEM_COMMAND\n");
        CommandManager.loadCommands();
        assertEquals(CommandManager.getCommandForFile(unassociatedFile, false),
                new Command(CommandManager.FILE_OPENER_ALIAS, "custom-open $f", CommandType.SYSTEM_COMMAND));
    }
}
