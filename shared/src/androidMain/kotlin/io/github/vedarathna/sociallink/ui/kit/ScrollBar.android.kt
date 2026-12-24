package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable actual fun ScrollBar(state: LazyListState, modifier: Modifier) {}
@Composable actual fun ScrollBar(state: ScrollState, modifier: Modifier) {}
