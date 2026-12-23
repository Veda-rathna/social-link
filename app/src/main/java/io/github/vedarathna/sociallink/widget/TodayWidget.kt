package io.github.vedarathna.sociallink.widget

import android.content.Context
import android.content.Intent
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import io.github.vedarathna.sociallink.MainActivity
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.ui.theme.Look
import io.github.vedarathna.sociallink.ui.today.dayMonth
import io.github.vedarathna.sociallink.ui.today.itemDetail
import io.github.vedarathna.sociallink.ui.today.itemTitle
import io.github.vedarathna.sociallink.ui.today.summaryText
import io.github.vedarathna.sociallink.work.ContactActivity
import io.github.vedarathna.sociallink.work.SummaryScheduler
import io.github.vedarathna.sociallink.work.containerOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A widget that is already on screen only redraws when something it reads changes. This is for a new day. */
object WidgetRefresh {
    internal val tick = MutableStateFlow(0)
    fun now() = tick.update { it + 1 }
}

class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = containerOf(context) ?: return
        val first = app.repo.ready()
        val firstPhone = app.repo.phone.first()
        provideContent {
            val data by app.repo.snapshot.collectAsState()
            val phone by app.repo.phone.collectAsState(firstPhone)
            val tick by WidgetRefresh.tick.collectAsState()
            WidgetContent(context, data ?: first, phone, app.today(), tick)
        }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()

    override fun onUpdate(context: Context, appWidgetManager: android.appwidget.AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        SummaryScheduler.scheduleMidnight(context)
    }
}

@Composable
private fun WidgetContent(context: Context, data: Snapshot, phone: PhoneSettings, today: LocalDate, @Suppress("UNUSED_PARAMETER") tick: Int) {
    val look = Look.of(phone.look)
    fun color(pick: (ColorScheme) -> Color) = ColorProvider(pick(look.colors(false, context)), pick(look.colors(true, context)))
    val text = color { it.onSurface }
    val soft = color { it.onSurfaceVariant }
    val size = LocalSize.current
    // A row is about 52 dp; the header and the "more" line need about 64 dp.
    val rows = ((size.height.value - 64) / 52).toInt().coerceIn(1, 6)
    val model = widgetModel(data, today, phone.welcomeDone, rows)
    val open = actionStartActivity(Intent(context, MainActivity::class.java).putExtra(MainActivity.TARGET, "today").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))

    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(color { it.surfaceContainerLow }).cornerRadius(20.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp).clickable(open),
    ) {
        Row(GlanceModifier.fillMaxWidth()) {
            Text(today.format(DateTimeFormatter.ofPattern("EEE d", Locale.getDefault())), style = TextStyle(text, 16.sp, FontWeight.Bold), maxLines = 1)
            if (model is WidgetModel.Due) {
                Spacer(GlanceModifier.width(10.dp))
                Text(summaryText(context, model.counts), GlanceModifier.defaultWeight().padding(top = 2.dp), TextStyle(soft, 13.sp), maxLines = 1)
            }
        }
        when (model) {
            WidgetModel.NotStarted -> Message(context.getString(R.string.widget_start), null, text, soft)
            is WidgetModel.Clear -> Message(
                context.getString(R.string.nothing_title),
                when (val n = model.next) {
                    is TodayItem.Date -> context.getString(R.string.nothing_next, n.item.contact.name, n.item.date.label.lowercase(), dayMonth(n.item.on))
                    is TodayItem.Reminder -> context.getString(R.string.nothing_next_event, n.event.title, dayMonth(n.event.date!!))
                    is TodayItem.Upcoming -> context.getString(R.string.nothing_next_event, n.event.title, dayMonth(n.event.date!!))
                    else -> context.getString(R.string.nothing_ever)
                },
                text, soft,
            )
            is WidgetModel.Due -> {
                model.rows.forEach { row ->
                    // As in the app, someone to call is a full bar in the "time to call" colour.
                    val late = row.item is TodayItem.CatchUp
                    Spacer(GlanceModifier.height(4.dp))
                    Row((if (late) GlanceModifier.background(color { it.tertiaryContainer }).cornerRadius(14.dp).padding(start = 10.dp) else GlanceModifier).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(GlanceModifier.defaultWeight()) {
                            Text(itemTitle(context, data, row.item), style = TextStyle(text, 14.sp, FontWeight.Medium), maxLines = 1)
                            Text(itemDetail(context, today, row.item), style = TextStyle(if (late) color { it.onTertiaryContainer } else soft, 12.sp), maxLines = 1)
                        }
                        val c = row.contact
                        if (c != null && (row.call || row.wish)) {
                            Spacer(GlanceModifier.width(8.dp))
                            Button(
                                context.getString(if (row.wish) R.string.widget_wish else R.string.call),
                                actionStartActivity(if (row.wish) ContactActivity.wish(context, c.id, (row.item as TodayItem.Date).item.date.key) else ContactActivity.call(context, c.id)),
                                GlanceModifier.height(48.dp),
                                colors = ButtonDefaults.buttonColors(color { it.primary }, color { it.onPrimary }),
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (model.more > 0) Text(context.resources.getQuantityString(R.plurals.widget_more, model.more, model.more), GlanceModifier.padding(top = 4.dp), TextStyle(soft, 12.sp), maxLines = 1)
            }
        }
    }
}

@Composable
private fun Message(title: String, detail: String?, text: androidx.glance.unit.ColorProvider, soft: androidx.glance.unit.ColorProvider) {
    Spacer(GlanceModifier.height(12.dp))
    Text(title, style = TextStyle(text, 15.sp, FontWeight.Medium), maxLines = 2)
    if (detail != null) Text(detail, GlanceModifier.padding(top = 4.dp), TextStyle(soft, 13.sp), maxLines = 3)
}
