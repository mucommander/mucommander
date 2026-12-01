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

package com.mucommander.ui.main.commandbar;

import java.awt.Dimension;

import com.mucommander.ui.action.ActionId;
import com.mucommander.ui.action.ActionProperties;
import com.mucommander.ui.icon.IconManager;
import com.mucommander.ui.main.MainFrame;
import com.mucommander.ui.theme.UIScaling;

/**
 * CommandBarButton that used for display purpose only
 * 
 * @author Arik Hadas
 */
public class CommandBarButtonForDisplay extends CommandBarButton {
	
	/** Unscaled preferred size of display button */
	public static final Dimension PREFERRED_SIZE = new Dimension(130, 30);

	/**
	 * Returns the preferred size of display buttons, scaled to the current UI scale.
	 * <p>
	 * The size is computed on each call rather than kept in a static field, so that buttons and
	 * layout calculations use the UI scale in effect when they are created.
	 * </p>
	 */
	public static Dimension getScaledPreferredSize() {
		return UIScaling.scale(PREFERRED_SIZE);
	}

	public static CommandBarButtonForDisplay create(ActionId actionId) {
		return actionId == null ? null : new CommandBarButtonForDisplay(actionId);
	}

	private CommandBarButtonForDisplay(ActionId actionId) {
		super(actionId, null);
		setEnabled(true);
		setPreferredSize(getScaledPreferredSize());
	}
	
	@Override
    public void setButtonAction(ActionId actionId, MainFrame mainFrame) {
        // Use the action's label as the button's label
        String label = ActionProperties.getActionLabel(actionId);
        setText(label);

        // Set the button's tooltip to the action's tooltip if it has one,
        // to the action's label otherwise (the label may be too long for being displayed fully)
        String tooltipText = ActionProperties.getActionTooltip(actionId);
        setToolTipText(tooltipText==null?label:tooltipText);

        setIcon(IconManager.getScaledIcon(ActionProperties.getActionIcon(actionId), scaleFactor));
	}
}
