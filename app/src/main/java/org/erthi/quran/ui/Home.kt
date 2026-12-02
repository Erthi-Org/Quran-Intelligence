package org.erthi.quran.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.erthi.quran.CorpusState
import org.erthi.quran.core.AyahRef

@Composable
internal fun Home(
    state: CorpusState,
    onSearch: (String) -> Unit,
    onRetry: () -> Unit,
    onStatistics: () -> Unit,
    onCompare: () -> Unit,
    onSource: () -> Unit,
    onRead: (AyahRef) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val queryTooLong = query.length > org.erthi.quran.core.SEARCH_QUERY_LIMIT
    val index = (state as? CorpusState.Ready)?.index
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 1120.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF095143), Color(0xFF042B23)))),
            ) {
                Box(Modifier.fillMaxWidth()) {
                    Lattice(Modifier.matchParentSize(), Gold.copy(alpha = .13f))
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("إرثي", color = Ivory, style = MaterialTheme.typography.headlineSmall)
                            Text("ذكاء القرآن", color = Gold, style = MaterialTheme.typography.displaySmall,
                                modifier = Modifier.semantics { heading() })
                            Text("البحث والإحصاء والاستكشاف", color = Ivory, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (LocalDensity.current.fontScale < 1.55f) ArchEmblem(Modifier.size(108.dp))
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 17.dp),
                    shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, Gold),
                ) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, singleLine = true, isError = queryTooLong,
                        supportingText = if (queryTooLong) ({ Text(SearchLimitMessage) }) else null,
                        modifier = Modifier.fillMaxWidth().moveFocusOnTab(focus), shape = RoundedCornerShape(32.dp),
                        label = { Text("ابحث في القرآن الكريم") },
                        leadingIcon = {
                            IconButton(onClick = { onSearch(query) }, enabled = !queryTooLong) { Icon(Icons.Outlined.Search, "فتح البحث") }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { if (!queryTooLong) onSearch(query) }),
                    )
                }
            }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("استكشف القرآن بالأرقام والمعاني", Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium)
                if (index != null) {
                    HomePair(
                        { CountTile("سورة", index.counts.surahs, Icons.Outlined.Mosque, it) },
                        { CountTile("آية", index.counts.verses, Icons.AutoMirrored.Outlined.MenuBook, it) },
                    )
                    TextButton(onClick = onSource) {
                        Icon(Icons.Outlined.Info, null, Modifier.size(19.dp))
                        Text("  ${index.corpus.source.numbering}")
                    }
                } else if (state == CorpusState.Unavailable) {
                    TextButton(onClick = onRetry) { Text("تعذّر التحقق من النص · إعادة المحاولة") }
                } else Text("جارٍ التحقق من النص المحلي…")

                HomePair(
                    { FeatureTile("البحث القرآني", "ابحث بالكلمة أو العبارة", Icons.Outlined.Search,
                        Color(0xFF1D5265), it) { onSearch("") } },
                    { FeatureTile("إحصاءات السور", "الآيات والكلمات والحروف", Icons.Outlined.BarChart,
                        Color(0xFF245641), it, onStatistics) },
                )
                HomePair(
                    { FeatureTile("الكلمات والجذور", "قريبًا", Icons.Outlined.TextFields,
                        Color(0xFF6F4E24), it, null) },
                    { FeatureTile("المقارنات", "قارن السور وتكرار الكلمات", Icons.Outlined.Balance,
                        Color(0xFF51416B), it, onCompare) },
                )
                index?.corpus?.surahs?.firstOrNull()?.let { surah ->
                    Card(
                        onClick = { onRead(AyahRef(surah.id, 1)) },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                        shape = shape, border = BorderStroke(1.dp, Gold),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    ) {
                        Box(Modifier.fillMaxWidth()) {
                            Lattice(Modifier.matchParentSize(), Gold.copy(alpha = .18f))
                            Row(
                                Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Medallion(Icons.Outlined.Mosque, Emerald)
                                Column(Modifier.weight(1f)) {
                                    Text("سورة ${surah.name}", style = MaterialTheme.typography.headlineMedium)
                                    Text("${arNumber(surah.verseCount)} آيات")
                                }
                                Icon(Icons.Outlined.ChevronLeft, null)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomePair(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= (310 * LocalDensity.current.fontScale).dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                first(Modifier.weight(1f))
                second(Modifier.weight(1f))
            }
        } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            first(Modifier.fillMaxWidth())
            second(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CountTile(label: String, count: Int, icon: ImageVector, modifier: Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Gold),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Medallion(icon, Emerald)
            Column {
                Text(arNumber(count), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
                Text(label, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun FeatureTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier,
    onClick: (() -> Unit)?,
) {
    val shape = RoundedCornerShape(18.dp)
    val colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surface,
        disabledContainerColor = MaterialTheme.colorScheme.surface,
        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Card(onClick = { onClick?.invoke() }, modifier = modifier, enabled = onClick != null,
        shape = shape, colors = colors, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Box(Modifier.fillMaxWidth()) {
            Lattice(Modifier.matchParentSize(), Gold.copy(alpha = .10f))
            Row(Modifier.fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Medallion(icon, color)
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun Medallion(icon: ImageVector, color: Color) {
    Surface(Modifier.size(42.dp), shape = CircleShape, color = color, border = BorderStroke(1.dp, Gold)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(24.dp), tint = Ivory) }
    }
}
