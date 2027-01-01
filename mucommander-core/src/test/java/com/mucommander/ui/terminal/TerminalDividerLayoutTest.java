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

import org.testng.annotations.Test;

import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import java.awt.Dimension;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

public class TerminalDividerLayoutTest {

    @Test
    public void testFullyExpandedDividerPosition() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var splitPane = createSplitPane();
            assertTrue(splitPane.getMinimumDividerLocation() > 0);
            assertEquals(TerminalDividerLayout.restoredLocation(splitPane, 0), 0);
        });
    }

    @Test
    public void testDividerPositionBelowMinimum() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var splitPane = createSplitPane();
            int location = splitPane.getMinimumDividerLocation() - 1;
            assertTrue(location > 0);
            assertEquals(TerminalDividerLayout.restoredLocation(splitPane, location), location);
        });
    }

    @Test
    public void testInteriorDividerPosition() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var splitPane = createSplitPane();
            int location = 250;
            assertEquals(TerminalDividerLayout.restoredLocation(splitPane, location), location);
        });
    }

    @Test
    public void testVisibleDividerPositionBeyondMaximum() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var splitPane = createSplitPane();
            int location = splitPane.getMaximumDividerLocation() + 1;
            assertTrue(location < splitPane.getHeight() - splitPane.getDividerSize());
            assertEquals(TerminalDividerLayout.restoredLocation(splitPane, location), location);
        });
    }

    @Test
    public void testDividerPositionOutsideWindow() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var splitPane = createSplitPane();
            int location = splitPane.getHeight() + 50;
            assertEquals(TerminalDividerLayout.restoredLocation(splitPane, location),
                    splitPane.getMaximumDividerLocation());
        });
    }

    @Test
    public void testHiddenTerminalStaysHiddenAfterResize() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var splitPane = createSplitPane();
            splitPane.setSize(400, 800);
            splitPane.doLayout();
            int location = splitPane.getMaximumDividerLocation();
            assertTrue(location < TerminalDividerLayout.collapsedLocation(splitPane));
            assertFalse(TerminalDividerLayout.visibleAfterDividerChange(
                    splitPane, location, false, false));
        });
    }

    @Test
    public void testUserDragReopensHiddenTerminal() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var splitPane = createSplitPane();
            assertTrue(TerminalDividerLayout.visibleAfterDividerChange(
                    splitPane, 250, false, true));
        });
    }

    @Test
    public void testUserDragCanStillCollapseVisibleTerminal() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var splitPane = createSplitPane();
            int location = TerminalDividerLayout.collapsedLocation(splitPane);
            assertFalse(TerminalDividerLayout.visibleAfterDividerChange(
                    splitPane, location, true, true));
        });
    }

    @Test
    public void testVisibleTerminalRemainsVisibleAfterLayoutChange() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var splitPane = createSplitPane();
            assertTrue(TerminalDividerLayout.visibleAfterDividerChange(
                    splitPane, 250, true, false));
        });
    }

    private static JSplitPane createSplitPane() {
        var top = new JPanel();
        top.setMinimumSize(new Dimension(100, 100));
        var bottom = new JPanel();
        bottom.setMinimumSize(new Dimension(100, 100));
        var splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, top, bottom);
        splitPane.setUI(new BasicSplitPaneUI());
        splitPane.setBorder(null);
        splitPane.setDividerSize(10);
        splitPane.setSize(400, 600);
        splitPane.doLayout();
        return splitPane;
    }
}
