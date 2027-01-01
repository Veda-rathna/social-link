@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.ios.*
import io.github.vedarathna.sociallink.platform.readPicture
import io.github.vedarathna.sociallink.rules.readCard
import io.github.vedarathna.sociallink.ui.kit.firstCharacter
import io.github.vedarathna.sociallink.ui.kit.personPhoto
import kotlinx.coroutines.runBlocking
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSString
import platform.Foundation.create
import platform.UIKit.*
import platform.Vision.VNImageRequestHandler
import platform.Vision.VNRecognizeTextRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The parts that only an iPhone or its simulator can run. */
class IosPartsTest {
    /** A white card with these lines on it, as a PNG file. */
    @OptIn(kotlinx.cinterop.BetaInteropApi::class)
    private fun card(vararg lines: String): ByteArray {
        val renderer = UIGraphicsImageRenderer(size = CGSizeMake(900.0, 520.0))
        return renderer.PNGDataWithActions { _ ->
            UIColor.whiteColor.setFill()
            UIRectFill(CGRectMake(0.0, 0.0, 900.0, 520.0))
            lines.forEachIndexed { i, line ->
                NSString.create(string = line).drawAtPoint(CGPointMake(50.0, 50.0 + i * 100), withAttributes = mapOf<Any?, Any>(NSFontAttributeName to UIFont.systemFontOfSize(44.0)))
            }
        }.toByteArray()
    }

    @Test fun visitingCardIsRead() = runBlocking {
        val picture = card("Arun Kumar", "Site Engineer", "+91 98400 22222", "arun@example.com")
        val image = assertNotNull(upright(picture, 2000, square = false))
        val request = VNRecognizeTextRequest()
        VNImageRequestHandler(cGImage = image, options = emptyMap<Any?, Any>()).performRequests(listOf(request), error = null)
        val found = request.results?.size ?: 0
        CGImageRelease(image)
        println("Card reading: Vision found $found pieces of text")
        // Apple's reader finds nothing at all in some simulators, though a Mac reads the same card without a mistake. Then there is nothing to check.
        if (found == 0) return@runBlocking
        val lines = assertNotNull(cardLines(picture))
        assertEquals("Arun Kumar", lines.firstOrNull())
        val c = readCard(lines)
        assertEquals("Arun Kumar", c.name); assertEquals("arun@example.com", c.email)
        assertEquals("919840022222", c.phone.filter { it.isDigit() })
    }

    @Test fun photoBecomesASmallWebp() = runBlocking {
        val jpeg = assertNotNull(readable(card("Photo")))
        val picture = assertNotNull(readPicture(jpeg, 192))
        assertTrue(picture.width > picture.height)
        val text = assertNotNull(personPhoto(jpeg))
        assertTrue(text.startsWith("data:image/webp;base64,")); assertTrue(text.length <= 10_000)
    }

    @Test fun somethingElseIsNoPicture() { assertNull(readable("not a picture".encodeToByteArray())); assertNull(readable(ByteArray(0))) }

    @Test fun sha256IsRight() = assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256("abc".encodeToByteArray()).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') })

    @Test fun renamedAppGroupIsFoundInTheProfile() {
        fun profile(rights: String) = byteArrayOf(0x30, -126, 0, -1) + """<?xml version="1.0" encoding="UTF-8"?><!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd"><plist version="1.0"><dict><key>Name</key><string>é</string><key>Entitlements</key><dict>$rights</dict></dict></plist>""".encodeToByteArray() + byteArrayOf(-96, -128, 0)
        val group = "group.io.github.vedarathna.sociallink.ABCDE12345"
        assertEquals(listOf(group), profileGroups(profile("<key>com.apple.security.application-groups</key><array><string>$group</string></array>")))
        assertEquals(emptyList(), profileGroups(profile("")))
        assertEquals(emptyList(), profileGroups("nothing".encodeToByteArray()))
    }

    @Test fun onlyKnownLinksOpen() {
        assertEquals("person/abc", DeepLink.parse("sociallink://open/person/abc"))
        assertEquals("today", DeepLink.parse("sociallink://open/today"))
        for (bad in listOf("sociallink://open/person/a/b", "https://open/today", "sociallink://open/wipe", "sociallink://open/person/")) assertNull(DeepLink.parse(bad), bad)
        assertEquals("connect?files=1AbCd,2xy_Z", DeepLink.parse("sociallink://open/connect?files=1AbCd,2xy_Z"))
        assertEquals("today", DeepLink.parse("sociallink-test://open/today", "sociallink-test"))
        for (bad in listOf("sociallink://open/connect", "sociallink://open/connect?files=1AbCd", "sociallink://open/today?x=1", "sociallink-test://open/today")) assertNull(DeepLink.parse(bad), bad)
        assertFalse(Edition.tie.test, "the normal app must not open the test folder")
        assertEquals("add/talk", DeepLink.quickAction("add/talk")); assertNull(DeepLink.quickAction("person/abc"))
    }

    @Test fun firstCharacterKeepsEmojiWhole() { assertEquals("👩‍👧", firstCharacter("👩‍👧 Family")); assertEquals("", firstCharacter("")) }
}
