package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.rules.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class FamilyTreeTest {
    private fun rel(a: String, b: String, type: String) = Relation(newItem("rel", "r", "a" to a, "b" to b, "type" to type))
    private fun parent(p: String, c: String) = rel(p, c, "parent")
    private fun family(vararg r: Relation) = Family(r.toList()) { it != "gone" }
    private val sizes = TreeSizes(136f, 72f, 20f, 16f, 56f, 12f, 32f)

    private val big = family(
        parent("dad", ME), parent("mum", ME), rel("dad", "mum", "spouse"), rel(ME, "sis", "sibling"), rel(ME, "wife", "spouse"), parent(ME, "son"), parent("wife", "son"),
        parent("grandpa", "dad"), parent("grandma", "dad"), parent("grandpa", "uncle"), rel("uncle", "aunt", "spouse"), parent("uncle", "cousin"),
        parent("nana", "mum"), parent("great", "nana"), rel("sis", "bro-in-law", "spouse"), parent("sis", "niece"), parent("wifemum", "wife"), rel("wife", "wifebro", "sibling"), parent("son", "grandson"), rel("son", "sonwife", "spouse"),
    )

    @Test fun everyoneGetsTheRightWord() {
        val expected = mapOf(ME to Kin.YOU, "dad" to Kin.PARENT, "mum" to Kin.PARENT, "sis" to Kin.SIBLING, "wife" to Kin.PARTNER, "son" to Kin.CHILD, "grandpa" to Kin.GRANDPARENT, "nana" to Kin.GRANDPARENT,
            "great" to Kin.GREAT_GRANDPARENT, "uncle" to Kin.AUNT_UNCLE, "aunt" to Kin.AUNT_UNCLE, "cousin" to Kin.COUSIN, "bro-in-law" to Kin.SIBLING_IN_LAW, "niece" to Kin.NIECE_NEPHEW,
            "wifemum" to Kin.PARENT_IN_LAW, "wifebro" to Kin.SIBLING_IN_LAW, "grandson" to Kin.GRANDCHILD, "sonwife" to Kin.CHILD_IN_LAW)
        expected.forEach { (id, k) -> assertEquals(id, k, big.kin(id)) }
    }

    @Test fun siblingsShareParents() {
        val f = family(rel(ME, "sis", "sibling"), parent("dad", "sis"))
        assertEquals(setOf("dad"), f.parentsOf(ME)); assertEquals(Kin.PARENT, f.kin("dad"))
    }

    @Test fun linksToDeletedPeopleAndOtherKindsAreLeftOut() {
        val f = family(parent("gone", ME), rel(ME, "a", "friend"), rel(ME, ME, "sibling"))
        assertEquals(setOf(ME), f.members)
    }

    @Test fun nobodyBecomesTheirOwnAncestor() {
        val f = family(parent("a", "b"), parent("b", "c"), parent("c", "a"))
        assertFalse(f.isAncestor("a", "a")); layoutFamily(f, sizes)
        assertFalse(f.canAdd("a", "parent", "c")); assertFalse(f.canAdd("c", "child", "a")); assertFalse(f.canAdd("a", "spouse", "c")); assertTrue(f.canAdd("a", "parent", "x"))
    }

    @Test fun peopleApartFromYouHaveNoWord() { assertNull(family(rel("a", "b", "sibling")).kin("a")) }

    @Test fun generationsAreRowsAndPartnersStandTogether() {
        val t = layoutFamily(big, sizes); val at = t.spots.associateBy { it.id }
        assertEquals(big.members, at.keys)
        for (s in listOf("sis", "wife", "cousin", "bro-in-law", "wifebro")) assertEquals(s, at.getValue(ME).y, at.getValue(s).y, 0.1f)
        for ((a, b) in listOf("dad" to "mum", ME to "wife", "uncle" to "aunt", "grandpa" to "grandma")) assertEquals("$a $b", 156f, abs(at.getValue(a).x - at.getValue(b).x), 0.5f)
        check(big, t)
    }

    /** Cards never touch, parents are above children, and nothing is outside the picture. */
    private fun check(f: Family, t: TreeLayout) {
        for (s in t.spots) {
            assertTrue(s.x - 68 >= -0.5f && s.x + 68 <= t.width + 0.5f && s.y >= 0 && s.y + 72 <= t.height + 0.5f)
            for (k in f.childrenOf(s.id)) assertTrue("${s.id} above $k", t.spots.first { it.id == k }.y > s.y + 72)
            for (o in t.spots) if (o.id != s.id && o.y == s.y) assertTrue("${s.id} ${o.id}", abs(o.x - s.x) >= 136f + 10f)
        }
        for (l in t.lines) for ((x, y) in l.points) assertTrue(x >= 0 && x <= t.width && y >= -0.5f && y <= t.height)
    }

    @Test fun branchesOfTheSampleFamilyDoNotCross() {
        val f = Family.of(Snapshot(sampleItems(TODAY))); val t = layoutFamily(f, sizes)
        val ends = t.lines.filter { it.points.size > 2 }.map { Triple(it.points[4].second, it.points[0].first, it.points[4].first) }
        for (a in ends) for (b in ends) if (a.first == b.first) assertTrue("$a $b", (a.second - b.second) * (a.third - b.third) >= -0.5f)
    }

    @Test fun anyFamilyCanBeDrawn() {
        repeat(400) { seed ->
            val r = Random(seed); val ids = listOf(ME) + (1..r.nextInt(2, 40)).map { "p$it" }
            val links = ArrayList<Relation>()
            for (i in 1 until ids.size) {
                val of = ids[r.nextInt(i)]; val f = Family(links) { true }; val link = listOf("parent", "child", "spouse", "sibling").random(r)
                if (link == "parent" && f.parentsOf(of).size >= 2) continue
                links += when (link) { "parent" -> parent(ids[i], of); "child" -> parent(of, ids[i]); else -> rel(of, ids[i], link) }
            }
            // Some links between people already there, as in families that married twice.
            repeat(2) { val a = ids.random(r); val b = ids.random(r); if (Family(links) { true }.canAdd(a, "spouse", b)) links += rel(a, b, "spouse") }
            val f = Family(links) { true }
            try { check(f, layoutFamily(f, sizes)); f.members.forEach { f.kin(it) } } catch (e: Throwable) { throw AssertionError("seed $seed: ${links.joinToString { it.a + " " + it.type + " " + it.b }}", e) }
        }
    }

    @Test(timeout = 5000) fun aLargeFamilyIsQuick() {
        val links = (1..300).map { i -> if (i % 3 == 0) rel("p${i - 1}", "p$i", "spouse") else parent(if (i < 3) ME else "p${i / 3 * 2 - 1}", "p$i") }
        val f = Family(links) { true }; f.members.forEach { f.kin(it) }; layoutFamily(f, sizes)
    }
}
