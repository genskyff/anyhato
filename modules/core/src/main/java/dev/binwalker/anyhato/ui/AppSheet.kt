package dev.binwalker.anyhato.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(
    close: () -> Unit,
    modifier: Modifier = Modifier,
    closeDescription: String? = null,
    header: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val sheet =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = sheet,
        sheetMaxWidth = 560.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = c.surfaceContainerLow,
        contentColor = c.onSurface,
        scrimColor = c.scrim.copy(alpha = .36f),
        dragHandle = {
            if (closeDescription == null) {
                BottomSheetDefaults.DragHandle()
            } else {
                val scope = rememberCoroutineScope()
                Box(
                    Modifier.fillMaxWidth()
                        .height(48.dp)
                        .semantics { contentDescription = closeDescription }
                        .clickable(role = Role.Button) {
                            scope.launch {
                                sheet.hide()
                                if (!sheet.isVisible) close()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Spacer(Modifier.size(32.dp, 4.dp).background(c.outline, CircleShape))
                }
            }
        },
    ) {
        header()
        Column(
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            content = content,
        )
    }
}
