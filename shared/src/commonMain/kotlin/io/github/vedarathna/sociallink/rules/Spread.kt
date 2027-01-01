package io.github.vedarathna.sociallink.rules

/** As many people a day as anyone can call. */
private const val A_DAY = 3

/**
 * How many days later (or earlier, when negative) the first call to each of [count] people comes than [goal] says, when they are added together.
 * Without this, all of them are due on the same morning. A few people keep their goal.
 */
fun spread(count: Int, goal: Int): List<Int> {
    if (goal <= 0 || count <= A_DAY) return List(count) { 0 }
    // Evenly over the days of the goal, and over more days when there are too many people for that.
    val days = maxOf(goal, (count + A_DAY - 1) / A_DAY)
    return List(count) { i -> (i.toLong() * days / count).toInt() + 1 - (goal + 1) }
}
