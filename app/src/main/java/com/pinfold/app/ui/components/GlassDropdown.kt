package com.pinfold.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import com.pinfold.app.ui.glass.GlassPillButton
import com.pinfold.app.ui.glass.GlassSheet
import com.pinfold.app.ui.glass.SavelinGlass
import com.pinfold.app.ui.glass.SheetChoiceRow
import com.pinfold.app.ui.settings.displayOption

/**
 * A setting that opens the shared glass bottom sheet with every option and a check on the current
 * one. Settings no longer uses a corner popover, so every choice reads like the rest of the app.
 */
@Composable
fun GlassDropdown(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        GlassPillButton(
            onClick = { if (enabled) expanded = true },
            height = 48.dp,
            label = label,
            modifier = Modifier.alpha(if (enabled) 1f else 0.45f),
            enabled = enabled,
        ) {
            Text("$label: ${displayOption(selected)}", color = SavelinGlass.ink)
            AppIcons.Icon(AppIcons.Expand, null, tint = SavelinGlass.inkSoft, size = 16.dp)
        }
    }
    if (expanded) {
        GlassSheet(
            onDismiss = { expanded = false },
            title = label,
            dismissible = true,
        ) {
            options.forEach { option ->
                SheetChoiceRow(
                    label = displayOption(option),
                    selected = option == selected,
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}
