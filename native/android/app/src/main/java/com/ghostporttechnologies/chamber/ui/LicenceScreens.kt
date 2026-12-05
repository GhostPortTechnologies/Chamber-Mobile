package com.ghostporttechnologies.chamber.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostporttechnologies.chamber.R
import com.ghostporttechnologies.chamber.data.Licences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Settings > Open-source licences (T-0425): what the app is built from, each with its licence text. */

/** The two lists, read from the files the build writes, once per run of the app and never on the main thread. */
object LicenceFiles {
    class Lists(val libraries: List<Licences.Item>, val inside: List<Licences.Item>) {
        fun find(key: String) = libraries.firstOrNull { it.key == key } ?: inside.firstOrNull { it.key == key }
    }

    @Volatile private var lists: Lists? = null

    suspend fun load(context: Context): Lists = lists ?: withContext(Dispatchers.IO) {
        fun read(id: Int) = context.resources.openRawResource(id).bufferedReader().use { it.readText() }
        Lists(Licences.libraries(read(R.raw.aboutlibraries)), Licences.googleNotices(read(R.raw.google_notices)))
    }.also { lists = it }
}

private val LINK = TextLinkStyles(SpanStyle(color = ChamberColors.Accent, textDecoration = TextDecoration.Underline))

/** A web address that opens in the browser only when tapped, and always shows itself. */
@Composable
private fun Address(url: String) {
    Text(buildAnnotatedString { withLink(LinkAnnotation.Url(url, LINK)) { append(url) } }, fontSize = 12.sp)
}

@Composable
private fun loadLists(): Result<LicenceFiles.Lists>? {
    val context = LocalContext.current
    val loaded by produceState<Result<LicenceFiles.Lists>?>(null) { value = runCatching { LicenceFiles.load(context) } }
    return loaded
}

@Composable
private fun NotLoaded(loaded: Result<LicenceFiles.Lists>?) {
    val problem = loaded?.exceptionOrNull()
    if (problem == null) Dim("Loading…", Modifier.padding(16.dp))
    else Text("The licences list didn't load: ${problem.message ?: problem.javaClass.simpleName}", color = ChamberColors.Danger,
        fontSize = 13.sp, modifier = Modifier.padding(16.dp))
}

@Composable
fun LicencesScreen(
    query: String, onQuery: (String) -> Unit, list: LazyListState, onBack: () -> Unit, onLock: () -> Unit, onOpen: (String) -> Unit,
) {
    val loaded = loadLists()
    Column(Modifier.fillMaxSize()) {
        WebHeader("Open-source licences", onBack = onBack, onLock = onLock)
        val lists = loaded?.getOrNull()
        if (lists == null) NotLoaded(loaded) else LicenceList(lists, query, onQuery, list, onOpen)
    }
}

@Composable
private fun LicenceList(lists: LicenceFiles.Lists, query: String, onQuery: (String) -> Unit, list: LazyListState, onOpen: (String) -> Unit) {
    val libraries = remember(lists, query) { Licences.filter(lists.libraries, query) }
    val inside = remember(lists, query) { Licences.filter(lists.inside, query) }
    LazyColumn(
        Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "intro") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Chamber for Android is built with this open-source code. Tap one to read its licence.", fontSize = 13.sp)
                WebField(query, onQuery, placeholder = "Filter by name")
            }
        }
        item(key = "libraries") { SectionTitle("Libraries (${libraries.size})") }
        items(libraries, key = { it.key }) { LicenceRow(it) { onOpen(it.key) } }
        item(key = "inside") {
            Column {
                SectionTitle("Inside Google Play services and Firebase (${inside.size})")
                Dim("Google's libraries above contain this code. The notices are Google's own, from inside each library.",
                    Modifier.padding(horizontal = 12.dp))
            }
        }
        items(inside, key = { it.key }) { LicenceRow(it) { onOpen(it.key) } }
        if (libraries.isEmpty() && inside.isEmpty()) item(key = "none") { Dim("Nothing matches \"${query.trim()}\".", Modifier.padding(12.dp)) }
    }
}

@Composable
private fun LicenceRow(item: Licences.Item, onClick: () -> Unit) {
    WebCard(onClick, Modifier.semantics { role = Role.Button }) {
        Text(item.name, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        item.coordinates?.takeIf { it != item.name }?.let { Dim(it) }
        if (item.inside.isNotEmpty()) Dim("In " + item.inside.joinToString(", "))
        Text(item.licences.joinToString(", ") { it.name }, fontSize = 11.sp, color = ChamberColors.AccentDim)
    }
}

@Composable
fun LicenceScreen(key: String, onBack: () -> Unit, onLock: () -> Unit) {
    val loaded = loadLists()
    Column(Modifier.fillMaxSize()) {
        val item = loaded?.getOrNull()?.find(key)
        WebHeader(item?.name ?: "Open-source licences", onBack = onBack, onLock = onLock)
        when {
            item != null -> LicenceText(item)
            loaded?.isSuccess == true -> Dim("This entry is no longer in the list.", Modifier.padding(16.dp))
            else -> NotLoaded(loaded)
        }
    }
}

@Composable
private fun LicenceText(item: Licences.Item) {
    val texts = remember(item) { item.licences.map { it to it.text?.let(Licences::paragraphs) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "about") {
            WebPanel {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(item.name, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    item.coordinates?.takeIf { it != item.name }?.let { Dim(it, size = 12) }
                    item.website?.let { Address(it) }
                    if (item.inside.isNotEmpty()) Dim("Inside " + item.inside.joinToString(", "), size = 12)
                }
            }
        }
        texts.forEachIndexed { i, (licence, paragraphs) ->
            item(key = "licence-$i") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionTitle(licence.name)
                    licence.url?.let { Column(Modifier.padding(horizontal = 12.dp)) { Address(it) } }
                    if (paragraphs == null) Dim("This build has no text for this licence.", Modifier.padding(horizontal = 12.dp))
                }
            }
            if (paragraphs != null) items(paragraphs.size, key = { "licence-$i-$it" }) { p ->
                Text(paragraphs[p], fontSize = 12.sp, lineHeight = 17.sp, color = ChamberColors.Text, modifier = Modifier.padding(horizontal = 12.dp))
            }
        }
    }
}
