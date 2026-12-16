@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.maaspro

import android.content.Context
import android.os.Bundle
import java.net.HttpURLConnection
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import java.util.Calendar
import java.util.Locale

// ---------- Yardımcılar ----------
val TR = Locale("tr", "TR")
const val DAMGA = 0.00759
const val ISSIZ = 0.01
const val SSK = 0.14
const val ISTISNA_1 = 0.15   // ilk 6 ay
const val ISTISNA_2 = 0.20   // ikinci 6 ay
const val GECE_CARPAN = 10   // gece çalışılan her gün için 10 saat kabul edilir
fun fmt(d: Double): String = String.format(TR, "%.2f", d)          // 232,23
fun r2(d: Double): Double = Math.round(d * 100.0) / 100.0
fun parse(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

// ---------- Kayıt ----------
val DEF = mapOf(
    "vergi" to "0,15", "saat" to "8",
    "asgBrut" to "33030", "asgNet" to "28075,5",           // Her yıl kontrol edin / internetten güncelleyin
    "url" to "https://raw.githubusercontent.com/fk23-tech/4DMaasPro/main/asgari-ucret.json",
    "asgariYil" to "", "asgariKaynak" to "", "tema" to "sistem",
    "izinGun" to "0", "yolTipi" to "2"
)
val KEYS = listOf(
    "brut", "riskCalisma", "yil", "hizmetTutar", "sosyal", "giyim",
    "riskOran", "geceFark", "gSaat", "bilet", "yolTipi", "tatilGun", "saat", "vergi", "sendika", "istDonem",
    "asgBrut", "asgNet", "url", "asgariYil", "asgariKaynak", "zamYedek", "ay", "kyil", "kayit", "zGun", "zAy", "zamBilgi", "zamlar", "zDon", "tisAy", "izinGun", "tema"
)

class AppState(ctx: Context) {
    private val appContext = ctx.applicationContext
    private val sp = ctx.getSharedPreferences("maas", Context.MODE_PRIVATE)
    private val m = mutableStateMapOf<String, String>()
    init {
        KEYS.forEach { m[it] = sp.getString(it, DEF[it] ?: "") ?: "" }
        // Önceki sürümde URL boş ve ücret uygulama içi veriden geliyordu; varsayılan GitHub kaynağına geçir.
        if (m["url"].isNullOrBlank() &&
            (m["asgariKaynak"] == "Uygulama verisi" || m["asgariYil"].isNullOrBlank())) {
            m["url"] = DEF["url"] ?: ""
            sp.edit().putString("url", m["url"]).apply()
        }
        // JSON kaynağı sabittir; adres kullanıcı arayüzünde gösterilmez.
        if (m["url"] != DEF["url"]) {
            m["url"] = DEF["url"] ?: ""
            sp.edit().putString("url", m["url"]).apply()
        }
        // Yeni kurulumda internet güncellemesi başarısız olsa bile ücretler uygulamadaki JSON'dan hazır olsun.
        if (m["asgariYil"].isNullOrBlank() || m["asgBrut"].isNullOrBlank() || m["asgNet"].isNullOrBlank()) {
            runCatching { bundledMinimumWageJson() }.getOrNull()?.let { json ->
                val gross = json.optDouble("asgariBrut", Double.NaN)
                val net = json.optDouble("asgariNet", Double.NaN)
                val year = json.optInt("yil", Calendar.getInstance().get(Calendar.YEAR))
                if (gross.isFinite() && gross > 0 && net.isFinite() && net > 0 && year in 2000..2100) {
                    this["asgBrut"] = gross.toString().replace('.', ',')
                    this["asgNet"] = net.toString().replace('.', ',')
                    this["asgariYil"] = year.toString()
                    this["asgariKaynak"] = "Uygulama verisi"
                }
            }
        }
        val c = Calendar.getInstance()
        if (m["ay"].isNullOrEmpty()) m["ay"] = (c.get(Calendar.MONTH) + 1).toString()
        // Eski sürümde kayıt yılı yanlışlıkla "Çalıştığı Yıl" alanına yazılmıştı: bozuk değeri temizle
        if ((m["yil"]?.toIntOrNull() ?: 0) >= 1990) { m["yil"] = ""; sp.edit().putString("yil", "").apply() }
        if (m["kyil"].isNullOrEmpty()) m["kyil"] = c.get(Calendar.YEAR).toString()
        if (m["zamlar"].isNullOrEmpty() && !m["zamBilgi"].isNullOrEmpty()) m["zamlar"] = m["zamBilgi"] ?: ""
    }
    operator fun get(k: String): String = m[k] ?: ""
    operator fun set(k: String, v: String) { m[k] = v; sp.edit().putString(k, v).apply() }
    fun num(k: String): Double? = parse(this[k])
    fun bundledMinimumWageJson(): JSONObject = appContext.assets.open("asgari-ucret.json")
        .bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
    /** 1 = ilk altı ay, 2 = ikinci altı ay. Seçilmediyse takvim ayına göre otomatik. */
    fun donem(): Int = if ((this["ay"].toIntOrNull() ?: 1) <= 6) 1 else 2
}

suspend fun refresh(s: AppState): Boolean = try {
    val address = s["url"].trim()
    val (j, source) = if (address.isBlank()) {
        withContext(Dispatchers.IO) { s.bundledMinimumWageJson() } to "Uygulama verisi"
    } else {
        val endpoint = URL(address)
        require(endpoint.protocol == "https")
        withContext(Dispatchers.IO) {
            val connection = endpoint.openConnection() as HttpURLConnection
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.requestMethod = "GET"
            connection.useCaches = false
            connection.setRequestProperty("Cache-Control", "no-cache")
            connection.setRequestProperty("Pragma", "no-cache")
            connection.setRequestProperty("Accept", "application/json")
            try {
                require(connection.responseCode in 200..299)
                JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            } finally { connection.disconnect() }
        } to "GitHub"
    }
    val gross = j.getDouble("asgariBrut").also { require(it.isFinite() && it > 0) }
    val net = j.getDouble("asgariNet").also { require(it.isFinite() && it > 0) }
    val year = j.getInt("yil").also { require(it in 2000..2100) }
    s["asgBrut"] = gross.toString().replace('.', ',')
    s["asgNet"] = net.toString().replace('.', ',')
    s["asgariYil"] = year.toString()
    s["asgariKaynak"] = source
    true
} catch (e: Exception) { false }

// ---------- Hesaplama ----------
class CalcResult(
    val aylik: Double, val hizmet: Double, val risk: Double, val riskGun: Double,
    val geceGun: Double, val geceSaat: Double, val izinGun: Double, val yolTutar: Double,
    val yolBilet: Double, val yolVergi: Double, val yolCarpani: Double, val yolRiskGun: Double,
    val geceZam: Double, val tatil: Double, val toplamBrut: Double,
    val damgaO: Double, val damgaI: Double, val damga: Double, val issiz: Double,
    val ssk: Double, val sendika: Double, val istisna: Double, val gvO: Double,
    val gv: Double, val toplamKesinti: Double, val net: Double,
    val pre: Int, val post: Int, val sosyalE: Double, val giyimE: Double
)

fun calc(s: AppState): CalcResult? {
    val need = listOf(
        "brut", "riskCalisma", "yil", "hizmetTutar", "sosyal", "giyim",
        "riskOran", "geceFark", "gSaat", "bilet", "sendika", "vergi",
        "asgBrut", "asgNet"
    )
    val n = need.associateWith { s.num(it)?.takeIf { v -> v.isFinite() && v >= 0 } ?: return null }
    val izinGun = (s.num("izinGun") ?: 0.0).takeIf { it.isFinite() && it >= 0 } ?: return null
    val primGun = primGunuHesap(s).toDouble()
    if (izinGun > primGun) return null
    val yolCarpani = s["yolTipi"].toIntOrNull()?.takeIf { it == 2 || it == 4 }?.toDouble() ?: return null
    val oran = if (s.donem() == 1) ISTISNA_1 else ISTISNA_2
    val tatilGun = s.num("tatilGun") ?: 0.0

    // Zam: bordro dönemi (ayın 15'i - ertesi ayın 14'ü) zamsız ve zamlı günlere bölünür
    var bE = n["brut"]!!
    var sE = n["sosyal"]!!
    var gE = n["giyim"]!!
    var a0: Double? = null
    var pre = 0
    var post = 0
    val zl = zamlar(s)
    val tt = (s["kyil"].toIntOrNull() ?: 0) * 12 + (s["ay"].toIntOrNull() ?: 0)
    for (i in zl.indices) {
        val zz = zl[i]
        val p = zz.zy * 12 + zz.zm
        if (tt > p) continue
        if (tt < p) {
            bE = zz.b; sE = zz.so; gE = zz.g
        } else {
            val nx = zl.getOrNull(i + 1)
            val nb = nx?.b ?: n["brut"]!!
            val ns = nx?.so ?: n["sosyal"]!!
            val ng = nx?.g ?: n["giyim"]!!
            pre = zz.pre
            post = if (zz.post >= 0) zz.post else primGunuHesap(s) - zz.pre
            val tot = pre + post
            val a = zz.b * pre + nb * post
            a0 = a
            bE = a / tot
            sE = r2((zz.so * pre + ns * post) / tot)
            gE = r2((zz.g * pre + ng * post) / tot)
        }
        break
    }
    val aylik = r2(a0 ?: (bE * primGunuHesap(s)))
    val hizmet = r2(n["yil"]!! * n["hizmetTutar"]!!)
    val riskGun = maxOf(0.0, n["riskCalisma"]!! - izinGun)
    val geceGun = maxOf(0.0, n["gSaat"]!! - izinGun)
    val risk = r2((bE * n["riskOran"]!!) * riskGun)
    val geceSaat = geceGun * GECE_CARPAN
    val geceZam = r2(((bE / 7.5) * n["geceFark"]!!) * geceSaat)
    val tatil = r2((bE * tatilGun) * 2)
    val yolRiskGun = riskGun
    val yolTutar = r2(n["bilet"]!! * (1 + n["vergi"]!!) * yolRiskGun * yolCarpani)
    val tb = r2(aylik + hizmet + sE + gE + risk + geceZam + yolTutar + tatil)

    val sendika = r2(bE * n["sendika"]!! / 100.0)          // sendika: yüzde (0,75 = %0,75)
    val damgaO = r2(tb * DAMGA)
    val damgaI = r2(n["asgBrut"]!! * DAMGA)
    val damga = maxOf(0.0, r2(damgaO - damgaI))
    val issiz = r2(tb * ISSIZ)
    val ssk = r2(tb * SSK)
    val istisna = r2(n["asgNet"]!! * oran)
    val gvO = r2((tb - (issiz + ssk + sendika)) * n["vergi"]!!)
    val gv = maxOf(0.0, r2(gvO - istisna))
    val tk = r2(damga + issiz + gv + ssk + sendika)
    return CalcResult(aylik, hizmet, risk, riskGun, geceGun, geceSaat, izinGun, yolTutar, n["bilet"]!!, n["vergi"]!!, yolCarpani, yolRiskGun, geceZam, tatil, tb, damgaO, damgaI, damga, issiz, ssk,
        sendika, istisna, gvO, gv, tk, r2(tb - tk), pre, post, sE, gE)
}

// ---------- Arayüz (web sürümüyle aynı tasarım) ----------
val LocalAppDark = staticCompositionLocalOf { false }
val Bg: Color
    @Composable get() = if (LocalAppDark.current) Color(0xFF0B1020) else Color(0xFFF4F5FB)
val CardC: Color
    @Composable get() = if (LocalAppDark.current) Color(0xFF151B2E) else Color(0xFFFFFFFF)
val FieldC: Color
    @Composable get() = if (LocalAppDark.current) Color(0xFF1A2240) else Color(0xFFEEF0F8)
val Line: Color
    @Composable get() = if (LocalAppDark.current) Color(0xFF2A3560) else Color(0xFFD5D9EC)
val Mint: Color
    @Composable get() = if (LocalAppDark.current) Color(0xFF34D399) else Color(0xFF0F9F6E)
val Rose: Color
    @Composable get() = if (LocalAppDark.current) Color(0xFFFB7185) else Color(0xFFE11D48)
val TextHi: Color
    @Composable get() = if (LocalAppDark.current) Color(0xFFE8ECF8) else Color(0xFF161A2E)
val TextLo: Color
    @Composable get() = if (LocalAppDark.current) Color(0xFF8A94B8) else Color(0xFF5F6A8F)
val OnMint: Color
    @Composable get() = if (LocalAppDark.current) Color(0xFF0B1020) else Color.White

val INPUTS = listOf("brut", "riskCalisma", "yil", "hizmetTutar", "sosyal",
    "giyim", "riskOran", "geceFark", "gSaat", "bilet", "sendika")
val REQUIRED_CALC_FIELDS = listOf(
    "brut", "riskCalisma", "yil", "hizmetTutar", "sosyal", "giyim", "riskOran", "geceFark",
    "gSaat", "bilet", "sendika", "vergi", "asgBrut", "asgNet"
)
@OptIn(ExperimentalFoundationApi::class)
class InputTarget(val requester: BringIntoViewRequester, var coordinates: LayoutCoordinates? = null)

val LocalInputTargets = staticCompositionLocalOf<MutableMap<String, InputTarget>> {
    error("Input targets not provided")
}
val AYLAR = listOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val s = AppState(this)
        setContent {
            val dark = when (s["tema"]) {
                "koyu" -> true
                "acik" -> false
                else -> isSystemInDarkTheme()
            }
            SideEffect {
                window.statusBarColor = if (dark) android.graphics.Color.rgb(11, 16, 32) else android.graphics.Color.rgb(244, 245, 251)
                window.navigationBarColor = if (dark) android.graphics.Color.rgb(21, 27, 46) else android.graphics.Color.WHITE
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            CompositionLocalProvider(LocalAppDark provides dark) {
                MaterialTheme(
                    colorScheme = if (dark) darkColorScheme(primary = Color(0xFF34D399), surface = Color(0xFF151B2E), onSurface = Color(0xFFE8ECF8))
                    else lightColorScheme(primary = Color(0xFF0F9F6E), surface = Color.White, onSurface = Color(0xFF161A2E))
                ) { App(s) }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun App(s: AppState) {
    var tab by remember { mutableStateOf("g") }
    var jumpTo by remember { mutableStateOf<String?>(null) }
    val inputTargets = remember { mutableMapOf<String, InputTarget>() }
    val scrollState = rememberScrollState()
    LaunchedEffect(Unit) {
        if (s["url"].isNotBlank() || s["asgariYil"].isBlank()) refresh(s)
    }
    LaunchedEffect(jumpTo, tab) {
        val target = jumpTo ?: return@LaunchedEffect
        withFrameNanos { }
        inputTargets[target]?.requester?.bringIntoView()
        withFrameNanos { }
        val coordinates = inputTargets[target]?.coordinates
        val viewport = scrollState.viewportSize
        if (coordinates != null && viewport > 0) {
            val centerY = coordinates.positionInRoot().y + coordinates.size.height / 2f
            scrollState.animateScrollBy(centerY - viewport / 2f)
        }
        jumpTo = null
    }
    val goToMissing: () -> Unit = {
        val key = firstMissingInput(s)
        if (key != null) {
            tab = when (key) {
                "sendika", "vergi" -> "k"
                "asgBrut", "asgNet" -> "a"
                "riskCalisma", "riskOran", "yil", "hizmetTutar", "sosyal", "giyim", "bilet", "geceFark" -> "a"
                else -> "g"
            }
            jumpTo = key
        }
    }
    val r = calc(s)
    CompositionLocalProvider(LocalInputTargets provides inputTargets) {
    Column(Modifier.fillMaxSize().background(Bg).verticalScroll(scrollState).padding(10.dp, 8.dp, 10.dp, 24.dp)) {
        Hero(r)
        Text("Hesaplama tahminidir; kurum ve sözleşme kurallarına göre tutarlar farklılık gösterebilir.",
            fontSize = 12.sp, color = TextLo, modifier = Modifier.padding(top = 6.dp))
        Tabs(tab) { tab = it }
        if (tab == "g" || tab == "k" || tab == "y") PerBar(s, r)
        when (tab) {
            "g" -> Gelirler(s, r, goToMissing)
            "k" -> Kesintiler(s, r, goToMissing)
            "t" -> Tediye(s)
            "z" -> Zam(s)
            "y" -> Yillik(s)
            else -> Ayarlar(s)
        }
    }
    }
}

fun firstMissingInput(s: AppState): String? = REQUIRED_CALC_FIELDS.firstOrNull { key ->
    val value = s.num(key)
    value == null || !value.isFinite() || value < 0
} ?: run {
    val leave = s.num("izinGun")
    if (leave == null || !leave.isFinite() || leave < 0 || leave > primGunuHesap(s)) "izinGun" else null
}

@Composable
fun Hero(r: CalcResult?) {
    val ink = Color(0xFFE8ECF8)
    val soft = Color(0xFF8A94B8)
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.linearGradient(listOf(Color(0xFF22306B), CardC)), RoundedCornerShape(20.dp))
            .padding(14.dp)
    ) {
        Text("4D SÜREKLİ İŞÇİ MAAŞ PRO", fontSize = 10.sp, color = soft, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 2.dp)) {
            Text(if (r != null) fmt(r.net) else "0,00", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color(0xFF34D399))
            Text(" ₺", fontSize = 16.sp, color = soft, modifier = Modifier.padding(bottom = 5.dp))
        }
        Text("Net maaş", fontSize = 11.sp, color = soft)
        val tb = r?.toplamBrut ?: 0.0
        val nf = if (r != null && tb > 0) (r.net / tb).toFloat().coerceIn(0.02f, 0.98f) else 0.5f
        Row(Modifier.padding(vertical = 7.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF2A3560))) {
            Box(Modifier.weight(nf).fillMaxHeight().background(Color(0xFF34D399)))
            Box(Modifier.weight(1f - nf).fillMaxHeight().background(Color(0xFFFB7185)))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Toplam Brüt", fontSize = 11.sp, color = soft)
                Text(r?.let { fmt(it.toplamBrut) } ?: "—", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ink)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Toplam Kesinti", fontSize = 11.sp, color = soft)
                Text(r?.let { fmt(it.toplamKesinti) } ?: "—", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFB7185))
            }
        }
    }
}

