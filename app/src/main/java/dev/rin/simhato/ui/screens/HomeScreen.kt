package dev.rin.simhato.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.R as Lucide
import dev.rin.simhato.R
import dev.rin.simhato.ui.theme.AppTheme

@Composable
internal fun HomeScreen(detailsVisible: Boolean, onToggleDetails: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Icon(
                    painterResource(Lucide.drawable.lucide_ic_message_square_text),
                    contentDescription = null,
                    modifier = Modifier.padding(18.dp).size(36.dp),
                )
            }
            Text(
                stringResource(R.string.app_name),
                Modifier.padding(top = 20.dp),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.forwarding_inactive),
                Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onToggleDetails) {
                Text(
                    stringResource(
                        if (detailsVisible) R.string.hide_details else R.string.show_details,
                    ),
                )
                Icon(
                    painterResource(
                        if (detailsVisible) Lucide.drawable.lucide_ic_chevron_up
                        else Lucide.drawable.lucide_ic_chevron_down,
                    ),
                    contentDescription = null,
                    modifier = Modifier.padding(start = 4.dp).size(18.dp),
                )
            }
            if (detailsVisible) {
                Text(
                    stringResource(R.string.forwarding_details),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomePreview() {
    AppTheme { HomeScreen(detailsVisible = false, onToggleDetails = {}) }
}
