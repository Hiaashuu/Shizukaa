package af.shizuku.manager.settings

import af.shizuku.core.ui.compose.AppTheme
import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.app.ThemeHelper
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.android.material.bottomsheet.BottomSheetDialogFragment

/**
 * Reusable Material 3 Compose BottomSheetDialogFragment for single-choice lists.
 * Uses BottomSheetDialogFragment so ViewTreeLifecycleOwner / SavedStateRegistryOwner are always present.
 */
class ComposeListBottomSheet : BottomSheetDialogFragment() {
    var onSelected: ((String) -> Unit)? = null

    companion object {
        private const val ARG_TITLE = "title"
        private const val ARG_ENTRIES = "entries"
        private const val ARG_VALUES = "values"
        private const val ARG_CURRENT = "current"

        fun newInstance(
            title: String,
            entries: Array<String>,
            values: Array<String>,
            currentValue: String?,
            onSelected: (String) -> Unit,
        ): ComposeListBottomSheet =
            ComposeListBottomSheet().apply {
                arguments =
                    Bundle().apply {
                        putString(ARG_TITLE, title)
                        putStringArray(ARG_ENTRIES, entries)
                        putStringArray(ARG_VALUES, values)
                        putString(ARG_CURRENT, currentValue)
                    }
                this.onSelected = onSelected
            }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val ctx = requireContext()
        val args = requireArguments()
        val title = args.getString(ARG_TITLE).orEmpty()
        val entries = args.getStringArray(ARG_ENTRIES) ?: emptyArray()
        val values = args.getStringArray(ARG_VALUES) ?: emptyArray()
        val currentValue = args.getString(ARG_CURRENT)

        return ComposeView(ctx).apply {
            setContent {
                AppTheme(
                    darkTheme = isSystemInDarkTheme(),
                    isBlackNightTheme = ThemeHelper.isBlackNightTheme(ctx),
                    isAmoledPlus = ShizukuSettings.isAmoledPlusEnabled(),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    ) {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .align(Alignment.CenterHorizontally)
                                        .size(width = 36.dp, height = 4.dp)
                                        .background(
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                            CircleShape,
                                        ),
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                            Spacer(Modifier.height(12.dp))
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.heightIn(max = 420.dp),
                            ) {
                                items(entries.size) { index ->
                                    val label = entries[index]
                                    val value = values.getOrNull(index) ?: return@items
                                    val selected = value == currentValue
                                    Surface(
                                        onClick = {
                                            onSelected?.invoke(value)
                                            dismissAllowingStateLoss()
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        color =
                                            if (selected) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                color =
                                                    if (selected) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                modifier = Modifier.weight(1f),
                                            )
                                            RadioButton(
                                                selected = selected,
                                                onClick = null,
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
            }
        }
    }
}