@Composable
fun Tabs(sel: String, onSel: (String) -> Unit) {
    val items = listOf("g" to "Gelirler", "k" to "Kesintiler", "t" to "Tediyeler", "z" to "Zam", "y" to "Yıllık", "a" to "Ayarlar")
    Row(
        Modifier.padding(vertical = 8.dp).fillMaxWidth().horizontalScroll(rememberScrollState())
            .background(CardC, RoundedCornerShape(12.dp)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        items.forEach { (k, t) ->
            Box(
                Modifier.widthIn(min = 54.dp).clip(RoundedCornerShape(9.dp))
                    .background(if (sel == k) Mint else Color.Transparent)
                    .clickable { onSel(k) }.padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(t, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                    color = if (sel == k) OnMint else TextLo)
            }
        }
    }
}

@Composable
fun PerBar(s: AppState, r: CalcResult?) {
    var msg by remember { mutableStateOf("Kaydet") }
    LaunchedEffect(msg) { if (msg != "Kaydet") { delay(1500); msg = "Kaydet" } }
    val now = Calendar.getInstance().get(Calendar.YEAR)
    val y = s["kyil"].toIntOrNull() ?: now
    val years = (minOf(2024, y)..maxOf(now + 1, y)).toList()
    val ay = (s["ay"].toIntOrNull() ?: 1).coerceIn(1, 12)
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        Picker("Ay", AYLAR[ay - 1], AYLAR, Modifier.weight(1f)) { s["ay"] = (it + 1).toString(); s["zDon"] = ""; s["tisAy"] = "" }
        Picker("Kayıt Yılı", y.toString(), years.map { it.toString() }, Modifier.weight(1f)) { s["kyil"] = years[it].toString() }
        Button(
            onClick = {
                if (r != null) { saveKayit(s, kayitAnahtar(s), r.toplamBrut, r.toplamKesinti, r.net); msg = "Kaydedildi ✓" }
                else msg = "Eksik alan"
            },
            colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = OnMint),
            shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.height(48.dp)
        ) { Text(msg, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
    }
}

// ---------- Sayfalar ----------
@Composable
fun Gelirler(s: AppState, r: CalcResult?, onFindMissing: () -> Unit) {
    ZamUyari(s)
    Section("Ücret") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Inp("Brüt Ücret", s["brut"], { s["brut"] = it }, Modifier.weight(1f), targetKey = "brut")
            FieldBox("Prim Günü (otomatik)", Modifier.weight(1f)) {
                Text(primEf(s).toString(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TextLo)
            }
        }
    }
    Section("Diğer") {
        Grid(s, listOf(
            Triple("Tatil Çalışma Günü (1,5)", "tatilGun", false),
            Triple("Yıllık İzin İş Günü (Pazar hariç)", "izinGun", true)
        ))
        Text("Aldığınız izinlerden \"Pazar\" günlerini düşerek yazınız.\nTatil Çalışma Günü sadece yarım gün ise \"0,5\" olarak yazınız.",
            fontSize = 12.sp, color = TextLo, modifier = Modifier.padding(top = 8.dp))
    }
    Section("Gece çalışma") {
        Grid(s, listOf(Triple("Gece Çalışma Günü (izin öncesi)", "gSaat", true)))
    }
    Section("Hesaplanan") {
        if (r == null && (s.num("izinGun") ?: 0.0) > primGunuHesap(s)) {
            Text("Yıllık izin günü seçili dönemin gün sayısından fazla olamaz.", fontSize = 13.sp, color = Rose)
        } else if (r == null) Eksik(s, onFindMissing) else Info(listOf(
            "Brüt Ücret" to fmt(s.num("brut") ?: 0.0),
            "Aylık Ücret (${primEf(s)} prim günü)" to fmt(r.aylik),
            "Hizmet Yılı Yardımı (${s["yil"]} yıl)" to fmt(r.hizmet),
            "Sosyal Yardım" to fmt(r.sosyalE),
            "Giyim Yardımı" to fmt(r.giyimE),
            "Yıllık İzin (Yıllık İzin İş Günü)" to fmt(r.izinGun),
            "Risk Prim (${fmt(r.riskGun)} gün, ${fmt((s.num("riskOran") ?: 0.0) * 100)}%)" to fmt(r.risk),
            "Gece Çalışma Tutarı (${fmt(r.geceGun)} gün, ${fmt((s.num("geceFark") ?: 0.0) * 100)}%)" to fmt(r.geceZam),
            "Yol Ücreti (Yol Çarpanı: ${r.yolCarpani.toInt()})" to fmt(r.yolTutar),
            "Tatil Çalışma Tutarı (${fmt(s.num("tatilGun") ?: 0.0)} gün)" to fmt(r.tatil),
            "TOPLAM BRÜT" to fmt(r.toplamBrut)
        ))
    }
}

