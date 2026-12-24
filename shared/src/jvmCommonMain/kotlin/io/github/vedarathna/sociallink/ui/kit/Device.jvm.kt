package io.github.vedarathna.sociallink.ui.kit

import java.text.BreakIterator

actual fun firstCharacter(s: String): String = BreakIterator.getCharacterInstance().run { setText(s); first(); next().let { if (it == BreakIterator.DONE) "" else s.substring(0, it) } }
