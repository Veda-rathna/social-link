package io.github.vedarathna.sociallink.ios

import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.ui.kit.Wording

/** Puts the iPhone's own texts in place of those that speak of Android. */
internal fun useIosWording() {
    Wording.texts = mapOf(
        Res.string.photo_gallery to Res.string.ios_photos,
        Res.string.import_ask_text to Res.string.ios_import_ask,
        Res.string.import_refused to Res.string.ios_import_refused,
        Res.string.gcal_title to Res.string.ios_calendar,
        Res.string.gcal_add_detail to Res.string.ios_calendar_add,
        Res.string.gcal_note to Res.string.ios_calendar_note,
        Res.string.gcal_none_text to Res.string.ios_calendar_none,
        Res.string.gcal_refused to Res.string.ios_calendar_refused,
        Res.string.help_a_gcal to Res.string.ios_help_calendar,
        Res.string.help_a_remind to Res.string.ios_help_remind,
        Res.string.help_a_widget to Res.string.ios_help_widget,
        Res.string.look_note to Res.string.ios_look_note,
    )
}