@Composable
fun Kesintiler(s: AppState, r: CalcResult?, onFindMissing: () -> Unit) {
    val ay = (s["ay"].toIntOrNull() ?: 1).coerceIn(1, 12)
    Section("Vergi oranı") { Chips(listOf("0,15", "0,20", "0,27", "0,35"), s["vergi"]) { s["vergi"] = it } }
    Section("Gelir vergisi istisna oranı") {
        Text("${AYLAR[ay - 1]} ayı için ${fmt(if (s.donem() == 1) ISTISNA_1 else ISTISNA_2)} uygulanır (Oca–Haz 0,15 · Tem–Ara 0,20). Ayı üstteki Ay alanından seçin.",
            fontSize = 12.sp, color = TextLo)
    }
    Section("Sendika") { Inp("Sendika Kesintisi", s["sendika"], { s["sendika"] = it }, Modifier.fillMaxWidth(), suffix = "%", targetKey = "sendika") }
    Section("Hesaplanan") {
        if (r == null) Eksik(s, onFindMissing) else Info(listOf(
            "Damga Vergisi Orijinal" to fmt(r.damgaO), "Damga Vergisi İstisna Tutarı" to fmt(r.damgaI),
            "Damga Vergisi" to fmt(r.damga), "İşsizlik Personel Kesintisi" to fmt(r.issiz),
            "SSK Prim" to fmt(r.ssk), "Sendika Kesintisi" to fmt(r.sendika),
            "Gelir Vergisi İstisna Tutarı" to fmt(r.istisna), "Gelir Vergisi Orijinal" to fmt(r.gvO),
            "Gelir Vergisi" to fmt(r.gv), "TOPLAM KESİNTİ" to fmt(r.toplamKesinti)
        ))
    }
}

