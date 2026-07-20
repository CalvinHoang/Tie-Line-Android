package com.calvinhoang.tieline.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calvinhoang.tieline.core.NumericInstruction

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InstructionStrip(
    instructions: List<NumericInstruction>,
    collapsed: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        OutlinedIconButton(
            onClick = onToggle,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.sizeIn(minWidth = 36.dp, minHeight = 36.dp)
                .semantics { contentDescription = if (collapsed) "Show instructions" else "Hide instructions" },
        ) {
            Text(if (collapsed) "i" else "×", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
        }
        if (!collapsed) {
            FlowRow(
                Modifier.weight(1f).semantics { contentDescription = "Puzzle instructions" },
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                instructions.forEachIndexed { index, instruction ->
                    val last = index == instructions.lastIndex
                    Text(
                        instruction.compactText,
                        color = if (last) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = if (last) FontFamily.Monospace else null,
                        lineHeight = 16.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
