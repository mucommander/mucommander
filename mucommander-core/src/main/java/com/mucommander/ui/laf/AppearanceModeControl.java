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

package com.mucommander.ui.laf;

import java.awt.Component;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.plaf.basic.BasicComboBoxRenderer;

import com.mucommander.commons.runtime.OsFamily;
import com.mucommander.conf.AppearanceMode;
import com.mucommander.translator.Translator;

/**
 * Configures appearance selectors consistently in preferences and initial setup.
 */
public final class AppearanceModeControl {
    private AppearanceModeControl() {
    }

    public static void configure(JComboBox<AppearanceMode> combo, AppearanceMode selected, boolean systemSupported) {
        combo.addItem(AppearanceMode.LIGHT);
        combo.addItem(AppearanceMode.DARK);
        if (systemSupported || selected == AppearanceMode.SYSTEM) {
            combo.addItem(AppearanceMode.SYSTEM);
        }
        combo.setSelectedItem(selected);
        if (!systemSupported && selected == AppearanceMode.SYSTEM) {
            combo.setToolTipText(Translator.get("prefs_dialog.appearance_mode.system_unavailable"));
            combo.addActionListener(event -> {
                if (combo.getSelectedItem() != AppearanceMode.SYSTEM
                        && combo.getItemCount() > 2) {
                    combo.removeItem(AppearanceMode.SYSTEM);
                    combo.setToolTipText(null);
                }
            });
        } else if (OsFamily.WINDOWS.isCurrent()) {
            combo.setToolTipText(Translator.get("prefs_dialog.appearance_mode.windows_titlebar"));
        }
        if (AquaDarkMode.hasExplicitOverride()) {
            combo.setEnabled(false);
            combo.setToolTipText(Translator.get("prefs_dialog.appearance_mode.override"));
        }
        combo.setRenderer(new BasicComboBoxRenderer() {
            @Override
            public Component getListCellRendererComponent(JList list, Object value, int index, boolean isSelected,
                    boolean cellHasFocus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof AppearanceMode) {
                    switch ((AppearanceMode) value) {
                        case DARK:
                            label.setText(Translator.get("prefs_dialog.appearance_mode.dark"));
                            break;
                        case SYSTEM:
                            label.setText(Translator.get("prefs_dialog.appearance_mode.system"));
                            break;
                        default:
                            label.setText(Translator.get("prefs_dialog.appearance_mode.light"));
                    }
                }
                return label;
            }
        });
    }
}