@Composable
fun Tediye(s: AppState) {
    val b = s.num("brut")
    if (b == null) {
        Section("Tediyeler") { Text("Önce Gelirler sayfasında Brüt Ücret girin.", fontSize = 13.sp, color = Rose) }
        return
    }
    Section("Brüt Ücret") { Info(listOf("Gelirler sayfasından" to fmt(b))) }
    listOf(13, 30).forEach { g ->
        val tb = r2(b * g)
        val iss = r2(tb * ISSIZ)
        val ssk = r2(tb * SSK)
        val dm = r2(tb * DAMGA)
        val m = r2(tb - iss - ssk)
        Section("$g günlük tediye") {
            Info(listOf("Brüt Tutar" to fmt(tb), "İşsizlik Personel Kesintisi" to fmt(iss), "SSK Prim" to fmt(ssk), "Damga Vergisi" to fmt(dm)))
            Spacer(Modifier.height(10.dp))
            TRow(listOf("Oran", "Vergi", "Kesinti", "Net İkramiye"), header = true)
            listOf(0.15, 0.20, 0.27).forEach { o ->
                val v = r2(m * o)
                val k = r2(iss + ssk + v + dm)
                TRow(listOf(fmt(o), fmt(v), fmt(k), fmt(r2(tb - k))))
            }
        }
    }
}

