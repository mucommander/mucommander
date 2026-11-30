/*
 * This file is part of muCommander, http://www.mucommander.com
 * Copyright (C) 2014-2016 Oleg Trifonov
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

package com.mucommander.ui.action.impl;

import java.util.Map;

import com.mucommander.commons.file.AbstractFile;
import com.mucommander.desktop.ActionType;
import com.mucommander.ui.action.AbstractActionDescriptor;
import com.mucommander.ui.action.ActionCategory;
import com.mucommander.ui.action.ActionDescriptor;
import com.mucommander.ui.main.MainFrame;
import com.mucommander.ui.main.table.FileTable;
import com.mucommander.ui.main.table.FileTableModel;

/**
 * Calculates sizes for all directories listed in the active panel, regardless of selection.
 * Adapted from trolCommander's ShowFoldersSizeAction by Oleg Trifonov.
 */
public class ShowFoldersSizeAction extends ParentFolderAction {

    public ShowFoldersSizeAction(MainFrame mainFrame, Map<String, Object> properties) {
        super(mainFrame, properties);
    }

    @Override
    protected void toggleEnabledState() {
        // ParentFolderAction disables this action in search results. Re-enable it when
        // returning to a regular location, even if that location has no directories.
        setEnabled(true);
    }

    @Override
    public void performAction() {
        FileTable activeTable = mainFrame.getActiveTable();
        FileTableModel model = (FileTableModel) activeTable.getModel();

        // The model contains the filtered listing, including rows outside the viewport,
        // but excludes the synthetic parent entry (".."). Do not list the folder again.
        for (AbstractFile file : model.getFiles()) {
            if (file != null && file.isDirectory()) {
                // Reuse the single-directory calculation queue: recursive I/O runs in
                // the existing background worker, which also updates the size column.
                model.startDirectorySizeCalculation(activeTable, file);
            }
        }
    }

    @Override
    public ActionDescriptor getDescriptor() {
        return new Descriptor();
    }

    public static class Descriptor extends AbstractActionDescriptor {
        @Override
        public String getId() {
            return ActionType.ShowFoldersSize.getId();
        }

        @Override
        public ActionCategory getCategory() {
            return ActionCategory.VIEW;
        }

        // No default shortcut: the registered action is available in the standard
        // shortcuts preferences, where users can choose their own key combination.
    }
}
