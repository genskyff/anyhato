package dev.rin.simhato.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.rin.simhato.R
import dev.rin.simhato.core.R as CoreR
import dev.rin.simhato.forward.SetupGuide
import dev.rin.simhato.ui.*
import dev.rin.simhato.ui.theme.Type
import dev.rin.simhato.ui.theme.digits

@Composable
internal fun GuideSheet(guides: List<SetupGuide>, close: () -> Unit) {
    InfoSheet(R.string.guide_title, R.string.guide_intro, close) {
        GuideStep(
            "1",
            R.string.guide_background,
            R.string.guide_background_hint,
            R.string.guide_background_path,
        )
        guides.forEachIndexed { index, guide ->
            GuideStep((index + 2).toString(), guide.title, guide.description, guide.path)
            guide.note?.let { note ->
                Text(
                    stringResource(note),
                    Modifier.padding(top = 16.dp),
                    style = Type.shortText,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InfoSheet(title: Int, intro: Int, close: () -> Unit, content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState =
            rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            ),
        sheetMaxWidth = 560.dp,
        containerColor = c.surfaceContainerLow,
        scrimColor = c.scrim.copy(alpha = .36f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            Text(stringResource(title), style = Type.title)
            Text(
                stringResource(intro),
                Modifier.padding(top = 8.dp),
                style = Type.paragraph,
                color = c.onSurfaceVariant,
            )
            content()
            Action(
                stringResource(CoreR.string.got_it),
                close,
                Modifier.align(Alignment.End).padding(top = 24.dp),
            )
        }
    }
}

@Composable
private fun GuideStep(index: String, title: Int, explain: Int, path: Int) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.padding(top = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(
                    with(LocalDensity.current) {
                        maxOf(28.dp, Type.label.lineHeight.toDp() + 6.dp)
                    },
                )
                .background(c.primaryContainer, androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(index, style = Type.label.digits, color = c.onPrimaryContainer)
        }
        Text(stringResource(title), style = Type.heading)
    }
    Text(
        stringResource(explain),
        Modifier.padding(top = 8.dp),
        style = Type.paragraph,
        color = c.onSurfaceVariant,
    )
    Text(
        stringResource(path),
        Modifier.padding(top = 8.dp)
            .fillMaxWidth()
            .background(c.surfaceContainerHigh, RoundedCornerShape(12.dp))
            .padding(12.dp),
        style = Type.description,
        color = c.onSurface,
    )
}
