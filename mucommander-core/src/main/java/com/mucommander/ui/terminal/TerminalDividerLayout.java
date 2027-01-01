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
package com.mucommander.ui.terminal;

import javax.swing.JSplitPane;

final class TerminalDividerLayout {

    private TerminalDividerLayout() {
    }

    static int restoredLocation(JSplitPane splitPane, int dividerLocation) {
        // Component minimum sizes do not define the full range of legal divider positions.
        // If a smaller window cannot accommodate the saved position, keep the terminal visible.
        return dividerLocation < collapsedLocation(splitPane)
                ? dividerLocation : splitPane.getMaximumDividerLocation();
    }

    static boolean visibleAfterDividerChange(
            JSplitPane splitPane, int location, boolean wasVisible, boolean userDragged) {
        // Layout changes alone must not undo an explicit hide.
        return (wasVisible || userDragged) && location >= 0 && location < collapsedLocation(splitPane);
    }

    static int collapsedLocation(JSplitPane splitPane) {
        return splitPane.getHeight() - splitPane.getInsets().bottom - splitPane.getDividerSize();
    }
}
