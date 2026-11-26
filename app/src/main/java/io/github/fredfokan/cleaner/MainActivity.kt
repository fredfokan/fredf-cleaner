package io.github.fredfokan.cleaner

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.LruCache
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

private val Bg = Color(0xFF07000F)
private val Cyan = Color(0xFF00F0FF)
private val Magenta = Color(0xFFFF2A6D)
private val Yellow = Color(0xFFF9F002)
private val Green = Color(0xFF39FF14)
private val Dim = Color(0xFF6B5B95)
private val Ink = Color(0xFFE6E1FF)
private val Mono = FontFamily.Monospace

class MainActivity : ComponentActivity() {
    /** Incrémenté à chaque changement d'état Shizuku ou retour dans l'appli : force un recalcul. */
    private val tick = mutableIntStateOf(0)
    private fun bump() = runOnUiThread { tick.intValue++ }

    private val onBinder = Shizuku.OnBinderReceivedListener { bump() }
    private val onDead = Shizuku.OnBinderDeadListener { bump() }
    private val onPerm = Shizuku.OnRequestPermissionResultListener { _, _ -> bump() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        Shizuku.addBinderReceivedListenerSticky(onBinder)
        Shizuku.addBinderDeadListener(onDead)
        Shizuku.addRequestPermissionResultListener(onPerm)
        setContent { App(tick) }
    }

    override fun onResume() { super.onResume(); bump() }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(onBinder)
        Shizuku.removeBinderDeadListener(onDead)
        Shizuku.removeRequestPermissionResultListener(onPerm)
        super.onDestroy()
    }
}

private enum class Shz { ONLINE, ASK, OFFLINE }

/** Action destructive en attente de confirmation. */
private class Confirm(val title: String, val text: String, val run: () -> Unit)

private fun neon(color: Color, size: Int, weight: FontWeight = FontWeight.Normal, glow: Float = 18f) = TextStyle(
    color = color, fontFamily = Mono, fontSize = size.sp, fontWeight = weight,
    shadow = Shadow(color = color, offset = Offset.Zero, blurRadius = glow),
)

private fun cutCorners(cut: Float) = GenericShape { s, _ ->
    moveTo(cut, 0f); lineTo(s.width, 0f); lineTo(s.width, s.height - cut)
    lineTo(s.width - cut, s.height); lineTo(0f, s.height); lineTo(0f, cut); close()
}
private val CutCorners = cutCorners(36f)
private val SmallCut = cutCorners(18f)

private val iconCache = LruCache<String, ImageBitmap>(300)

