package io.github.vedarathna.sociallink.ui.nav

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation3.runtime.NavKey
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclassesOfSealed
import androidx.savedstate.serialization.SavedStateConfiguration
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.data.Done
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.rules.ContactCard
import io.github.vedarathna.sociallink.rules.Rules
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf

/** Every screen in the app. Only ids are kept here; screens read the record from the snapshot. */
@Serializable sealed interface Route : NavKey {
    @Serializable data object Today : Route
    @Serializable data object People : Route
    @Serializable data object Calendar : Route
    @Serializable data object More : Route

    @Serializable data class Due(val filter: String = "all") : Route
    @Serializable data class Person(val id: String) : Route
    /** [id] null = a new person. [scan] starts with reading a visiting card, and [card] fills in a contact that was shared. */
    @Serializable data class EditPerson(val id: String? = null, val scan: Boolean = false, val card: ContactCard? = null) : Route
    /** [photoKey] is a new photo from holdPhoto. */
    @Serializable data class EditMemory(val personId: String, val id: String? = null, val photoKey: String? = null) : Route
    @Serializable data class LinkPeople(val personId: String) : Route
    /** [focus] is the person to start at. */
    @Serializable data class FamilyTree(val focus: String? = null) : Route
    /** [id] null = a new event, for the circle [circleId] when there is one. */
    @Serializable data class EditEvent(val id: String? = null, val date: String? = null, val people: List<String> = emptyList(), val circleId: String? = null) : Route
    /** A new reminder. An existing one is opened with [EditEvent]. */
    @Serializable data class EditReminder(val people: List<String> = emptyList()) : Route
    @Serializable data object Circles : Route
    @Serializable data class CircleDetail(val id: String) : Route
    @Serializable data class EditCircle(val id: String? = null) : Route
    @Serializable data object History : Route
    /** Choosing people, and photos, from the phone's contacts. */
    @Serializable data object ImportContacts : Route
    /** Choosing people from a list exported by LinkedIn or another app. */
    @Serializable data object ImportFile : Route
    @Serializable data object Appearance : Route
    @Serializable data object ReminderSettings : Route
    @Serializable data object CategorySettings : Route
    @Serializable data object CalendarSettings : Route
    @Serializable data object ContactSettings : Route
    /** Working together with Lifora. [files] = the two files that came with a link from Lifora. */
    @Serializable data class Together(val files: List<String> = emptyList()) : Route
    /** Who the people in Lifora are here. */
    @Serializable data object TogetherPeople : Route
    /** Google Drive and the backup file. */
    @Serializable data object YourData : Route
    /** People who may be there twice. */
    @Serializable data object Duplicates : Route
    @Serializable data class YearReview(val year: Int) : Route
    /** The PIN. */
    @Serializable data object Lock : Route
    @Serializable data object Help : Route
    @Serializable data object About : Route
}

/** Keeps the open screens while the system has closed the app. */
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
internal val keepRoutes = SavedStateConfiguration { serializersModule = SerializersModule { polymorphic(NavKey::class) { subclassesOfSealed<Route>() } } }

/** What the "log a talk" sheet opens with. [editId] = change an existing entry. */
data class LogRequest(val people: List<String> = emptyList(), val type: String = "call", val missed: Boolean = false, val editId: String? = null,
    /** When and what it was, for a meeting from the calendar. */
    val date: LocalDate? = null, val time: String? = null, val note: String = "",
    /** The day of a next step, for a new entry. */
    val next: LocalDate? = null)

/** Moves between screens and shows short messages. Get it with LocalNav.current. */
class Nav(private val stack: MutableList<NavKey>) {
    var logRequest by mutableStateOf<LogRequest?>(null)
        private set
    /** The person a new note is about. "" = not chosen yet, null = the note sheet is closed. */
    var notePerson by mutableStateOf<String?>(null)
        private set
    /** What a new note starts with, when it was shared from another app. */
    var noteText = ""
        private set
    /** The person whose quick menu is open. */
    var quick by mutableStateOf<String?>(null)
    /** The people whose "before you talk" card is open. */
    var brief by mutableStateOf<List<String>>(emptyList())
    /** The person a message is being written to, and the key of the date it is for, empty for just saying hello. */
    var wish by mutableStateOf<Pair<String, String>?>(null)
    /** The person a sentence is being written about, "" for nobody yet, or null when it is closed. */
    var sentence by mutableStateOf<String?>(null)
    var addMenuOpen by mutableStateOf(false)
    /** Counts taps on the tab that is already open. Its list then goes back to the top. */
    var topTaps by mutableIntStateOf(0)
        private set
    /** Counts how often searching was asked for from outside the list, for example with a key. */
    var searches by mutableIntStateOf(0)
    /** Where the buttons at the bottom of the screen start, so that a message stays above them. */
    val bottoms = mutableStateMapOf<Any, Float>()
    /** The latest thing to announce in the snackbar, with Undo when the action can be undone. */
    var message by mutableStateOf<Any?>(null)
        private set

    val top: NavKey? get() = stack.lastOrNull()
    /** The screen right under [r], or null. */
    fun under(r: NavKey): NavKey? = stack.getOrNull(stack.lastIndexOf(r) - 1)
    fun open(r: Route) { if (stack.lastOrNull() != r) stack.add(r) }
    /** Replaces the current screen, for example after saving a new person. */
    fun replace(r: Route) { stack.removeAt(stack.lastIndex); stack.add(r) }
    /** Opens [r] from the list [from]. Beside that list it takes the place of what was open there. */
    fun openFrom(from: Route, r: Route) { while (stack.size > 1 && from in stack && stack.last() != from) stack.removeAt(stack.lastIndex); open(r) }
    /** True when [r] is open, also under something else. */
    fun isOpen(r: Route) = r in stack
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** Leaves every screen about a deleted record. */
    fun closeAll(match: (NavKey) -> Boolean) { stack.removeAll { it != Route.Today && match(it) } }
    fun tab(r: Route) { stack.removeAll { it != Route.Today }; if (stack.isEmpty()) stack.add(Route.Today); if (r != Route.Today) stack.add(r) }
    /** The same as [tab], and back to the top when it is already open. */
    fun tapTab(r: Route) { if (top == r) topTaps++ else tab(r) }
    fun log(r: LogRequest) { logRequest = r }
    fun closeLog() { logRequest = null }
    fun note(personId: String? = null, text: String = "") { noteText = text; notePerson = personId ?: "" }
    /** Puts a text on the clipboard. */
    var copy: (String) -> Unit = {}
    fun closeNote() { notePerson = null }
    fun say(d: Done) { message = d }
    fun say(text: String) { message = text }
    /** Does nothing when a newer message has taken its place. */
    fun messageShown(m: Any) { if (message === m) message = null }
}

val LocalNav = staticCompositionLocalOf<Nav> { error("No Nav") }
val LocalApp = staticCompositionLocalOf<AppContainer> { error("No AppContainer") }
/** The current data. Changes after every save, so reading it here keeps a screen up to date. */
val LocalData = compositionLocalOf<Snapshot> { error("No data") }
val LocalRules = compositionLocalOf<Rules> { error("No rules") }
val LocalPhone = compositionLocalOf { PhoneSettings() }
