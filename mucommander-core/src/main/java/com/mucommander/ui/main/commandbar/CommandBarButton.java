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
import java.awt.Insets;

import com.mucommander.commons.conf.ConfigurationEvent;
import com.mucommander.commons.conf.ConfigurationListener;
import com.mucommander.commons.runtime.OsFamily;
import com.mucommander.conf.MuConfigurations;
import com.mucommander.conf.MuPreference;
import com.mucommander.conf.MuPreferences;
import com.mucommander.ui.action.ActionId;
import com.mucommander.ui.action.ActionManager;
import com.mucommander.ui.action.MuAction;
import com.mucommander.ui.button.NonFocusableButton;
import com.mucommander.ui.icon.IconManager;
import com.mucommander.ui.main.MainFrame;
import com.mucommander.ui.theme.UIScaling;

/**
 * Button that located in command-bar.
 * Button in command-bar are associated with an MuAction and could have an alternative action,
 * i.e an action that would replace the regular button's action when a modifier key is pressed.
 * 
 * @author Arik Hadas
 */
public class CommandBarButton extends NonFocusableButton implements ConfigurationListener {

	/** ID of the button's action */
	private ActionId actionId;

	/** Whether the constructor has completed */
	private boolean initialized;
	
	/** Current icon scale factor */
    // The math.max(1.0f, ...) part is to workaround a bug which cause(d) this value to be set to 0.0 in the configuration file.
    protected static float scaleFactor = Math.max(1.0f, MuConfigurations.getPreferences().getVariable(MuPreference.COMMAND_BAR_ICON_SCALE,
                                                                        MuPreferences.DEFAULT_COMMAND_BAR_ICON_SCALE));
	
    public static CommandBarButton create(ActionId actionId, MainFrame mainFrame) {
		return actionId == null ? null : new CommandBarButton(actionId, mainFrame);
	}
	
	protected CommandBarButton(ActionId actionId, MainFrame mainFrame) {
        if(OsFamily.MAC_OS.isCurrent()) {
            putClientProperty("JComponent.sizeVariant", "small");
            putClientProperty("JButton.buttonType", "textured");
        }
        else {
            applyMargin();
        }

        this.actionId = actionId;

        setButtonAction(actionId, mainFrame);

        applyMinimumSize();
        initialized = true;
        
        // Listen to configuration changes to reload command bar buttons when icon size has changed
        MuConfigurations.addPreferencesListener(this);
	}
	
	/**
     * Applies the current UI scale again to this button's margin, icon and minimum size, which are calculated when
     * the button is created. The action's icon must have been reloaded first.
     */
	public void refreshScale() {
        if(!OsFamily.MAC_OS.isCurrent())
            applyMargin();

        MuAction action = (MuAction) getAction();
        if(action != null && action.getIcon() != null)
            setIcon(scaleFactor!=1.0f ? IconManager.getScaledIcon(action.getIcon(), scaleFactor) : action.getIcon());

        applyMinimumSize();
	}

    /**
     * Sets the margin, which the look &amp; feel may scale itself or not, so it depends on the look &amp; feel in use.
     */
    private void applyMargin() {
        setMargin(UIScaling.scaleLookAndFeelMargin(new Insets(3,4,3,4)));
    }

    /**
     * Sets the minimum size, whose height is the preferred height, which depends on the margin and on the look &amp; feel.
     */
    private void applyMinimumSize() {
        // For Mac OS X whose default minimum width for buttons is enormous
        setMinimumSize(null);
        setMinimumSize(new Dimension(UIScaling.scale(40), (int) getPreferredSize().getHeight()));
    }

    /**
     * Applies the margin and the minimum size again once the look &amp; feel's UI is installed on this button: they
     * depend on the look &amp; feel, which has changed.
     */
    @Override
    public void updateUI() {
        super.updateUI();

        // Also called by the superclass' constructor, before this button is initialized
        if(initialized) {
            if(!OsFamily.MAC_OS.isCurrent())
                applyMargin();
            applyMinimumSize();
        }
    }

	/**
     * Sets the given button's action, custom label showing the accelerator and icon taking into account the scale factor.
     */
	public void setButtonAction(ActionId actionId, MainFrame mainFrame) {
    	MuAction action = ActionManager.getActionInstance(actionId, mainFrame);
    	
    	setAction(action);
    	
    	// Scale icon if scale factor is different from 1.0
    	if(scaleFactor!=1.0f)
    	    setIcon(IconManager.getScaledIcon(action.getIcon(), scaleFactor));
	}

	@Override
	public void setText(String text) {
	    MuAction action = (MuAction) getAction();
	    // Append the action's shortcut to the button's label
	    if (action != null && action.getAcceleratorText() != null)
	        text += " [" + action.getAcceleratorText() + ']';
	    super.setText(text);
	}

    /**
     * Return the id of the button's action
     * 
     * @return id of the button's action
     */
    public ActionId getActionId() {
    	return actionId;
    }
    
    ///////////////////////////////////
    // ConfigurationListener methods //
    ///////////////////////////////////

    /**
     * Listens to certain configuration variables.
     */
    public void configurationChanged(ConfigurationEvent event) {
        String var = event.getVariable();

        // Reload butons icon if the icon scale factor has changed
        if (var.equals(MuPreferences.COMMAND_BAR_ICON_SCALE)) {
            scaleFactor = event.getFloatValue();

            // Change the button's icon but NOT the action's icon which has to remain in its original non-scaled size
            setIcon(IconManager.getScaledIcon(((MuAction) getAction()).getIcon(), scaleFactor));
        }
    }
}
