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

package com.mucommander.ui.chooser;

import com.mucommander.commons.util.ui.layout.YBoxPanel;
import com.mucommander.translator.Translator;
import com.mucommander.ui.theme.UIScaling;

import javax.swing.Box;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.WeakHashMap;

/**
 * Component used to let users choose a font.
 * @author Nicolas Rinaudo
 */
public class FontChooser extends YBoxPanel implements ActionListener {
    // - Class fields -----------------------------------------------------------
    // --------------------------------------------------------------------------
    /** Legal font sizes. */
    private final static int FONT_SIZES[] = {8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 20, 22, 24, 28};



    // - Instance fields --------------------------------------------------------
    // --------------------------------------------------------------------------
    /** Lists all the available font families. */
    private JComboBox<String>   families;
    /** Lists all the legal font sizes. */
    private JComboBox<String>   sizes;
    /** Whether or not the font should be italic. */
    private JCheckBox   italic;
    /** Whether or not the font should be bold. */
    private JCheckBox   bold;
    /** Used to display a preview of the current font. */
    private JLabel      preview;
    /** Currently selected font. */
    private Font        font;
    /** List of all registered state change listeners. */
    private WeakHashMap<ChangeListener, ?> listeners = new WeakHashMap<ChangeListener, Object>();


    // - Initialisation ---------------------------------------------------------
    // --------------------------------------------------------------------------
    /**
     * Creates a new FontChooser with the specified selection.
     * @param selection font that should be pre-selected.
     */
    public FontChooser(Font selection) {
        super();
        initUI(selection);
    }

    /**
     * Initialises the font chooser's UI.
     * @param selection default font selection (ignored if <code>null</code>).
     */
    private void initUI(Font selection) {
        String[] familyNames;   // Contains all the available family names.
        int      selectedIndex; // Default selection in combo box.
        JPanel   panel;         // Temporary panel.

        // Initialises the chooser's alignement.
        setAlignmentX(LEFT_ALIGNMENT);

        // Font families.
        families      = new JComboBox<>();
        familyNames   = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        selectedIndex = 0;
        for(int i = 0; i < familyNames.length; i++) {
            families.addItem(familyNames[i]);
            if(selection.getFamily().equalsIgnoreCase(familyNames[i]))
                selectedIndex = i;
        }
        families.setSelectedIndex(selectedIndex);
        families.addActionListener(this);

        // Adds the font families to the component.
        panel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        panel.add(families);
        add(panel);

        // Font sizes.
        sizes = new JComboBox<>();
        for (int fontSize : FONT_SIZES)
            sizes.addItem(Integer.toString(fontSize));
        sizes.setSelectedItem(Integer.toString(selection.getSize()));
        sizes.addActionListener(this);

        // Font styles.
        bold = new JCheckBox(Translator.get("font_chooser.font_bold"));
        italic = new JCheckBox(Translator.get("font_chooser.font_italic"));
        bold.setSelected(selection.isBold());
        bold.addActionListener(this);
        italic.setSelected(selection.isItalic());
        italic.addActionListener(this);

        // Adds the font size and styles to the component.
        panel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        panel.add(new JLabel(Translator.get("font_chooser.font_size")+": "));
        panel.add(sizes);
        panel.add(Box.createRigidArea(new Dimension(10, 0)));
        panel.add(bold);
        panel.add(italic);
        add(panel);

        // Initialises the current font.
        font = selection;

        // Creates the preview panel.
        panel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        panel.add(new JLabel(Translator.get("preview")+": "));
        preview = new JLabel("aBcDeFgHiJkLmNoPqRsTuVwXyZ");
        updatePreview();
        panel.add(preview);
        add(panel);
    }



    // - Content access ---------------------------------------------------------
    // --------------------------------------------------------------------------
    /**
     * Creates a font from the current selection.
     * @return the font described by the current selection.
     */
    private Font createFont() {
        return new Font((String)families.getSelectedItem(),
                        (bold.isSelected() ? Font.BOLD : 0) | (italic.isSelected() ? Font.ITALIC : 0),
                        Integer.parseInt((String)sizes.getSelectedItem()));
    }

    /**
     * Returns the font currently selected in the chooser.
     * @return the font currently selected in the chooser.
     */
    public Font getCurrentFont() {return font;}



    // - Listener code ----------------------------------------------------------
    // --------------------------------------------------------------------------
    /**
     * Updates the preview panel.
     */
    private void updatePreview() {
        // The selected font is kept in logical size; scaling is applied to the preview only.
        preview.setFont(UIScaling.scale(font));
        preview.repaint();
    }

    @Override
    public void updateUI() {
        super.updateUI();
        if (preview != null && font != null) {
            // Recompute displayed font from unchanged logical selection on L&F/scale change
            updatePreview();
        }
    }

    /**
     * Recomputes the preview font from the unchanged logical selection.
     * Called on UI scale changes without marking the theme as edited.
     */
    public void refreshPreviewFont() {
        if (preview != null && font != null)
            updatePreview();
    }

    /**
     * Called when the font description has been changed.
     */
    public void actionPerformed(ActionEvent e) {
        font = createFont();
        updatePreview();

        // Notifies listeners.
        ChangeEvent event = new ChangeEvent(this);
        for (ChangeListener listener : listeners.keySet())
            listener.stateChanged(event);
    }



    // - State changing code ----------------------------------------------------
    // --------------------------------------------------------------------------
    /**
     * Registers the specified object as a change listener.
     */
    public void addChangeListener(ChangeListener listener) {
        listeners.put(listener, null);
    }

    /**
     * Un-registers the specified object as a change listener.
     */
    public void removeChangeListener(ChangeListener listener) {
        listeners.remove(listener);
    }

}