@Composable
fun App(tick: State<Int>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val t = tick.value
    val shz = remember(t) { if (Shell.granted()) Shz.ONLINE else if (Shell.binderAlive()) Shz.ASK else Shz.OFFLINE }
    val usage = remember(t) { Apps.hasUsageAccess(ctx) }

    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var storage by remember { mutableStateOf(Apps.storage()) }
    var loading by remember { mutableStateOf(true) }
    var filter by remember { mutableStateOf(Filter.USER) }
    var sort by remember { mutableStateOf(Sort.SIZE) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    val log = remember { mutableStateListOf<CmdResult>() }
    val picked = remember { mutableStateListOf<String>() }
    var busy by remember { mutableStateOf<String?>(null) }

    fun reload() = scope.launch {
        loading = true
        apps = withContext(Dispatchers.IO) { Apps.load(ctx) }
        storage = Apps.storage()
        loading = false
    }
    LaunchedEffect(usage) { reload() }

    fun exec(cmd: String, after: () -> Unit = {}) = scope.launch {
        val r = Shell.run(cmd)
        log.add(0, r)
        if (log.size > 30) log.removeAt(log.lastIndex)
        Toast.makeText(ctx, if (r.ok) "OK" else "Échec : ${r.out.take(120)}", Toast.LENGTH_SHORT).show()
        after()
        reload()
    }

    /** Lance une commande par paquet, l'une après l'autre, puis un seul rechargement. */
    fun batch(verb: String, cmd: (String) -> String) = scope.launch {
        val todo = picked.toList().filter { !isProtected(it) }
        var ok = 0
        todo.forEachIndexed { i, p ->
            busy = "$verb ${i + 1}/${todo.size} · $p"
            val r = Shell.run(cmd(Shell.safe(p)))
            log.add(0, r); if (r.ok) ok++
        }
        while (log.size > 30) log.removeAt(log.lastIndex)
        busy = null
        picked.clear()
        Toast.makeText(ctx, "$verb : $ok/${todo.size} OK", Toast.LENGTH_LONG).show()
        reload()
    }

    fun grantUsage() {
        if (shz == Shz.ONLINE) exec("appops set ${ctx.packageName} GET_USAGE_STATS allow")
        else runCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
    }

    val current = selected?.let { p -> apps.firstOrNull { it.pkg == p } }
    BackHandler(enabled = confirm != null || current != null || searching || picked.isNotEmpty()) {
        when {
            confirm != null -> confirm = null
            current != null -> selected = null
            picked.isNotEmpty() -> picked.clear()
            else -> { searching = false; query = "" }
        }
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF12002B), Bg, Color(0xFF00121A))))) {
        GridBackground()
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
            GlitchTitle()
            Text(
                "SYS SCAN · ${apps.count { it.installed }} APPS · ${bytes(storage.free)} LIBRES / ${bytes(storage.total)}",
                style = neon(Magenta, 11),
            )
            Spacer(Modifier.height(6.dp))
            StorageBar(storage)
            Spacer(Modifier.height(8.dp))
            ShizukuChip(shz) { if (shz == Shz.ASK) Shell.request() else openShizuku(ctx) }
            if (!usage) UsageBanner(::grantUsage)
            Spacer(Modifier.height(10.dp))

            if (current != null) {
                Detail(current, shz == Shz.ONLINE, log, onBack = { selected = null }, exec = { c, a -> exec(c, a) }, ask = { confirm = it })
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Filter.entries.forEach { f ->
                        Tab(f.label, filter == f, Modifier.weight(1f)) { filter = f; picked.clear() }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    NeonButton("[ ⇅ ${sort.label} ]", Yellow) { sort = Sort.entries[(sort.ordinal + 1) % Sort.entries.size] }
                    NeonButton("[ SCAN ]", Cyan) { searching = !searching; if (!searching) query = "" }
                    Spacer(Modifier.weight(1f))
                    NeonButton(if (loading) "[ … ]" else "[ ↻ ]", Green) { if (!loading) reload() }
                }
                Spacer(Modifier.height(8.dp))
                if (searching) SearchField(query) { query = it }
                val shown = remember(apps, filter, sort, query) { Apps.sorted(Apps.filtered(apps, filter, query), sort) }
                Text(
                    "// ${shown.size} ${if (shown.size > 1) "PAQUETS" else "PAQUET"} · ${bytes(shown.sumOf { it.totalBytes })}",
                    style = neon(Cyan, 12), modifier = Modifier.padding(vertical = 4.dp),
                )
                if (filter == Filter.BLOAT) Text(
                    "> appui long pour sélectionner · retrait restaurable depuis RETIRÉES",
                    style = neon(Dim, 11, glow = 0f), modifier = Modifier.padding(bottom = 4.dp),
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (loading && apps.isEmpty()) Text("> scanning /data/app…", style = neon(Green, 14), modifier = Modifier.align(Alignment.Center))
                    else AppList(
                        shown, filter, sort, picked,
                        open = { if (picked.isNotEmpty()) toggle(picked, it.pkg) else selected = it.pkg },
                        pick = { toggle(picked, it.pkg) },
                    )
                }
                busy?.let { Text("> $it", style = neon(Green, 12, glow = 8f), maxLines = 1, modifier = Modifier.padding(top = 6.dp)) }
                if (picked.isNotEmpty() && busy == null) BatchBar(
                    picked, shown, filter, shz == Shz.ONLINE,
                    selectAll = { shown.forEach { if (it.pkg !in picked && !isProtected(it.pkg)) picked.add(it.pkg) } },
                    run = { title, text, verb, cmd -> confirm = Confirm(title, text) { batch(verb, cmd) } },
                )
            }
        }
        Scanlines()
        confirm?.let { c -> ConfirmDialog(c, onCancel = { confirm = null }) { confirm = null; c.run() } }
    }
}

