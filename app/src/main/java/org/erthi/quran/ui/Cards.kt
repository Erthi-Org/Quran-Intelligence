package org.erthi.quran.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal enum class CardTone(val day: Long, val night: Long) {
    Green(0xFFE1EFE4, 0xFF213B32), Blue(0xFFDFEBF3, 0xFF233746),
    Plum(0xFFEDE4F1, 0xFF3B2F43), Sand(0xFFF3E8D0, 0xFF413622),
}

@Composable
internal fun sectionCardColors(tone: CardTone) = CardDefaults.cardColors(
    containerColor = Color(if (MaterialTheme.colorScheme.background.luminance() < .4f) tone.night else tone.day),
    contentColor = MaterialTheme.colorScheme.onSurface,
)

@Composable
internal fun SectionCard(
    tone: CardTone, title: String, icon: ImageVector, content: @Composable () -> Unit,
) {
    Card(Modifier.fillMaxWidth(), RoundedCornerShape(16.dp), colors = sectionCardColors(tone)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CardHeading(title, icon)
            content()
        }
    }
}

@Composable
internal fun ActionCard(
    tone: CardTone, title: String, icon: ImageVector, detail: String? = null, onClick: () -> Unit,
) {
    Card(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = sectionCardColors(tone)) {
        Column(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 12.dp, vertical = 8.dp)) {
            CardHeading(title, icon)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 32.dp)) }
        }
    }
}

@Composable
private fun CardHeading(title: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    }
}
