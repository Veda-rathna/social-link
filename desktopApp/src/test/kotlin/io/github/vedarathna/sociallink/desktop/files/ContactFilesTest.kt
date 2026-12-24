package io.github.vedarathna.sociallink.desktop.files

import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class ContactFilesTest {
    private val jpeg = byteArrayOf(-1, -40, -1, -32) + ByteArray(200) { it.toByte() }
    private val b64 = Base64.getEncoder().encodeToString(jpeg)
    private fun vcf(text: String) = readContacts("a.vcf", text.trimIndent().replace("\n", "\r\n").toByteArray())
    private fun csv(text: String) = readContacts("a.csv", text.trimIndent().toByteArray())

    @Test fun googleVcard() {
        val p = vcf("""
            BEGIN:VCARD
            VERSION:3.0
            FN:Meera Nair
            N:Nair;Meera;;;
            TEL;TYPE=HOME:+91 80 2345 6789
            TEL;TYPE=CELL:+91 98765 43210
            item1.EMAIL;TYPE=INTERNET:meera@example.com
            item1.X-ABLabel:Other
            BDAY:--03-15
            PHOTO:https://example.com/p.jpg
            END:VCARD
        """).single()
        assertEquals("Meera Nair", p.name)
        assertEquals(listOf("+91 98765 43210", "+91 80 2345 6789"), p.phones)
        assertEquals("meera@example.com", p.email)
        assertEquals("1900-03-15", p.birthday)
        assertNull(p.photo)
    }

    @Test fun appleVcardWithPhotoGroupsAndMadeUpYear() {
        val p = vcf("""
            BEGIN:VCARD
            VERSION:3.0
            N:Rao;Kiran;;Dr.;
            FN:Dr. Kiran Rao
            item1.TEL;type=pref:+91 98765 00001
            BDAY;X-APPLE-OMIT-YEAR=1604:1604-02-29
            PHOTO;ENCODING=b;TYPE=JPEG:${b64.take(40)}
             ${b64.drop(40)}
            UID:ABC-123
            END:VCARD
        """).single()
        assertEquals("ABC-123", p.key)
        assertEquals("ABC-123", p.id)
        assertEquals("1896-02-29", p.birthday)
        assertArrayEquals(jpeg, p.photo)
    }

    @Test fun oldVcardQuotedPrintableAndCharsets() {
        val p = vcf("""
            BEGIN:VCARD
            VERSION:2.1
            N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:;=E0=A4=AE=E0=A5=80=E0=
            =A4=B0=E0=A4=BE;;;
            TEL;CELL:98765 00002
            BDAY:19960131
            PHOTO;JPEG;ENCODING=BASE64:
             ${b64.take(60)}
             ${b64.drop(60)}

            END:VCARD
        """).single()
        assertEquals("मीरा", p.name)
        assertEquals("1996-01-31", p.birthday)
        assertArrayEquals(jpeg, p.photo)
        val latin = "BEGIN:VCARD\r\nVERSION:2.1\r\nFN;CHARSET=ISO-8859-1:Ren\u00e9\r\nTEL:98765 00003\r\nEND:VCARD\r\n"
        assertEquals("René", readContacts("x.vcf", latin.toByteArray(Charsets.ISO_8859_1)).single().name)
        assertEquals("René", readContacts("x.vcf", "\uFEFF$latin".replace(";CHARSET=ISO-8859-1", "").toByteArray(Charsets.UTF_16LE)).single().name)
    }

    @Test fun vcard4DataUriAndEscapes() {
        val p = vcf("""
            BEGIN:VCARD
            VERSION:4.0
            FN:Asha\, the baker
            TEL;VALUE=uri;TYPE="voice,cell":tel:+91-98765-00004;ext=2
            EMAIL:asha@example.com
            BDAY:--0229
            PHOTO:data:image/jpeg;base64,$b64
            END:VCARD
        """).single()
        assertEquals("Asha, the baker", p.name)
        assertEquals(listOf("+91-98765-00004"), p.phones)
        assertEquals("1896-02-29", p.birthday)
        assertArrayEquals(jpeg, p.photo)
    }

    @Test fun brokenCardsAreSkippedAndKeysAreStable() {
        val text = """
            BEGIN:VCARD
            FN:No Way To Reach
            END:VCARD
            BEGIN:VCARD
            FN:Broken
            BEGIN:VCARD
            FN:Ravi Kumar
            TEL:+91 98765 00005
            BDAY:2001-02-30
            PHOTO;ENCODING=b:!!!notbase64
            garbage without a colon
            END:VCARD
        """
        val a = vcf(text).single()
        assertEquals("Ravi Kumar", a.name)
        assertEquals("", a.birthday)
        assertNull(a.photo)
        val b = vcf(text.replace("+91 98765 00005", "098765 00005")).single()
        assertEquals(a.key, b.key)
        val renamed = vcf(text.replace("Ravi Kumar", "Ravi K")).single()
        assertNotEquals(a.key, renamed.key)
        assertEquals(a.id, renamed.id)
    }

    @Test fun sharedNumbersGetDifferentIdsAndDoublesJoin() {
        val all = csv("""
            name,phone,email
            Anu,98765 00006,
            Binu,98765 00006,
            Anu,98765 00006,anu@example.com
        """)
        assertEquals(2, all.size)
        assertEquals(2, all.map { it.id }.distinct().size)
        assertEquals("anu@example.com", all[0].email)
    }

    @Test fun googleCsvOld() {
        val p = csv("""
            Name,Given Name,Family Name,Birthday,E-mail 1 - Type,E-mail 1 - Value,Phone 1 - Type,Phone 1 - Value,Phone 2 - Type,Phone 2 - Value,Notes
            Divya Menon,Divya,Menon, --11-05,* ,divya@example.com ::: d2@example.com,Home,080 2345 0000,Mobile,+91 98765 00007 ::: +91 98765 00008,"line one
            line ""two"", with comma"
        """).single()
        assertEquals("Divya Menon", p.name)
        assertEquals(listOf("+91 98765 00007", "+91 98765 00008", "080 2345 0000"), p.phones)
        assertEquals("divya@example.com", p.email)
        assertEquals("1900-11-05", p.birthday)
    }

    @Test fun googleCsvCurrent() {
        val p = csv("""
            First Name,Middle Name,Last Name,Phonetic First Name,Nickname,Birthday,Labels,E-mail 1 - Label,E-mail 1 - Value,Phone 1 - Label,Phone 1 - Value
            Farah,,Khan,99999,Fa,1992-07-01,* myContacts,Home,farah@example.com,Mobile,+91 98765 00009
        """).single()
        assertEquals("Farah Khan", p.name)
        assertEquals(listOf("+91 98765 00009"), p.phones)
        assertEquals("1992-07-01", p.birthday)
    }

    @Test fun outlookCsvInWindowsCharset() {
        val text = "\"First Name\",\"Last Name\",\"Business Fax\",\"Home Phone\",\"Mobile Phone\",\"E-mail Address\",\"E-mail Display Name\",\"Birthday\"\r\n" +
            "\"Zoë\",\"D'Souza\",\"111\",\"080 2345 1111\",\"+91 98765 00010\",\"zoe@example.com\",\"Zoe\",\"3/4/1990\"\r\n" +
            "\"Om\",\"Das\",\"\",\"\",\"+91 98765 00011\",\"\",\"\",\"0/0/00\"\r\n"
        val (a, b) = readContacts("contacts.CSV", text.toByteArray(charset("windows-1252")))
        assertEquals("Zoë D'Souza", a.name)
        assertEquals(listOf("+91 98765 00010", "080 2345 1111"), a.phones)
        assertEquals("1990-03-04", a.birthday)
        assertEquals("", b.birthday)
    }

    @Test fun simpleFilesSeparatorsAndDates() {
        val text = "sep=;\nName;Mobile;Date of Birth\nLeela;98765 00012;25/12/1988\nJoy;98765 00013;3/4/1990\nSam;98765 00014;29 Feb\n"
        val all = readContacts("a.csv", text.toByteArray(Charsets.UTF_16))
        assertEquals(listOf("1988-12-25", "1990-04-03", "1896-02-29"), all.map { it.birthday })
        val tab = readContacts("a.txt", "\uFEFFname\tphone\tbirthday\nIra\t98765 00015\tMarch 5, 1999\n".toByteArray())
        assertEquals("1999-03-05", tab.single().birthday)
    }

    @Test fun hostileInput() {
        assertTrue(readContacts("a.vcf", ByteArray(0)).isEmpty())
        assertTrue(readContacts("a.csv", ByteArray(5000) { (it * 37).toByte() }).size < 100)
        // A quote that is never closed does not eat the rest.
        val all = csv("name,phone\n\"Broken,98765 00016\nGood,98765 00017")
        assertEquals("Good", all.last().name)
        val many = "name,phone\n" + "a,\"x".repeat(200_000)
        csv(many)
        vcf("BEGIN:VCARD\nFN:x\n" + " y\n".repeat(300_000) + "TEL:123\nEND:VCARD")
        vcf("BEGIN:VCARD\n".repeat(100_000))
        assertThrows(IllegalArgumentException::class.java) { readContacts("a.vcf", ByteArray(65 * 1024 * 1024)) }
    }

    @Test fun roundTrip() {
        val people = listOf(
            FileContact("x", "uid-1", "Nila Iyer; the, \\ second " + "😀".repeat(40), listOf("+91 98765 00018", "080 2345 2222"), "nila@example.com", "1900-03-15", jpeg),
            FileContact("y", "sl-abc", "Om", listOf(), "om@example.com", "1896-02-29", null),
            FileContact("z", "sl-def", "Tara Bose", listOf("98765 00019"), "", "1984-10-09", null),
        )
        val text = writeContacts(people)
        assertTrue(text.split("\r\n").all { it.toByteArray().size <= 75 })
        val back = readContacts("out.vcf", text.toByteArray())
        assertEquals(people.map { it.key }, back.map { it.key })
        assertEquals(people.map { it.name }, back.map { it.name })
        assertEquals(people.map { it.phones }, back.map { it.phones })
        assertEquals(people.map { it.email }, back.map { it.email })
        assertEquals(people.map { it.birthday }, back.map { it.birthday })
        assertArrayEquals(jpeg, back[0].photo)
    }
}