@Composable
private fun Text(text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) =
    androidx.compose.material3.Text(text, style = style, modifier = modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

@Composable
private fun GlitchTitle() {
    val tr = rememberInfiniteTransition(label = "glitch")
    val tick by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "g")
    val glitching = tick > 0.93f
    val dx = if (glitching) Random.nextInt(-6, 7).toFloat() else 0f
    Box {
        val style = neon(Cyan, 28, FontWeight.Bold)
        if (glitching) {
            Text("FREDF//CLEANER", style = style.copy(color = Magenta), modifier = Modifier.offset(x = dx.dp))
            Text("FREDF//CLEANER", style = style.copy(color = Yellow), modifier = Modifier.offset(x = (-dx / 2).dp).alpha(0.6f))
        }
        Text("FREDF//CLEANER", style = style)
    }
}

@Composable
private fun StorageBar(s: Storage) {
    val used = if (s.total > 0) (s.total - s.free).toFloat() / s.total else 0f
    val color = if (used > 0.9f) Magenta else if (used > 0.75f) Yellow else Cyan
    Box(Modifier.fillMaxWidth().height(8.dp).border(1.dp, color.copy(alpha = 0.6f))) {
        Box(Modifier.fillMaxWidth(used).height(8.dp).background(color.copy(alpha = 0.7f)))
    }
}

@Composable
private fun ShizukuChip(state: Shz, onClick: () -> Unit) {
    val (color, text) = when (state) {
        Shz.ONLINE -> Green to "● SHIZUKU ONLINE · accès shell"
        Shz.ASK -> Yellow to "◐ SHIZUKU · toucher pour autoriser"
        Shz.OFFLINE -> Magenta to "○ SHIZUKU OFFLINE · mode limité"
    }
    Text(text, style = neon(color, 12, FontWeight.Bold, glow = 10f), modifier = Modifier.noRipple(onClick).padding(vertical = 2.dp))
}

@Composable
private fun UsageBanner(onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).background(Color.Black.copy(alpha = 0.6f)).border(1.dp, Yellow)
            .noRipple(onClick).padding(10.dp),
    ) {
        Text("> accès à l'utilisation refusé", style = neon(Yellow, 12, glow = 8f))
        Text("> tailles des données et inactivité inconnues — toucher pour activer", style = neon(Dim, 11, glow = 0f))
    }
}

@Composable
private fun NeonButton(label: String, color: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = if (enabled) color else Dim
    Box(
        modifier.clip(SmallCut)
            .background(c.copy(alpha = 0.12f))
            .border(1.5.dp, c, SmallCut)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = neon(c, 13, FontWeight.Bold, glow = if (enabled) 18f else 0f), maxLines = 1)
    }
}

@Composable
private fun Tab(label: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = if (active) Magenta else Dim
    Box(
        modifier.clip(SmallCut).background(c.copy(alpha = if (active) 0.18f else 0.05f))
            .border(1.5.dp, c, SmallCut).clickable(onClick = onClick).padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = neon(if (active) Ink else Dim, 13, FontWeight.Bold, glow = if (active) 14f else 0f), maxLines = 1) }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp).background(Color.Black.copy(alpha = 0.6f)).border(1.dp, Green)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("> ", style = neon(Green, 16, FontWeight.Bold))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text("grep appli ou paquet…", style = neon(Dim, 16, glow = 0f))
            BasicTextField(
                value = query, onValueChange = onChange, singleLine = true,
                textStyle = neon(Green, 16), cursorBrush = SolidColor(Green),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        if (query.isNotEmpty()) Text("✕", style = neon(Magenta, 18), modifier = Modifier.noRipple { onChange("") }.padding(start = 8.dp))
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun AppIcon(pkg: String, size: Int = 40) {
    val ctx = LocalContext.current
    val img by produceState(iconCache.get(pkg), pkg) {
        if (value == null) value = withContext(Dispatchers.IO) {
            runCatching {
                ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap().also { iconCache.put(pkg, it) }
            }.getOrNull()
        }
    }
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        img?.let { Image(it, null, Modifier.size(size.dp)) } ?: Text("▣", style = neon(Dim, (size * 0.6).toInt(), glow = 0f))
    }
}

