package io.github.vedarathna.sociallink.ui.nav

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.data.Done
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.rules.Rules

/** Every screen in the app. Only ids are kept here; screens read the record from the snapshot. */
@Serializable sealed interface Route : NavKey {
    @Serializable data object Today : Route
    @Serializable data object People : Route
    @Serializable data object Calendar : Route
    @Serializable data object More : Route

    @Serializable data class Due(val filter: String = "all") : Route
    @Serializable data class Person(val id: String) : Route
    /** [id] null = a new person. [scan] starts with reading a visiting card. */
    @Serializable data class EditPerson(val id: String? = null, val scan: Boolean = false) : Route
    @Serializable data class EditMemory(val personId: String, val id: String? = null) : Route
    @Serializable data class LinkPeople(val personId: String) : Route
    /** [focus] is the person to start at. */
    @Serializable data class FamilyTree(val focus: String? = null) : Route
    /** [id] null = a new event. [ownerId] and [circleId] are set for an event in a circle shared with this account. */
    @Serializable data class EditEvent(val id: String? = null, val date: String? = null, val people: List<String> = emptyList(), val ownerId: String? = null, val circleId: String? = null) : Route
    /** A new reminder. An existing one is opened with [EditEvent]. */
    @Serializable data class EditReminder(val people: List<String> = emptyList()) : Route
    @Serializable data object Circles : Route
    @Serializable data class CircleDetail(val id: String) : Route
    @Serializable data class SharedCircleDetail(val ownerId: String, val id: String) : Route
    @Serializable data class EditCircle(val id: String? = null) : Route
    @Serializable data object History : Route
    /** Choosing people, and photos, from the phone's contacts. */
    @Serializable data object ImportContacts : Route
    @Serializable data object Appearance : Route
    @Serializable data object ReminderSettings : Route
    @Serializable data object CategorySettings : Route
    @Serializable data object Account : Route
    @Serializable data object Backup : Route
    @Serializable data object Help : Route
    @Serializable data object About : Route
}

/** What the "log a talk" sheet opens with. [editId] = change an existing entry. */
data class LogRequest(val people: List<String> = emptyList(), val type: String = "call", val missed: Boolean = false, val editId: String? = null)

/** Moves between screens and shows short messages. Get it with LocalNav.current. */
class Nav(private val stack: MutableList<NavKey>) {
    var logRequest by mutableStateOf<LogRequest?>(null)
        private set
    /** The person a new note is about. "" = not chosen yet, null = the note sheet is closed. */
    var notePerson by mutableStateOf<String?>(null)
        private set
    var addMenuOpen by mutableStateOf(false)
    /** The latest thing to announce in the snackbar, with Undo when the action can be undone. */
    var message by mutableStateOf<Any?>(null)
        private set

    val top: NavKey? get() = stack.lastOrNull()
    fun open(r: Route) { if (stack.lastOrNull() != r) stack.add(r) }
    /** Replaces the current screen, for example after saving a new person. */
    fun replace(r: Route) { stack.removeAt(stack.lastIndex); stack.add(r) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** Leaves every screen about a deleted record. */
    fun closeAll(match: (NavKey) -> Boolean) { stack.removeAll { it != Route.Today && match(it) } }
    fun tab(r: Route) { stack.removeAll { it != Route.Today }; if (stack.isEmpty()) stack.add(Route.Today); if (r != Route.Today) stack.add(r) }
    fun log(r: LogRequest) { logRequest = r }
    fun closeLog() { logRequest = null }
    fun note(personId: String? = null) { notePerson = personId ?: "" }
    fun closeNote() { notePerson = null }
    fun say(d: Done) { message = d }
    fun say(text: String) { message = text }
    fun messageShown() { message = null }
}

val LocalNav = staticCompositionLocalOf<Nav> { error("No Nav") }
val LocalApp = staticCompositionLocalOf<AppContainer> { error("No AppContainer") }
/** The current data. Changes after every save, so reading it here keeps a screen up to date. */
val LocalData = compositionLocalOf<Snapshot> { error("No data") }
val LocalRules = compositionLocalOf<Rules> { error("No rules") }
val LocalPhone = compositionLocalOf { PhoneSettings() }
