package af.shizuku.manager.widget

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopAppBarScrollBehavior.GuardHeightOffset() {
    LaunchedEffect(state.heightOffsetLimit) { state.heightOffset = state.heightOffset }
}

@Composable
fun PaddingValues.nonNegative(): PaddingValues {
    val dir = LocalLayoutDirection.current
    return PaddingValues(
        start = calculateStartPadding(dir).coerceAtLeast(0.dp),
        top = calculateTopPadding().coerceAtLeast(0.dp),
        end = calculateEndPadding(dir).coerceAtLeast(0.dp),
        bottom = calculateBottomPadding().coerceAtLeast(0.dp),
    )
}