@Composable
private fun AppList(
    list: List<AppEntry>, filter: Filter, sort: Sort, picked: List<String>,
    open: (AppEntry) -> Unit, pick: (AppEntry) -> Unit,
) {
    val state = rememberLazyListState()
    LaunchedEffect(filter, sort) { state.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(list, key = { it.pkg }) { AppRow(it, it.pkg in picked, picked.isNotEmpty(), { pick(it) }) { open(it) } }
        if (list.isEmpty()) item { Text("> aucun paquet", style = neon(Dim, 14), modifier = Modifier.padding(24.dp)) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(a: AppEntry, checked: Boolean, picking: Boolean, onLong: () -> Unit, onClick: () -> Unit) {
    val idleDays = if (a.lastUsed > 0) (System.currentTimeMillis() - a.lastUsed) / 86_400_000L else -1
    val bar = when {
        !a.installed -> Dim
        !a.enabled -> Yellow
        idleDays < 0 || idleDays > 30 -> Magenta
        else -> Cyan
    }
    Row(
        Modifier.fillMaxWidth().background(if (checked) Green.copy(alpha = 0.12f) else bar.copy(alpha = 0.05f))
            .then(if (checked) Modifier.border(1.dp, Green) else Modifier)
            .combinedClickable(onLongClick = if (isProtected(a.pkg)) null else onLong, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(58.dp).background(if (checked) Green else bar))
        Spacer(Modifier.width(10.dp))
        if (picking) Text(if (checked) "[✓]" else if (isProtected(a.pkg)) "[⊘]" else "[ ]",
            style = neon(if (checked) Green else Dim, 13, FontWeight.Bold, glow = 8f), modifier = Modifier.padding(end = 8.dp))
        Box(Modifier.alpha(if (a.launchable) 1f else 0.4f)) { AppIcon(a.pkg) }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(a.label, style = neon(Ink, 15, glow = 0f), maxLines = 1)
            val bloat = BloatList.map[a.pkg]
            if (bloat != null) Text(
                "${bloat.risk.label} · ${bloat.desc}",
                style = neon(if (bloat.risk == Risk.SAFE) Green else Yellow, 11, glow = 4f), maxLines = 2,
            ) else Text(a.pkg, style = neon(Dim, 11, glow = 0f), maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (a.installed) Text(bytes(a.totalBytes), style = neon(Yellow, 11, glow = 6f))
                Text(ago(a.lastUsed), style = neon(if (idleDays in 0..30) Green else Magenta, 11, glow = 6f))
                if (!a.enabled && a.installed) Text("DÉSACTIVÉE", style = neon(Yellow, 11, FontWeight.Bold, glow = 6f))
            }
        }
        Text("▸", style = neon(bar, 18), modifier = Modifier.padding(end = 12.dp))
    }
}

private fun toggle(list: MutableList<String>, pkg: String) {
    if (pkg in list) list.remove(pkg) else if (!isProtected(pkg)) list.add(pkg)
}

/** Barre d'actions groupées, visible dès qu'au moins une appli est sélectionnée. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BatchBar(
    picked: MutableList<String>, shown: List<AppEntry>, filter: Filter, shell: Boolean,
    selectAll: () -> Unit, run: (String, String, String, (String) -> String) -> Unit,
) {
    val n = picked.size
    val size = shown.filter { it.pkg in picked }.sumOf { it.totalBytes }
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(SmallCut).background(Color(0xFF0B1A10)).border(1.5.dp, Green, SmallCut).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("// $n SÉLECTIONNÉE${if (n > 1) "S" else ""} · ${bytes(size)}", style = neon(Green, 12, FontWeight.Bold, glow = 8f))
        if (!shell) Text("> Shizuku requis pour les actions groupées", style = neon(Magenta, 11, glow = 6f))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonButton("[ TOUT ]", Cyan, onClick = selectAll)
            NeonButton("[ ✕ ]", Dim) { picked.clear() }
            if (filter == Filter.REMOVED) {
                NeonButton("[ RESTAURER ]", Green, enabled = shell) {
                    run("RESTAURER $n APPLI(S) ?", "Elles reviennent dans leur version d'usine.", "RESTAURER") { "cmd package install-existing $it" }
                }
            } else {
                NeonButton("[ STOP ]", Yellow, enabled = shell) {
                    run("FORCER L'ARRÊT ($n) ?", "Les applis sélectionnées seront arrêtées.", "STOP") { "am force-stop $it" }
                }
                NeonButton("[ DÉSACTIVER ]", Magenta, enabled = shell) {
                    run("DÉSACTIVER $n APPLI(S) ?", "Elles disparaissent et ne tournent plus. Réversible avec ACTIVER.", "DÉSACTIVER") { "pm disable-user --user 0 $it" }
                }
                NeonButton("[ RETIRER ]", Magenta, enabled = shell) {
                    run(
                        "RETIRER $n APPLI(S) ?",
                        "Désinstallées pour ton profil (pm uninstall --user 0) : données effacées, appli restaurable depuis l'onglet RETIRÉES si elle était préinstallée.",
                        "RETIRER",
                    ) { "pm uninstall --user 0 $it" }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Detail(
    a: AppEntry, shell: Boolean, log: List<CmdResult>, onBack: () -> Unit,
    exec: (String, () -> Unit) -> Unit, ask: (Confirm) -> Unit,
) {
    val ctx = LocalContext.current
    val pkg = Shell.safe(a.pkg)
    val locked = isProtected(pkg)
    var permsTick by remember { mutableIntStateOf(0) }
    val perms by produceState(emptyList<Perm>(), a, permsTick) { value = withContext(Dispatchers.IO) { Apps.permissions(ctx, pkg) } }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NeonButton("[ ◂ ]", Yellow, onClick = onBack)
                Spacer(Modifier.width(12.dp))
                AppIcon(pkg, 48)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.label, style = neon(Cyan, 18, FontWeight.Bold), maxLines = 2)
                    Text(pkg, style = neon(Dim, 11, glow = 0f), maxLines = 2)
                }
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().clip(CutCorners).background(Magenta.copy(alpha = 0.06f)).border(1.5.dp, Magenta, CutCorners).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Kv("version", a.version)
                Kv("type", if (a.system) "système" else "utilisateur")
                Kv("état", when { !a.installed -> "retirée (restaurable)"; !a.enabled -> "désactivée"; else -> "active" })
                Kv("installée", day(a.firstInstall))
                Kv("mise à jour", day(a.lastUpdate))
                Kv("dernier usage", ago(a.lastUsed))
                if (a.installed) {
                    Kv("apk", bytes(a.apkBytes))
                    Kv("données", bytes(a.dataBytes - a.cacheBytes))
                    Kv("cache", bytes(a.cacheBytes))
                    Kv("total", bytes(a.totalBytes), Yellow)
                }
                if (locked) Text("⚠ paquet vital : actions risquées bloquées", style = neon(Yellow, 12, glow = 8f), modifier = Modifier.padding(top = 6.dp))
                if (!shell) Text("> Shizuku offline : actions avancées indisponibles", style = neon(Magenta, 12, glow = 8f), modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!a.installed) {
                    NeonButton("[ RESTAURER ]", Green, enabled = shell) { exec("cmd package install-existing $pkg") {} }
                } else {
                    val launch = ctx.packageManager.getLaunchIntentForPackage(pkg)
                    NeonButton("[ OUVRIR ]", Cyan, enabled = a.enabled && launch != null) { runCatching { ctx.startActivity(launch) } }
                    NeonButton("[ INFOS ]", Cyan) {
                        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
                    }
                    NeonButton("[ STOP ]", Yellow, enabled = shell && !locked) { exec("am force-stop $pkg") {} }
                    NeonButton("[ VIDER CACHE ]", Yellow, enabled = shell && a.cacheBytes > 0) { exec("pm clear --cache-only $pkg") {} }
                    NeonButton("[ SAUVER APK ]", Green, enabled = shell) {
                        val dir = "/sdcard/Download/fredf-cleaner/$pkg-${a.version.replace(Regex("[^A-Za-z0-9._-]"), "_")}"
                        val cps = a.apkPaths.joinToString(" && ") { "cp '$it' '$dir/'" }
                        exec("mkdir -p '$dir' && $cps && echo $dir") {}
                    }
                    if (a.enabled) NeonButton("[ DÉSACTIVER ]", Magenta, enabled = shell && !locked) {
                        ask(Confirm("DÉSACTIVER ${a.label} ?", "L'appli disparaît et ne tourne plus. Réversible avec ACTIVER.") {
                            exec("pm disable-user --user 0 $pkg") {}
                        })
                    } else NeonButton("[ ACTIVER ]", Green, enabled = shell) { exec("pm enable $pkg") {} }
                    NeonButton("[ EFFACER DONNÉES ]", Magenta, enabled = shell && !locked) {
                        ask(Confirm("EFFACER LES DONNÉES ?", "Comptes, réglages et fichiers de ${a.label} seront supprimés. Irréversible.") {
                            exec("pm clear $pkg") {}
                        })
                    }
                    NeonButton("[ DÉSINSTALLER ]", Magenta, enabled = !locked && (shell || !a.system)) {
                        when {
                            a.system -> ask(Confirm("RETIRER ${a.label} ?", "Appli système : retirée pour ton profil seulement, restaurable dans l'onglet RETIRÉES.") {
                                exec("pm uninstall --user 0 $pkg") {}
                            })
                            shell -> ask(Confirm("DÉSINSTALLER ${a.label} ?", "L'appli et ses données seront supprimées.") {
                                exec("pm uninstall $pkg") { onBack() }
                            })
                            else -> ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))
                        }
                    }
                }
            }
        }
        if (perms.isNotEmpty()) {
            item { Text("// PERMISSIONS SENSIBLES${if (shell) " · toucher pour basculer" else ""}", style = neon(Cyan, 12), modifier = Modifier.padding(top = 4.dp)) }
            items(perms, key = { it.name }) { p ->
                Row(
                    Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.4f))
                        .clickable(enabled = shell && a.installed) {
                            exec("pm ${if (p.granted) "revoke" else "grant"} $pkg ${Shell.safe(p.name)}") { permsTick++ }
                        }.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (p.granted) "[✓]" else "[ ]", style = neon(if (p.granted) Green else Dim, 13, FontWeight.Bold, glow = 8f))
                    Spacer(Modifier.width(10.dp))
                    Text(p.short, style = neon(if (p.granted) Ink else Dim, 13, glow = 0f), maxLines = 1)
                }
            }
        }
        if (log.isNotEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(top = 6.dp).background(Color.Black.copy(alpha = 0.7f)).border(1.dp, Dim).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("// TERMINAL", style = neon(Dim, 11, glow = 0f))
                    log.take(8).forEach { r ->
                        Text("shell@fredf:~$ ${r.cmd}", style = neon(Green, 11, glow = 6f))
                        if (r.out.isNotBlank()) Text(r.out.take(300), style = neon(if (r.ok) Ink else Magenta, 11, glow = 0f))
                    }
                }
            }
        }
    }
}

@Composable
private fun Kv(k: String, v: String, color: Color = Ink) {
    Row {
        Text(k.padEnd(14, '.'), style = neon(Dim, 12, glow = 0f))
        Text(" $v", style = neon(color, 12, glow = if (color == Ink) 0f else 8f), maxLines = 1)
    }
}

@Composable
private fun ConfirmDialog(c: Confirm, onCancel: () -> Unit, onOk: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.75f)).noRipple(onCancel), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(24.dp).clip(CutCorners).background(Color(0xFF14002A)).border(2.dp, Magenta, CutCorners)
                .noRipple {}.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("!! ${c.title}", style = neon(Magenta, 17, FontWeight.Bold))
            Text(c.text, style = neon(Ink, 13, glow = 0f))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton("[ ANNULER ]", Cyan, Modifier.weight(1f), onClick = onCancel)
                NeonButton("[ EXÉCUTER ]", Magenta, Modifier.weight(1f), onClick = onOk)
            }
        }
    }
}

@Composable
private fun GridBackground() {
    Canvas(Modifier.fillMaxSize().alpha(0.10f)) {
        val step = 40.dp.toPx()
        var x = 0f
        while (x < size.width) { drawLine(Magenta, Offset(x, 0f), Offset(x, size.height)); x += step }
        var y = 0f
        while (y < size.height) { drawLine(Cyan, Offset(0f, y), Offset(size.width, y)); y += step }
    }
}

@Composable
private fun Scanlines() {
    Canvas(Modifier.fillMaxSize()) {
        var y = 0f
        while (y < size.height) {
            drawLine(Color.Black.copy(alpha = 0.18f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
            y += 5f
        }
    }
}

private fun day(t: Long) = if (t <= 0) "--" else SimpleDateFormat("dd.MM.yyyy", Locale.ROOT).format(Date(t))

private fun openShizuku(ctx: Context) {
    val i = ctx.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
    if (i != null) ctx.startActivity(i) else Toast.makeText(ctx, "Installe Shizuku pour les actions avancées", Toast.LENGTH_LONG).show()
}

@Composable
private fun Modifier.noRipple(onClick: () -> Unit) =
    clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
