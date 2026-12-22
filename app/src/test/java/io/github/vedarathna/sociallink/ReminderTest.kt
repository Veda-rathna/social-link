package io.github.vedarathna.sociallink

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.widget.WidgetModel
import io.github.vedarathna.sociallink.widget.widgetModel
import io.github.vedarathna.sociallink.work.Background
import io.github.vedarathna.sociallink.work.alarmTime
import io.github.vedarathna.sociallink.work.buildSummary
import io.github.vedarathna.sociallink.work.nextSummary
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
class ReminderTest {
    private val data by lazy { testContainer(FakeApi(Sample.items())).repo.snapshot.value!! }
    private val empty by lazy { testContainer(FakeApi()).repo.snapshot.value!! }
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(h: Int, m: Int, day: Int = 22) = ZonedDateTime.of(2026, 12, day, h, m, 0, 0, zone)
    private fun ms(t: ZonedDateTime) = t.toInstant().toEpochMilli()

    @Test fun summaryNamesBirthdaysAndTheMostOverduePerson() {
        val s = buildSummary(Rules(data, TODAY))!!
        assertTrue("Today is Selvi Raman's birthday" in s.lines)
        assertTrue("Today: Dinner with friends at 18:30" in s.lines)
        assertEquals(listOf("selvi"), s.birthdays.map { it.contact.id })
        assertEquals(Rules(data, TODAY).toCatchUp().first().contact.id, s.person!!.contact.id)
    }

    @Test fun nothingDueMeansNoNotification() = assertNull(buildSummary(Rules(empty, TODAY)))

    @Test fun nextAlarmIsTodayOrTomorrow() {
        assertEquals(at(8, 0), nextSummary(at(7, 59), 480))
        assertEquals(at(8, 0, 23), nextSummary(at(8, 0), 480))
        assertEquals(at(8, 0, 23), nextSummary(at(21, 0), 480))
    }

    @Test fun aLateAlarmIsNotPushedToTomorrow() {
        assertEquals(ms(at(8, 0)), alarmTime(at(8, 20), 480, ms(at(8, 0))))
        assertEquals(ms(at(8, 0, 23)), alarmTime(at(12, 0), 480, ms(at(8, 0))))
        assertEquals(ms(at(9, 0)), alarmTime(at(8, 20), 540, ms(at(8, 0))))
        assertEquals(ms(at(8, 0, 23)), alarmTime(at(8, 20), 480, null))
    }

    @Test fun widgetShowsTwoRowsAndTheRest() {
        val m = widgetModel(data, TODAY, true, 2) as WidgetModel.Due
        val all = Rules(data, TODAY).todayList().size
        assertEquals(2, m.rows.size); assertEquals(all - 2, m.more)
        assertTrue(m.rows[0].item is TodayItem.Date && m.rows[0].wish && !m.rows[0].call)
        assertEquals(1, m.counts.birthdays)
    }

    @Test fun widgetHidesNamesWhenSignedOut() = assertEquals(WidgetModel.SignedOut, widgetModel(data, TODAY, false, 2))

    @Test fun widgetWithNothingDue() = assertNull((widgetModel(empty, TODAY, true, 2) as WidgetModel.Clear).next)

    @Test fun backgroundCallsAreSafeOutsideTheApp() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        Background.start(c); Background.dataChanged(c); Background.synced(c); Background.settingsChanged(c); Background.sendTest(c)
    }
}