@Composable
fun Zam(s: AppState) {
    var oran by remember { mutableStateOf("") }
    var yedek by remember { mutableStateOf(s["zamYedek"]) }
    val yeni = remember { mutableStateMapOf<String, String>() }
    val rows = listOf("Brüt Ücret" to "brut", "Sosyal Yardım" to "sosyal", "Giyim Yardımı" to "giyim")
    val o = parse(oran)
    val errs = buildList {
        if (oran.isNotEmpty() && (o == null || o <= 0)) add("Zam oranı geçersiz.")
        if (oran.isNotEmpty()) rows.forEach { (l, k) ->
            if (s.num(k) == null) add("$l: mevcut değer boş, önce Gelirler sayfasında doldurun.")
            else if (parse(yeni[k] ?: "") == null) add("$l: yeni değer geçersiz.")
        }
    }
    val warns = rows.mapNotNull { (l, k) ->
        val old = s.num(k)
        val nw = parse(yeni[k] ?: "")
        if (old != null && nw != null && nw < old) "$l: yeni değer eskisinden küçük." else null
    }
    H2("Alınan Zam")
    Section("Zam dönemi") {
        Chips(listOf("Ocak", "Temmuz", "TİS"), when (zDon(s)) { "1" -> "Ocak"; "7" -> "Temmuz"; else -> "TİS" }) {
            s["zDon"] = when (it) { "Ocak" -> "1"; "Temmuz" -> "7"; else -> "T" }
        }
        if (zDon(s) == "T") {
            val ta = (s["tisAy"].toIntOrNull() ?: (s["ay"].toIntOrNull() ?: 1)).coerceIn(1, 12)
            Picker("TİS zam ayı", AYLAR[ta - 1], AYLAR, Modifier.fillMaxWidth().padding(top = 10.dp)) { s["tisAy"] = (it + 1).toString() }
        }
        Text("Ocak zammı Ocak bordrosunu (15 Aralık – 14 Ocak), Temmuz zammı Temmuz bordrosunu (15 Haziran – 14 Temmuz) etkiler. TİS zammı seçtiğiniz aydan itibaren yıl sonuna kadar tüm aylara yapılır.",
            fontSize = 12.sp, color = TextLo, modifier = Modifier.padding(top = 8.dp))
    }
    Section("Zam oranı") {
        Inp("Zam Oranı (%)", oran, { v ->
            oran = v
            val p = parse(v)
            rows.forEach { (_, k) ->
                val old = s.num(k)
                yeni[k] = if (p != null && old != null) fmt(r2(old * (1 + p / 100))) else ""
            }
        }, Modifier.fillMaxWidth())
    }
    Section("Önizleme ve kontrol (yeni değerleri düzenleyebilirsiniz)") {
        rows.forEach { (l, k) ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(l, fontSize = 13.sp, color = TextHi)
                    Text("Eski: ${s.num(k)?.let { fmt(it) } ?: "—"}", fontSize = 11.sp, color = TextLo)
                }
                MiniInp(yeni[k] ?: "", { v -> yeni[k] = v }, Modifier.width(130.dp))
            }
        }
        when {
            oran.isEmpty() -> Text("Zam oranını girin, yeni değerler otomatik hesaplanır.", fontSize = 12.sp, color = TextLo)
            errs.isNotEmpty() -> errs.forEach { Text("✗ $it", fontSize = 13.sp, color = Rose) }
            else -> Text("✓ Hata yok. Değerleri kontrol edin, gerekirse düzeltin, sonra onaylayın.", fontSize = 13.sp, color = Mint)
        }
        warns.forEach { Text("⚠ $it", fontSize = 12.sp, color = Color(0xFFD97706)) }
    }
    Button(
        enabled = oran.isNotEmpty() && errs.isEmpty(),
        onClick = {
            val kayit = rows.joinToString(";") { (_, k) -> "$k=${s[k]}" }
            // Zam yılda iki kez: Ocak bordrosu (15 Aralık–14 Ocak: 17+14 gün), Temmuz bordrosu (15 Haziran–14 Temmuz: 16+14 gün)
            val zd = zDon(s)
            val yilZ = (s["kyil"].toIntOrNull() ?: 2026).toDouble()
            val br = s.num("brut") ?: 0.0
            val so = s.num("sosyal") ?: 0.0
            val gi = s.num("giyim") ?: 0.0
            val kayitZ = if (zd == "T")
                listOf(yilZ, (s["tisAy"].toIntOrNull() ?: (s["ay"].toIntOrNull() ?: 1)).toDouble(), 0.0, -1.0, br, so, gi, 1.0).joinToString(";")
            else
                listOf(yilZ, zd.toDouble(), if (zd == "1") 17.0 else 16.0, 14.0, br, so, gi).joinToString(";")
            s["zamlar"] = if (s["zamlar"].isEmpty()) kayitZ else s["zamlar"] + "|" + kayitZ
            s["zDon"] = ""
            s["tisAy"] = ""
            rows.forEach { (_, k) -> s[k] = fmt(parse(yeni[k] ?: "")!!) }
            s["zamYedek"] = kayit; yedek = kayit
            oran = ""; yeni.clear()
        },
        colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = OnMint,
            disabledContainerColor = Line, disabledContentColor = TextLo),
        shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().height(52.dp)
    ) { Text("Onayla ve Uygula", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    if (yedek.isNotEmpty()) {
        Button(
            onClick = {
                yedek.split(";").forEach { p -> val kv = p.split("=", limit = 2); if (kv.size == 2) s[kv[0]] = kv[1] }
                s["zamYedek"] = ""; s["zamlar"] = s["zamlar"].split("|").dropLast(1).joinToString("|"); yedek = ""
            },
            colors = ButtonDefaults.buttonColors(containerColor = Rose, contentColor = Color.White),
            shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(top = 10.dp).fillMaxWidth().height(52.dp)
        ) { Text("Geri Al", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        Text("Son zam uygulandı. Yanlışlık varsa geri alıp düzeltebilirsiniz.", fontSize = 12.sp, color = TextLo,
            modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
fun Yillik(s: AppState) {
    val y = s["kyil"]
    val k = kayitlar(s)
    var top = 0.0
    var n = 0
    Section("Kayıt yılı") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("‹", fontSize = 30.sp, color = Mint, modifier = Modifier.clickable {
                s["kyil"] = ((s["kyil"].toIntOrNull() ?: 2026) - 1).toString()
            }.padding(horizontal = 12.dp))
            Text(y, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextHi, modifier = Modifier.padding(horizontal = 12.dp))
            Text("›", fontSize = 30.sp, color = Mint, modifier = Modifier.clickable {
                s["kyil"] = ((s["kyil"].toIntOrNull() ?: 2026) + 1).toString()
            }.padding(horizontal = 12.dp))
        }
        Text("Bu yıl sadece kayıtlar içindir, hesaplamaya girmez.", fontSize = 12.sp, color = TextLo,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
    Section("$y yılı kayıtları") {
        TRow(listOf("Ay", "Brüt", "Net Maaş"), header = true)
        AYLAR.forEachIndexed { i, m ->
            val key = kayitAnahtar(s, i + 1)
            val r = k[key]
            val ok = r != null && r.size == 3
            if (ok) { top += r!![2]; n++ }
            HorizontalDivider(color = Line)
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1.2f), verticalAlignment = Alignment.CenterVertically) {
                    Text(m, fontSize = 13.sp, color = TextHi)
                    if (ok) Text("  ×", fontSize = 16.sp, color = Rose,
                        modifier = Modifier.clickable { yazKayit(s, k.toMutableMap().also { it.remove(key) }) })
                }
                Text(if (ok) fmt(r!![0]) else "—", Modifier.weight(1f), textAlign = TextAlign.End, fontSize = 13.sp, color = TextHi)
                Text(if (ok) fmt(r!![2]) else "—", Modifier.weight(1f), textAlign = TextAlign.End,
                    fontSize = 13.sp, color = Mint, fontWeight = FontWeight.Bold)
            }
        }
        Text("Kaydetmek için Gelirler/Kesintiler sayfasında ayı seçip Kaydet’e basın. × kaydı siler.", fontSize = 12.sp,
            color = TextLo, modifier = Modifier.padding(top = 8.dp))
    }
    Section("Yıl özeti") {
        Info(listOf(
            "Kayıtlı ay sayısı" to "$n / 12", "Toplam Net Maaş" to fmt(top),
            "TOPLAM 12 AYLIK ORTALAMA" to fmt(if (n > 0) top / 12 else 0.0)
        ))
        if (n in 1..11) Text("12 aya bölünmüştür. Sadece kayıtlı aylara göre ortalama: ${fmt(top / n)}",
            fontSize = 12.sp, color = TextLo, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
fun Ayarlar(s: AppState) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    H2("Ayarlar")
    val temaSecimi = when (s["tema"]) {
        "acik" -> "Açık"
        "koyu" -> "Koyu"
        else -> "Sistem"
    }
    Section("Görünüm") {
        Text("Renk teması", fontSize = 12.sp, color = TextLo, modifier = Modifier.padding(bottom = 4.dp))
        Chips(listOf("Sistem", "Açık", "Koyu"), temaSecimi) { secim ->
            s["tema"] = when (secim) {
                "Açık" -> "acik"
                "Koyu" -> "koyu"
                else -> "sistem"
            }
        }
        Text("Sistem seçeneği telefonunuzun temasını izler.", fontSize = 12.sp, color = TextLo,
            modifier = Modifier.padding(top = 6.dp))
    }
    Section("Risk Tablosu") {
        Grid(s, listOf(
            Triple("Risk Çalışma Günü (izin öncesi)", "riskCalisma", true),
            Triple("Risk Prim Oranı (0,08)", "riskOran", true)
        ))
    }
    Section("Yardımlar Tablosu") {
        Grid(s, listOf(
            Triple("Hizmet Yılı", "yil", true), Triple("Hizmet Yılı Tutarı", "hizmetTutar", true),
            Triple("Sosyal Yardım", "sosyal", true), Triple("Giyim Yardımı", "giyim", true)
        ))
    }
    Section("Yol Ücreti Tablosu") {
        Inp("Tam Bilet Fiyatı", s["bilet"], { s["bilet"] = it }, Modifier.fillMaxWidth(), targetKey = "bilet")
        Text("Yol türü", fontSize = 12.sp, color = TextLo, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
        Chips(listOf("Tek Yol · 2", "Çift Yol · 4"), if (s["yolTipi"] == "4") "Çift Yol · 4" else "Tek Yol · 2") {
            s["yolTipi"] = if (it.startsWith("Çift")) "4" else "2"
        }
        Text("Bilet fiyatı × (1 + vergi dilimi) × izin sonrası risk günü × yol çarpanı",
            fontSize = 12.sp, color = TextLo, modifier = Modifier.padding(top = 6.dp))
    }
    Section("Gece Çalışma Farkı") {
        Inp("Gece Çalışma Farkı (0,08)", s["geceFark"], { s["geceFark"] = it }, Modifier.fillMaxWidth(), targetKey = "geceFark")
    }
    Section("Asgari ücret") {
        Grid(s, listOf(Triple("Asgari Ücret Brüt", "asgBrut", true), Triple("Asgari Ücret Net", "asgNet", true)))
        Text("Veri yılı: ${s["asgariYil"].ifBlank { "bilinmiyor" }} · Kaynak: ${s["asgariKaynak"].ifBlank { "cihaz kaydı" }}", fontSize = 12.sp,
            color = TextLo, modifier = Modifier.padding(top = 8.dp))
        Text("Yeni yıl verisi yayımlandığında uygulama açılışta otomatik kontrol eder.",
            fontSize = 12.sp, color = TextLo, modifier = Modifier.padding(top = 6.dp))
        Button(
            onClick = {
                scope.launch {
                    status = "Çekiliyor…"
                    status = if (refresh(s)) "Güncellendi ✓" else "Hata: adresi ve interneti kontrol edin"
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = OnMint),
            shape = RoundedCornerShape(14.dp), modifier = Modifier.padding(top = 8.dp).fillMaxWidth().height(46.dp)
        ) { Text("Şimdi Güncelle", fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        if (status.isNotEmpty()) Text(status, fontSize = 12.sp, color = TextLo, modifier = Modifier.padding(top = 6.dp))
    }
}

// ---------- Bileşenler ----------
@Composable
fun H2(t: String) {
    Text(t, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextHi, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
}

@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).background(CardC, RoundedCornerShape(16.dp)).padding(11.dp)) {
        Text(title.uppercase(TR), fontSize = 11.sp, color = TextLo, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(7.dp))
        content()
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun FieldBox(label: String, mod: Modifier = Modifier, focused: Boolean = false, onClick: (() -> Unit)? = null,
             bringRequester: BringIntoViewRequester? = null, onPositioned: ((LayoutCoordinates) -> Unit)? = null,
             content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        mod.then(bringRequester?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier)
            .then(onPositioned?.let { Modifier.onGloballyPositioned(it) } ?: Modifier)
            .clip(shape).background(FieldC).border(1.dp, if (focused) Mint else Line, shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 6.dp)
    ) {
        Text(label, fontSize = 11.sp, color = TextLo, maxLines = 1)
        content()
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun Inp(label: String, value: String, onChange: (String) -> Unit, mod: Modifier = Modifier,
        req: Boolean = true, suffix: String? = null, numeric: Boolean = true, targetKey: String? = null) {
    var focused by remember { mutableStateOf(false) }
    val requesterMap = LocalInputTargets.current
    val target = remember(targetKey) { targetKey?.let { InputTarget(BringIntoViewRequester()) } }
    val requester = target?.requester
    DisposableEffect(targetKey, target) {
        if (targetKey != null && target != null) requesterMap[targetKey] = target
        onDispose {
            if (targetKey != null && requesterMap[targetKey] === target) requesterMap.remove(targetKey)
        }
    }
    val parsed = if (numeric) parse(value) else null
    val bad = numeric && req && value.isNotEmpty() &&
        (parsed == null || !parsed.isFinite() || parsed < 0 || value.count { it == ',' || it == '.' } > 1)
    FieldBox(label, mod, focused, bringRequester = requester,
        onPositioned = { target?.coordinates = it }) {
        BasicTextField(
            value = value,
            onValueChange = { x -> if (!numeric || x.all { it.isDigit() || it == ',' || it == '.' }) onChange(x) },
            singleLine = true,
            textStyle = TextStyle(fontSize = if (numeric) 15.sp else 14.sp, fontWeight = FontWeight.SemiBold, color = if (bad) Rose else TextHi),
            keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Uri),
            cursorBrush = SolidColor(Mint),
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            decorationBox = { inner ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty() && numeric) Text("0", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Line)
                        inner()
                    }
                    if (suffix != null) Text(suffix, fontSize = 15.sp, color = TextLo, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
fun MiniInp(value: String, onChange: (String) -> Unit, mod: Modifier) {
    val shape = RoundedCornerShape(12.dp)
    BasicTextField(
        value = value,
        onValueChange = { x -> if (x.all { it.isDigit() || it == ',' || it == '.' }) onChange(x) },
        singleLine = true,
        textStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextHi),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        cursorBrush = SolidColor(Mint),
        modifier = mod.background(FieldC, shape).border(1.dp, Line, shape).padding(8.dp)
    )
}

@Composable
fun Grid(s: AppState, items: List<Triple<String, String, Boolean>>) {
    items.chunked(2).forEachIndexed { i, row ->
        Row(Modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { Inp(it.first, s[it.second], { v -> s[it.second] = v }, Modifier.weight(1f), it.third, targetKey = it.second) }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
fun Picker(label: String, value: String, options: List<String>, mod: Modifier, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(mod) {
        FieldBox(label, Modifier.fillMaxWidth(), onClick = { open = true }) {
            Text("$value ▾", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextHi, maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, o -> DropdownMenuItem(text = { Text(o) }, onClick = { onPick(i); open = false }) }
        }
    }
}

@Composable
fun Chips(options: List<String>, sel: String, onSel: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { o ->
            val on = sel == o
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier.clip(shape).background(if (on) Mint else FieldC).border(1.dp, if (on) Mint else Line, shape)
                    .clickable { onSel(o) }.padding(horizontal = 12.dp, vertical = 6.dp)
            ) { Text(o, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) OnMint else TextLo) }
        }
    }
}

@Composable
fun Info(rows: List<Pair<String, String>>) {
    Column {
        rows.forEach { (l, v) ->
            val t = l.startsWith("TOPLAM")
            if (t) HorizontalDivider(color = Line, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.fillMaxWidth().padding(top = if (t) 7.dp else 3.dp, bottom = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(l, fontSize = 13.sp, color = if (t) TextHi else TextLo,
                    fontWeight = if (t) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                Text(v, fontSize = 14.sp, color = if (t) Mint else TextHi, fontWeight = if (t) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

@Composable
fun TRow(cells: List<String>, header: Boolean = false) {
    if (!header) HorizontalDivider(color = Line)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        cells.forEachIndexed { i, c ->
            Text(
                c, modifier = Modifier.weight(1f),
                textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                fontSize = if (header) 11.sp else 13.sp,
                color = if (header) TextLo else if (i == cells.lastIndex) Mint else TextHi,
                fontWeight = if (!header && i == cells.lastIndex) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

@Composable
fun Eksik(s: AppState, onFindMissing: () -> Unit) {
    val n = REQUIRED_CALC_FIELDS.count { key -> s.num(key)?.let { it.isFinite() && it >= 0 } != true }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onFindMissing() }
            .padding(vertical = 8.dp)
    ) {
        Text(if (n > 0) "$n zorunlu alan eksik veya geçersiz." else "Girdiğiniz izin günü seçili dönem için geçersiz.",
            fontSize = 13.sp, color = Rose)
        Text("Eksik bilgiyi bulmak için dokunun", fontSize = 12.sp, color = Mint,
            modifier = Modifier.padding(top = 4.dp))
    }
}

// ---------- Aylık kayıt ----------
fun kayitAnahtar(s: AppState, ay: Int = (s["ay"].toIntOrNull() ?: 1)): String = "${s["kyil"]}-${ay.toString().padStart(2, '0')}"

fun kayitlar(s: AppState): Map<String, List<Double>> =
    s["kayit"].split(";").filter { it.contains("=") }.associate {
        val kv = it.split("=", limit = 2)
        kv[0] to kv[1].split("|").mapNotNull { x -> x.toDoubleOrNull() }
    }

fun yazKayit(s: AppState, m: Map<String, List<Double>>) {
    s["kayit"] = m.entries.joinToString(";") { "${it.key}=${it.value.joinToString("|")}" }
}

fun saveKayit(s: AppState, key: String, tb: Double, tk: Double, net: Double) {
    yazKayit(s, kayitlar(s).toMutableMap().also { it[key] = listOf(tb, tk, net) })
}

// ---------- Prim günü: seçili ayın takvim günü ----------
fun ayGunu(y: Int, ay: Int): Int {
    val c = Calendar.getInstance()
    c.clear()
    c.set(y, ay - 1, 1)
    return c.getActualMaximum(Calendar.DAY_OF_MONTH)
}


fun primGunuHesap(s: AppState): Int {
    val now = Calendar.getInstance()
    return ayGunu(s["kyil"].toIntOrNull() ?: now.get(Calendar.YEAR), (s["ay"].toIntOrNull() ?: 1).coerceIn(1, 12))
}



// ---------- Zam kayıtları (yılda 2 kez: Ocak ve Temmuz) ----------
class Zm(val zy: Int, val zm: Int, val pre: Int, val post: Int, val b: Double, val so: Double, val g: Double, val tis: Boolean = false)

fun zamlar(s: AppState): List<Zm> = s["zamlar"].split("|").mapNotNull { r ->
    val z = r.split(";").mapNotNull { it.toDoubleOrNull() }
    when (z.size) {
        8 -> Zm(z[0].toInt(), z[1].toInt(), z[2].toInt(), z[3].toInt(), z[4], z[5], z[6], z[7] == 1.0)
        7 -> Zm(z[0].toInt(), z[1].toInt(), z[2].toInt(), z[3].toInt(), z[4], z[5], z[6])
        6 -> Zm(z[0].toInt(), z[1].toInt(), z[2].toInt(), -1, z[3], z[4], z[5])
        else -> null
    }
}.sortedBy { it.zy * 12 + it.zm }

fun zDon(s: AppState): String = s["zDon"].ifEmpty { if ((s["ay"].toIntOrNull() ?: 7) <= 6) "1" else "7" }

fun primEf(s: AppState): Int {
    val tt = (s["kyil"].toIntOrNull() ?: 0) * 12 + (s["ay"].toIntOrNull() ?: 0)
    val zz = zamlar(s).firstOrNull { it.zy * 12 + it.zm == tt } ?: return primGunuHesap(s)
    return zz.pre + (if (zz.post >= 0) zz.post else primGunuHesap(s) - zz.pre)
}

@Composable
fun ZamUyari(s: AppState) {
    val m = s["ay"].toIntOrNull() ?: 0
    if (m != 1 && m != 7) return
    val ad = if (m == 1) "Ocak" else "Temmuz"
    val d1 = if (m == 1) "15–31 Ara" else "15–30 Haz"
    val d2 = if (m == 1) "1–14 Oca" else "1–14 Tem"
    val zl = zamlar(s)
    val yil = s["kyil"].toIntOrNull() ?: 0
    val i = zl.indexOfFirst { !it.tis && it.zy == yil && it.zm == m }
    Section("$ad zam dönemi") {
        if (i >= 0) {
            val zz = zl[i]
            val nb = zl.getOrNull(i + 1)?.b ?: (s.num("brut") ?: 0.0)
            val post = if (zz.post >= 0) zz.post else 14
            TRow(listOf("Dönem", "Gün", "Brüt Ücret", "Tutar"), header = true)
            TRow(listOf(d1, "${zz.pre}", fmt(zz.b), fmt(r2(zz.b * zz.pre))))
            TRow(listOf(d2, "$post", fmt(nb), fmt(r2(nb * post))))
        } else {
            Text("⚠ Bu yıl için $ad zammı uygulanmadı. Zam sayfasından zam dönemini ($ad) seçip oranı girin ve onaylayın: $d1 (${if (m == 1) 17 else 16} gün) eski, $d2 (14 gün) yeni ücretle hesaplanır. Uygulamazsanız ay tamamen güncel ücretle hesaplanır.",
                fontSize = 12.sp, color = Color(0xFFD97706))
        }
    }
}
