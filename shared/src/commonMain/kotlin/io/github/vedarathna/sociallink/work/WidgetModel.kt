package io.github.vedarathna.sociallink.work

import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.ui.today.Counts
import io.github.vedarathna.sociallink.ui.today.counts
import io.github.vedarathna.sociallink.ui.today.personOf
import kotlinx.datetime.LocalDate

/** What the widget shows. No Android code, so it can be tested quickly. */
sealed interface WidgetModel {
    /** No names are shown. */
    data object NotStarted : WidgetModel
    /** [next] is the next date or event, when there is one. */
    class Clear(val next: TodayItem?) : WidgetModel
    class Due(val counts: Counts, val rows: List<WidgetRow>, val more: Int) : WidgetModel
}

/** [call] or [wish] says which button the row has; [contact] is who it acts on. */
class WidgetRow(val item: TodayItem, val contact: Contact?, val call: Boolean, val wish: Boolean)

fun widgetModel(data: Snapshot, today: LocalDate, started: Boolean, maxRows: Int): WidgetModel {
    if (!started) return WidgetModel.NotStarted
    val rules = Rules(data, today)
    val list = rules.todayList()
    if (list.isEmpty()) return WidgetModel.Clear(rules.comingUp(366).firstOrNull())
    val rows = list.take(maxRows).map { item ->
        val c = personOf(data, item)
        val phone = c != null && c.phone.isNotBlank()
        val wish = phone && item is TodayItem.Date
        WidgetRow(item, c, call = phone && !wish, wish = wish)
    }
    return WidgetModel.Due(counts(list), rows, list.size - rows.size)
}
