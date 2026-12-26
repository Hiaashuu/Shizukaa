package af.shizuku.manager.utils

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

@Composable
fun cardBorder(): BorderStroke? = if (CardBorder.isEnabled()) BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant) else null
