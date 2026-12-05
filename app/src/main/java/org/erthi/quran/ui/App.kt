package org.erthi.quran.ui

import android.app.Activity
import android.net.Uri
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.erthi.quran.CorpusState
import org.erthi.quran.QuranViewModel
import org.erthi.quran.core.AyahRef
import org.erthi.quran.core.QuranIndex
import org.erthi.quran.data.Appearance
import org.erthi.quran.data.UserSettings

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "الرئيسية", Icons.Outlined.Home),
    EXPLORE("explore", "استكشاف", Icons.Outlined.Explore),
    WORDS("words", "الكلمات والجذور", Icons.Outlined.TextFields),
    STUDY("study", "زاد المسلم", Icons.Outlined.LibraryBooks),
    BOOKMARKS("bookmarks", "المحفوظات", Icons.Outlined.BookmarkBorder),
    SETTINGS("settings", "الإعدادات", Icons.Outlined.Settings),
}

private val titles = mapOf(
    "search?query={query}" to "البحث القرآني",
    "reader/{surah}/{verse}" to "المصحف",
    "words" to "الكلمات والجذور",
    "study" to "زاد المسلم",
    "tafsir" to "التفسير",
    "tafsir/verses/{surah}" to "آيات التفسير",
    "tafsir/ayah/{surah}/{verse}" to "تفسير الآية",
    "hadith" to "الأحاديث القدسية",
    "dhikr" to "الأذكار",
    "statistics" to "إحصاءات القرآن",
    "compare" to "المقارنات",
    "source" to "المصدر وطريقة الحساب",
    "about" to "عنّا",
    "contact" to "تواصل معنا",
    "explore" to "فهرس السور",
    "bookmarks" to "المحفوظات",
    "settings" to "الإعدادات",
    "updates" to "التحديثات",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ErthiApp(model: QuranViewModel, settings: UserSettings) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val corpus by model.corpus.collectAsStateWithLifecycle()
    val bookmarks by model.bookmarks.collectAsStateWithLifecycle()
    val notice by model.message.collectAsStateWithLifecycle()
    val playback by model.recitationPlayer.playback.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    LaunchedEffect(notice) { notice?.let { snackbars.showSnackbar(it); model.clearMessage() } }
    val currentTab = Tab.entries.firstOrNull { tab ->
        entry?.destination?.hierarchy?.any { it.route == tab.route } == true
    }
    fun reader(ref: AyahRef) = nav.navigate("reader/${ref.surah}/${ref.verse}") { launchSingleTop = true }
    fun tafsir(ref: AyahRef) = nav.navigate("tafsir/ayah/${ref.surah}/${ref.verse}")
    fun search(query: String) = nav.navigate("search?query=${Uri.encode(query)}") { launchSingleTop = true }
    fun select(tab: Tab) {
        nav.navigate(tab.route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val saved = remember(bookmarks) { bookmarks.map { AyahRef(it.surahId, it.ayahNumber) }.toSet() }
    val activeIndex = (corpus as? CorpusState.Ready)?.index
    val title = if (entry?.destination?.route == "reader/{surah}/{verse}") {
        val id = entry?.arguments?.getInt("surah")
        activeIndex?.corpus?.surahs?.firstOrNull { it.id == id }?.let { "سورة ${it.name}" } ?: "المصحف"
    } else titles[entry?.destination?.route]

    val route = entry?.destination?.route
    val enteringText = (route == "contact" || route == "search?query={query}") &&
        WindowInsets.ime.getBottom(LocalDensity.current) > 0
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 710.dp
        val tabsPerRow = if (maxWidth < (Tab.entries.size * 57 * LocalDensity.current.fontScale).dp) 3 else Tab.entries.size
        val view = LocalView.current
        val light = when (settings.appearance) {
            Appearance.SYSTEM -> !isSystemInDarkTheme()
            Appearance.LIGHT -> true
            Appearance.DARK -> false
        }
        SideEffect {
            (view.context as? Activity)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars =
                    light && (wide || currentTab == null)
            }
        }
        Scaffold(
            snackbarHost = { SnackbarHost(snackbars) },
            topBar = {
                if (title != null) CenterAlignedTopAppBar(
                    title = { Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge) },
                    navigationIcon = {
                        if (currentTab == null) IconButton(onClick = { nav.navigateUp() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع")
                        }
                    },
                )
            },
            bottomBar = {
                Column {
                    val hasTabs = !wide && currentTab != null
                    if (!enteringText) playback?.let { RecitationBar(model, it, aboveTabs = hasTabs) }
                    if (!wide && currentTab != null) BottomTabs(currentTab, tabsPerRow, ::select)
                }
            },
        ) { padding ->
            Row(Modifier.fillMaxSize().padding(padding)) {
                if (wide) NavigationRail(containerColor = Emerald, contentColor = Ivory, modifier = Modifier.fillMaxHeight()) {
                    Tab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = currentTab == tab, onClick = { select(tab) },
                            icon = { Icon(tab.icon, null) }, label = { Text(tab.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = Emerald, selectedTextColor = Ivory,
                                unselectedIconColor = Ivory, unselectedTextColor = Ivory,
                                indicatorColor = Gold,
                            ),
                        )
                    }
                }
                NavHost(nav, Tab.HOME.route, Modifier.weight(1f)) {
                    composable(Tab.HOME.route) {
                        Home(
                            corpus, onSearch = ::search, onRetry = { model.loadCorpus() },
                            onStatistics = { nav.navigate("statistics") },
                            onCompare = { nav.navigate("compare") },
                            onWords = { select(Tab.WORDS) },
                            onRead = { reader(it) },
                        )
                    }
                    composable(Tab.EXPLORE.route) {
                        RequireCorpus(corpus, { model.loadCorpus() }) { index ->
                            ReadingPanes(index, settings, saved, model::bookmark, ::reader,
                                "اختر سورةً لعرضها هنا", model, ::tafsir) { open -> SurahIndexScreen(index, open) }
                        }
                    }
                    composable(Tab.WORDS.route) {
                        RequireCorpus(corpus, { model.loadCorpus() }) { index -> MorphologyScreen(model, index, ::reader) }
                    }
                    composable(Tab.STUDY.route) {
                        StudyScreen({ nav.navigate("tafsir") }, { nav.navigate("hadith") }, { nav.navigate("dhikr") })
                    }
                    composable("tafsir") {
                        RequireCorpus(corpus, { model.loadCorpus() }) { index ->
                            TafsirSurahs(index) { nav.navigate("tafsir/verses/$it") }
                        }
                    }
                    composable("tafsir/verses/{surah}", arguments = listOf(navArgument("surah") { type = NavType.IntType })) { route ->
                        RequireCorpus(corpus, { model.loadCorpus() }) { index ->
                            TafsirVerses(index, route.arguments?.getInt("surah") ?: 0, ::tafsir)
                        }
                    }
                    composable("tafsir/ayah/{surah}/{verse}", arguments = listOf(
                        navArgument("surah") { type = NavType.IntType },
                        navArgument("verse") { type = NavType.IntType },
                    )) { route ->
                        RequireCorpus(corpus, { model.loadCorpus() }) { index ->
                            val ref = AyahRef(route.arguments?.getInt("surah") ?: 0, route.arguments?.getInt("verse") ?: 0)
                            TafsirDetail(index, ref)
                        }
                    }
                    composable("hadith") { HadithScreen() }
                    composable("dhikr") { DhikrScreen() }
                    composable(Tab.BOOKMARKS.route) {
                        RequireCorpus(corpus, { model.loadCorpus() }) { index ->
                            BookmarksScreen(index, bookmarks, ::reader) { model.bookmark(it, false) }
                        }
                    }
                    composable(Tab.SETTINGS.route) {
                        SettingsScreen(settings, model,
                            onSource = { nav.navigate("source") },
                            onAbout = { nav.navigate("about") },
                            onContact = { nav.navigate("contact") },
                            onUpdates = { nav.navigate("updates") },
                        )
                    }
                    composable("updates") { UpdatesScreen() }
                    composable("about") { AboutScreen { nav.navigate("contact") } }
                    composable("contact") { ContactScreen() }
                    composable("search?query={query}", arguments = listOf(navArgument("query") { defaultValue = "" })) { route ->
                        RequireCorpus(corpus, { model.loadCorpus() }) { index ->
                            ReadingPanes(index, settings, saved, model::bookmark, ::reader,
                                "اختر نتيجةً لعرض الآية هنا", model, ::tafsir) { open ->
                                SearchScreen(index, route.arguments?.getString("query").orEmpty(), settings.searchMode,
                                    model::changeSearchMode, open)
                            }
                        }
                    }
                    composable("reader/{surah}/{verse}", arguments = listOf(
                        navArgument("surah") { type = NavType.IntType },
                        navArgument("verse") { type = NavType.IntType },
                    )) { route ->
                        RequireCorpus(corpus, { model.loadCorpus() }) { index ->
                            val id = route.arguments?.getInt("surah") ?: 0
                            val verse = route.arguments?.getInt("verse") ?: 0
                            ReaderScreen(index, AyahRef(id, verse), settings.readerScale, saved, model::bookmark, model, settings.preferredRecording, ::tafsir)
                        }
                    }
                    composable("statistics") {
                        RequireCorpus(corpus, { model.loadCorpus() }) { index ->
                            StatisticsScreen(index, settings.searchMode, ::reader, { nav.navigate("source") })
                        }
                    }
                    composable("compare") {
                        RequireCorpus(corpus, { model.loadCorpus() }) { index ->
                            ComparisonScreen(index, settings.searchMode)
                        }
                    }
                    composable("source") {
                        RequireCorpus(corpus, { model.loadCorpus() }) { index -> SourceScreen(index.corpus.source) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomTabs(currentTab: Tab, tabsPerRow: Int, onSelect: (Tab) -> Unit) {
    val rows = Tab.entries.chunked(tabsPerRow)
    Column {
        rows.forEachIndexed { rowIndex, tabs ->
            NavigationBar(
                containerColor = Emerald,
                contentColor = Ivory,
                windowInsets = if (rowIndex == rows.lastIndex) NavigationBarDefaults.windowInsets else WindowInsets(0, 0, 0, 0),
            ) {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { onSelect(tab) },
                        icon = { Icon(tab.icon, null) },
                        label = { Text(tab.label, maxLines = 2) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Emerald, selectedTextColor = Ivory,
                            unselectedIconColor = Ivory, unselectedTextColor = Ivory,
                            indicatorColor = Gold,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
internal fun RequireCorpus(state: CorpusState, onRetry: () -> Unit, content: @Composable (QuranIndex) -> Unit) {
    when (state) {
        CorpusState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.semantics {
                contentDescription = "جارٍ التحقق من النص"
            })
        }
        CorpusState.Unavailable -> Column(
            Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("تعذّر التحقق من النسخة المحلية للنص القرآني.", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onRetry) { Text("إعادة المحاولة") }
        }
        is CorpusState.Ready -> content(state.index)
    }
}
