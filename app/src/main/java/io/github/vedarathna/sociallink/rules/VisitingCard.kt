package io.github.vedarathna.sociallink.rules

/** What was found on a visiting card. [rest] is everything else on it, so nothing is lost. */
class VisitingCard(val name: String, val phone: String, val email: String, val work: String, val rest: List<String>) {
    val isEmpty get() = name.isEmpty() && phone.isEmpty() && email.isEmpty()
}

private val Email = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+")
private val Phone = Regex("\\+?\\(?\\d[\\d\\s().-]{6,}\\d")
private val Web = Regex("(https?://|www\\.)\\S+|\\b[a-z0-9-]+\\.(com|in|co\\.in|org|net|co)\\b", RegexOption.IGNORE_CASE)
private val Mobile = Regex("mob|cell|whats|\\bm\\b", RegexOption.IGNORE_CASE)
private val NotAPhone = Regex("fax|gst|\\bpin\\b|\\bcin\\b|\\bpan\\b|licen[cs]e|\\breg", RegexOption.IGNORE_CASE)
private val Title = words("manager engineer director ceo cto cfo coo founder partner proprietor owner architect consultant doctor surgeon professor lecturer teacher principal advocate lawyer accountant auditor officer executive president chairman secretary designer developer analyst associate assistant supervisor contractor head lead specialist coordinator administrator physician dentist agent advisor sales marketing")
private val Company = words("pvt ltd limited llp inc corp corporation company co construction constructions builders industries enterprises enterprise solutions technologies technology tech systems services associates group traders trading agency agencies hospital clinic school college university institute bank stores motors textiles foundation studio studios consultancy consultants infotech software engineers electricals hardware works")
private val Address = words("street st road rd nagar avenue floor building tower complex colony lane salai main cross layout district state india tamil nadu near opp opposite plot door flat block phase sector post dist")
private val Honorific = Regex("^(mr|mrs|ms|miss|dr|er|ar|prof|shri|smt|thiru|adv|ca)\\b\\.?", RegexOption.IGNORE_CASE)

private fun words(s: String) = s.split(' ').toSet()
private fun has(line: String, set: Set<String>) = line.lowercase().split(Regex("[^a-z]+")).any { it in set }

/**
 * Sorts the lines read from a card into name, number, email and work. It guesses, so the person checks the result.
 * [lines] are in reading order.
 */
fun readCard(lines: List<String>): VisitingCard {
    val all = lines.map { it.trim().trim('|', '•', '·', '*').trim() }.filter { it.isNotEmpty() }
    val email = all.firstNotNullOfOrNull { Email.find(it.replace(" @", "@").replace("@ ", "@"))?.value } ?: ""

    class Number(val text: String, val line: String)
    val numbers = all.filter { !NotAPhone.containsMatchIn(it) }.flatMap { l -> l.split(',', '/').flatMap { part -> Phone.findAll(part).map { Number(it.value.trim(), l) } } }
        .filter { n -> n.text.count { it.isDigit() } in 8..15 }
    fun looksMobile(n: Number) = n.text.filter { it.isDigit() }.let { d -> d.length >= 10 && d.takeLast(10)[0] in '6'..'9' }
    val phone = (numbers.firstOrNull { Mobile.containsMatchIn(it.line.substringBefore(it.text)) } ?: numbers.firstOrNull(::looksMobile) ?: numbers.firstOrNull())?.text ?: ""

    fun plain(l: String) = !l.contains('@') && l.none { it.isDigit() } && !Web.containsMatchIn(l)
    val titles = all.filter { plain(it) && it.length <= 60 && has(it, Title) && !has(it, Company - Title) }
    val companies = all.filter { it !in titles && !it.contains('@') && !Web.containsMatchIn(it) && it.count { c -> c.isDigit() } < 4 && has(it, Company) && !has(it, Address) }

    val mailName = email.substringBefore('@').lowercase()
    val site = email.substringAfter('@', "").substringBefore('.').lowercase()
    fun score(i: Int): Int {
        val l = all[i]
        val bare = l.replace(Honorific, "").trim()
        val parts = bare.split(Regex("[\\s.]+")).filter { it.isNotEmpty() }
        if (!plain(l) || parts.size !in 1..5 || bare.length !in 3..40 || !bare.all { it.isLetter() || it in " .'-," } || !bare.first().isUpperCase()) return -1
        if (l in titles || l in companies || has(bare, Address)) return -1
        var s = 10 - i.coerceAtMost(5)
        if (Honorific.containsMatchIn(l)) s += 6
        if (parts.any { it.length >= 3 && mailName.contains(it.lowercase()) }) s += 8
        if (all.getOrNull(i + 1) in titles) s += 5
        if (parts.size >= 2) s += 2
        // A line that matches the web address is the company, not a person.
        if (site.length >= 4 && bare.lowercase().filter { it.isLetter() }.let { it.contains(site) || site.contains(it) }) s -= 8
        return s
    }
    val best = all.indices.maxByOrNull(::score)?.takeIf { score(it) >= 0 }
    val nameLine = best?.let { all[it] } ?: ""
    val work = listOfNotNull(titles.firstOrNull(), companies.firstOrNull()).joinToString(", ")

    val rest = all.filter { l -> l != nameLine && l !in titles.take(1) && l !in companies.take(1) }
        // A line that held only the chosen number or email has nothing more to say.
        .filter { l -> l.replace(email.ifEmpty { "\u0000" }, "").replace(phone.ifEmpty { "\u0000" }, "").replace(Regex("(?i)e-?mail|mobile|mob|cell|phone|ph|tel|\\bm\\b|\\be\\b"), "").any { it.isLetterOrDigit() } }
    return VisitingCard(tidy(nameLine), phone, email, work, rest)
}

/** "ARUN KUMAR" becomes "Arun Kumar". Initials such as "S." stay. */
private fun tidy(name: String): String =
    if (name.any { it.isLowerCase() }) name else name.split(' ').joinToString(" ") { w -> w.split('.').joinToString(".") { p -> p.take(1) + p.drop(1).lowercase() } }
