package io.github.vedarathna.sociallink.desktop

import io.github.vedarathna.sociallink.data.deviceWord
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.ui.kit.Wording
import org.jetbrains.compose.resources.StringResource

/** Texts that fit a computer where the usual ones speak of a phone. A [mac] can call through an iPhone and has a Command key. */
fun useComputerWords(mac: Boolean = Os.current == Os.MAC) {
    deviceWord = "computer"
    val calling: Map<StringResource, StringResource> = if (mac) mapOf(Res.string.w_key_ctrl to Res.string.w_key_command)
    else mapOf(Res.string.call to Res.string.w_call, Res.string.call_name to Res.string.w_call_name)
    Wording.texts = calling + mapOf<StringResource, StringResource>(
        Res.string.no_app to Res.string.w_no_app, Res.string.step_remind_text to Res.string.w_step_remind_text, Res.string.more_saved to Res.string.w_more_saved,
        Res.string.more_saved_phone to Res.string.w_more_saved_phone, Res.string.cat_explain to Res.string.w_cat_explain,
        Res.string.theme_system to Res.string.w_theme_system, Res.string.look_note to Res.string.w_look_note, Res.string.family_hint to Res.string.w_family_hint,
        Res.string.rem_off to Res.string.w_rem_off, Res.string.wipe_text to Res.string.w_wipe_text, Res.string.photo_gallery to Res.string.w_photo_gallery,
        Res.string.photo_contacts_denied to Res.string.w_photo_contacts_denied, Res.string.import_title to Res.string.w_import_title,
        Res.string.import_detail to Res.string.w_import_detail, Res.string.import_ask to Res.string.w_import_ask,
        Res.string.import_ask_text to Res.string.w_import_ask_text, Res.string.import_allow to Res.string.w_import_allow,
        Res.string.import_none_text to Res.string.w_import_none_text, Res.string.csync_detail to Res.string.w_csync_detail,
        Res.string.gcal_note to Res.string.w_gcal_note, Res.string.gcal_none to Res.string.w_gcal_none, Res.string.gcal_none_text to Res.string.w_gcal_none_text,
        Res.string.drive_connect_text to Res.string.w_drive_connect_text, Res.string.drive_without_text to Res.string.w_drive_without_text,
        Res.string.drive_off to Res.string.w_drive_off, Res.string.drive_off_text to Res.string.w_drive_off_text,
        Res.string.drive_again_text to Res.string.w_drive_again_text, Res.string.drive_leave_text to Res.string.w_drive_leave_text,
        Res.string.drive_clear to Res.string.w_drive_clear, Res.string.drive_clear_detail to Res.string.w_drive_clear_detail,
        Res.string.drive_clear_title to Res.string.w_drive_clear_title, Res.string.drive_clear_yes to Res.string.w_drive_clear_yes,
        Res.string.about_private_text to Res.string.w_about_private_text, Res.string.help_a_remind to Res.string.w_help_a_remind,
        Res.string.help_a_reminder to Res.string.w_help_a_reminder, Res.string.help_a_offline to Res.string.w_help_a_offline,
        Res.string.help_a_family to Res.string.w_help_a_family, Res.string.help_a_private to Res.string.w_help_a_private,
        Res.string.help_a_quick to Res.string.w_help_a_quick, Res.string.help_a_gcal to Res.string.w_help_a_gcal, Res.string.help_a_csync to Res.string.w_help_a_csync,
        Res.string.lock_note to Res.string.w_lock_note, Res.string.say_example to Res.string.w_say_example,
    )
}
