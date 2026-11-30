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

package com.mucommander.conf;

import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 
 * @author Arik Hadas
 */
public enum MuPreference {
    CHECK_FOR_UPDATE(MuPreferences.CHECK_FOR_UPDATE),
    DATE_FORMAT(MuPreferences.DATE_FORMAT),
    DATE_SEPARATOR(MuPreferences.DATE_SEPARATOR),
    TIME_FORMAT(MuPreferences.TIME_FORMAT),
    LANGUAGE(MuPreferences.LANGUAGE),
    FILENAME_LOCALE(MuPreferences.FILENAME_LOCALE),
    DISPLAY_COMPACT_FILE_SIZE(MuPreferences.DISPLAY_COMPACT_FILE_SIZE),
    CONFIRM_ON_QUIT(MuPreferences.CONFIRM_ON_QUIT),
    SHOW_SPLASH_SCREEN(MuPreferences.SHOW_SPLASH_SCREEN),
    SHOW_KEYBOARD_HINTS(MuPreferences.SHOW_KEYBOARD_HINTS),
    LOOK_AND_FEEL(MuPreferences.LOOK_AND_FEEL),
    CUSTOM_LOOK_AND_FEELS(MuPreferences.CUSTOM_LOOK_AND_FEELS),
    APPEARANCE_MODE(MuPreferences.APPEARANCE_MODE),
    ENABLE_SYSTEM_NOTIFICATIONS(MuPreferences.ENABLE_SYSTEM_NOTIFICATIONS),
    PREFERRED_ENCODINGS(MuPreferences.PREFERRED_ENCODINGS),
    LOG_LEVEL(MuPreferences.LOG_LEVEL),
    LOG_BUFFER_SIZE(MuPreferences.LOG_BUFFER_SIZE),
    CUSTOM_SHELL(MuPreferences.CUSTOM_SHELL),
    USE_CUSTOM_SHELL(MuPreferences.USE_CUSTOM_SHELL),
    USE_OPTION_AS_META_KEY(MuPreferences.USE_OPTION_AS_META_KEY),
    SMTP_SERVER(MuPreferences.SMTP_SERVER),
    SMTP_PORT(MuPreferences.SMTP_PORT),
    MAIL_SENDER_NAME(MuPreferences.MAIL_SENDER_NAME),
    MAIL_SENDER_ADDRESS(MuPreferences.MAIL_SENDER_ADDRESS),
    COMMAND_BAR_VISIBLE(MuPreferences.COMMAND_BAR_VISIBLE),
    COMMAND_BAR_ICON_SCALE(MuPreferences.COMMAND_BAR_ICON_SCALE),
    STATUS_BAR_VISIBLE(MuPreferences.STATUS_BAR_VISIBLE),
    TOOLBAR_VISIBLE(MuPreferences.TOOLBAR_VISIBLE),
    TOOLBAR_ICON_SCALE(MuPreferences.TOOLBAR_ICON_SCALE),
    VOLUME_EXCLUDE_REGEXP(MuPreferences.VOLUME_EXCLUDE_REGEXP),
    SHOW_HIDDEN_FILES(MuPreferences.SHOW_HIDDEN_FILES),
    SHOW_DS_STORE_FILES(MuPreferences.SHOW_DS_STORE_FILES),
    SHOW_SYSTEM_FOLDERS(MuPreferences.SHOW_SYSTEM_FOLDERS),
    TABLE_ICON_SCALE(MuPreferences.TABLE_ICON_SCALE),
    AUTO_SIZE_COLUMNS(MuPreferences.AUTO_SIZE_COLUMNS),
    USE_SYSTEM_FILE_ICONS(MuPreferences.USE_SYSTEM_FILE_ICONS),
    SHOW_FOLDERS_FIRST(MuPreferences.SHOW_FOLDERS_FIRST),
    CD_FOLLOWS_SYMLINKS(MuPreferences.CD_FOLLOWS_SYMLINKS),
    USE_SCREEN_MENU_BAR(MuPreferences.USE_SCREEN_MENU_BAR),
    STARTUP_FOLDERS(MuPreferences.STARTUP_FOLDERS),
    LEFT_CUSTOM_FOLDER(MuPreferences.LEFT_CUSTOM_FOLDER),
    RIGHT_CUSTOM_FOLDER(MuPreferences.RIGHT_CUSTOM_FOLDER),
    REFRESH_CHECK_PERIOD(MuPreferences.REFRESH_CHECK_PERIOD),
    WAIT_AFTER_REFRESH(MuPreferences.WAIT_AFTER_REFRESH),
    PROGRESS_DIALOG_EXPANDED(MuPreferences.PROGRESS_DIALOG_EXPANDED),
    PROGRESS_DIALOG_CLOSE_WHEN_FINISHED(MuPreferences.PROGRESS_DIALOG_CLOSE_WHEN_FINISHED),
    THEME_TYPE(MuPreferences.THEME_TYPE),
    THEME_NAME(MuPreferences.THEME_NAME),
    ENABLE_BONJOUR_DISCOVERY(MuPreferences.ENABLE_BONJOUR_DISCOVERY),
    VIEW_ON_ERROR(MuPreferences.VIEW_ON_ERROR),
    LIST_HIDDEN_FILES(MuPreferences.LIST_HIDDEN_FILES),
    SMB_LM_COMPATIBILITY(MuPreferences.SMB_LM_COMPATIBILITY),
    SMB_USE_EXTENDED_SECURITY(MuPreferences.SMB_USE_EXTENDED_SECURITY),
    SHOW_TAB_HEADER(MuPreferences.SHOW_SINGLE_TAB_HEADER),
    SET_DROP_ACTION_TO_COPY(MuPreferences.SET_DROP_ACTION_TO_COPY),
    QUICK_SEARCH_TIMEOUT(MuPreferences.QUICK_SEARCH_TIMEOUT),
    SHOW_PARENT_FOLDER(MuPreferences.SHOW_PARENT_FOLDER),
    FILE_COMPARATOR_USE_LEXICOGRAPHIC_SORT(MuPreferences.FILES_LEXICOGRAPHIC_ORDER),
    ;

    private String label;
    private static Map<String, MuPreference> labelToPreference;

    static {
        labelToPreference = Stream.of(MuPreference.values()).collect(Collectors.toMap(MuPreference::toString, p -> p));
    }

    private MuPreference(String label) {
        this.label = label;
    }

    /**
     * Returns MuPreference for a given label (configuration key).
     * @param label the label aka configuration key
     * @return MuPreference or null of label/key is unknown.
     */
    public static MuPreference getByLabel(String label) {
        return labelToPreference.get(label);
    }

    @Override
    public String toString() {
        return label;
    }

}
