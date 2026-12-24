package io.github.vedarathna.sociallink.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.window.singleWindowApplication

fun main() = singleWindowApplication(title = "Social Link") {
    Column {
        Text("Stand-in to try the installers: " + System.getenv("SOCIALLINK_TAB"))
        Button({}) { Text("Button") }
    }
}
