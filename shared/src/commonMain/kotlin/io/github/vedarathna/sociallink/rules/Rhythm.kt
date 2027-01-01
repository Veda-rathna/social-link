package io.github.vedarathna.sociallink.rules

import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.time.minusYears

/** Talks on this many different days are needed before they say anything about a habit. */
private const val ENOUGH = 5

/** How often the user really talks to [c]: the middle of the gaps in the last year, in days. Null while there are too few talks. */
fun Rules.usualGap(c: Contact): Int? {
    val days = s.interactionsWith(c.id).filter { !it.missed && it.date!! in today.minusYears(1)..today }.map { it.date!! }.distinct().sorted()
    if (days.size < ENOUGH) return null
    val gaps = days.zipWithNext { a, b -> daysBetween(a, b) }.sorted()
    return gaps[gaps.size / 2]
}

/** A goal that fits the real talks better than the one in use, or null when it fits well enough or the user chose to keep theirs. */
fun Rules.betterGoal(c: Contact): Int? {
    val goal = keepDays(c)
    val gap = usualGap(c)?.coerceIn(2, 365) ?: return null
    if (goal <= 0 || c.json["goalKept"]?.toString()?.trim('"') == goal.toString()) return null
    val far = gap * 2 >= goal * 3 || gap * 2 <= goal
    return gap.takeIf { far && kotlin.math.abs(gap - goal) >= 3 }
}
