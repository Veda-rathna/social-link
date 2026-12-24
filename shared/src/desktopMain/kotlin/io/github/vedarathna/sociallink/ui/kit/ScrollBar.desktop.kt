package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
private fun look() = MaterialTheme.colorScheme.onSurfaceVariant.let { ScrollbarStyle(40.dp, 8.dp, CircleShape, 150, it.copy(alpha = 0.25f), it.copy(alpha = 0.6f)) }

@Composable actual fun ScrollBar(state: LazyListState, modifier: Modifier) = VerticalScrollbar(rememberScrollbarAdapter(state), modifier.fillMaxHeight().padding(vertical = 4.dp), style = look())
@Composable actual fun ScrollBar(state: ScrollState, modifier: Modifier) = VerticalScrollbar(rememberScrollbarAdapter(state), modifier.fillMaxHeight().padding(vertical = 4.dp), style = look())
