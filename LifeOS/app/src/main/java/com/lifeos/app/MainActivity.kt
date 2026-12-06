package com.lifeos.app

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.DatePickerDialog as AndroidDatePicker
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TimePickerDialog as AndroidTimePicker
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ═════════════════════════════════════════════════════════════════════
//  MODELS
// ═════════════════════════════════════════════════════════════════════
data class Milestone(val title: String, val done: Boolean)
data class Target(val id: Long, val title: String, val deadline: Long, val ms: List<Milestone>, val manual: Int) {
    fun pct(): Int = if (ms.isNotEmpty()) ms.count { it.done } * 100 / ms.size else manual
}
data class Habit(val id: Long, val name: String, val routine: String, val done: List<String>)
data class Task(val id: Long, val title: String, val date: String, val done: Boolean)
data class Skill(val id: Long, val name: String, val goalMin: Int, val loggedMin: Int)
data class Reminder(val id: Long, val title: String, val hour: Int, val minute: Int, val on: Boolean)
data class FocusLog(val start: Long, val minutes: Int)
data class Preset(val name: String, val mode: Int, val accent: Int, val glass: Float, val dim: Float, val blur: Float)
class Usage(val perApp: Map<String, Long>, val perHour: LongArray) {
    val total: Long get() = perApp.values.sum()
}

// ═════════════════════════════════════════════════════════════════════
//  HELPERS
// ═════════════════════════════════════════════════════════════════════
const val CH = "lifeos"
val DEF_ACCENT: Int = 0xFF0A84FF.toInt()
val DASH = listOf("countdown", "targets", "habits", "focus", "skills", "usage")
val DASH_NAMES = mapOf(
    "countdown" to "Countdown", "targets" to "Targets", "habits" to "Habits & checklist",
    "focus" to "Focus stats", "skills" to "Skills", "usage" to "Phone usage"
)
val LEAK_HINTS = listOf(
    "instagram", "facebook", "tiktok", "musically", "snapchat", "twitter", "youtube",
    "netflix", "reddit", "pinterest", "sharechat", "hotstar", "primevideo"
)
val ACCENTS: List<Int> = listOf(0xFF0A84FF, 0xFF30D158, 0xFFFF9F0A, 0xFFFF375F, 0xFFBF5AF2, 0xFF64D2FF, 0xFFFFD60A, 0xFFFF6B35).map { it.toInt() }

private var seq = 0L
fun nid(): Long = System.currentTimeMillis() * 100 + (seq++ % 100)

fun dateFmt(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
fun today(): String = dateFmt().format(Date())
fun dayKey(cal: Calendar): String = dateFmt().format(cal.time)
fun dayStart(off: Int = 0): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    add(Calendar.DAY_OF_YEAR, off)
}.timeInMillis
fun fmtDate(ms: Long): String = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(ms))
fun dur(ms: Long): String { val m = ms / 60000; return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m" }
fun toast(c: Context, s: String) = Toast.makeText(c, s, Toast.LENGTH_SHORT).show()

inline fun <X> MutableList<X>.upd(pred: (X) -> Boolean, f: (X) -> X) {
    val i = indexOfFirst(pred)
    if (i >= 0) this[i] = f(this[i])
}

fun JSONArray.objs(): List<JSONObject> = List(length()) { getJSONObject(it) }
fun JSONArray.strs(): List<String> = List(length()) { getString(it) }

fun streak(h: Habit): Int {
    val s = h.done.toSet()
    val cal = Calendar.getInstance()
    var n = 0
    if (dayKey(cal) !in s) cal.add(Calendar.DAY_OF_YEAR, -1)
    while (dayKey(cal) in s) { n++; cal.add(Calendar.DAY_OF_YEAR, -1) }
    return n
}

fun pickDate(c: Context, init: Long, onPick: (Long) -> Unit) {
    val cal = Calendar.getInstance().apply { if (init > 0) timeInMillis = init }
    AndroidDatePicker(c, { _, y, m, d ->
        onPick(Calendar.getInstance().apply { set(y, m, d, 23, 59, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis)
    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
}

// ═════════════════════════════════════════════════════════════════════
//  NOTIFICATIONS, ALARMS, PERMISSIONS, USAGE
// ═════════════════════════════════════════════════════════════════════
fun ensureChannel(c: Context) {
    if (Build.VERSION.SDK_INT >= 26) {
        c.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CH, "Life OS", NotificationManager.IMPORTANCE_HIGH))
    }
}

fun notifOk(c: Context): Boolean =
    Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

fun postNote(c: Context, id: Int, title: String, text: String) {
    if (!notifOk(c)) return
    ensureChannel(c)
    val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    val n = Notification.Builder(c, CH)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(title).setContentText(text)
        .setContentIntent(open).setAutoCancel(true).build()
    c.getSystemService(NotificationManager::class.java).notify(id, n)
}

fun alarmPI(c: Context, code: Int, kind: String, title: String, rid: Long, h: Int, m: Int): PendingIntent =
    PendingIntent.getBroadcast(
        c, code,
        Intent(c, AlarmReceiver::class.java).putExtra("kind", kind).putExtra("title", title)
            .putExtra("rid", rid).putExtra("h", h).putExtra("m", m),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

fun remCode(r: Reminder): Int = 10000 + (r.id % 50000).toInt()

fun scheduleReminder(c: Context, r: Reminder) {
    val am = c.getSystemService(AlarmManager::class.java)
    val pi = alarmPI(c, remCode(r), "reminder", r.title, r.id, r.hour, r.minute)
    am.cancel(pi)
    if (!r.on) return
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, r.hour); set(Calendar.MINUTE, r.minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
    }
    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
}

fun cancelReminder(c: Context, r: Reminder) {
    c.getSystemService(AlarmManager::class.java).cancel(alarmPI(c, remCode(r), "reminder", r.title, r.id, r.hour, r.minute))
}

fun setTimerAlarm(c: Context, at: Long, msg: String) {
    c.getSystemService(AlarmManager::class.java)
        .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmPI(c, 1, "timer", msg, 0, 0, 0))
}

fun cancelTimerAlarm(c: Context) {
    c.getSystemService(AlarmManager::class.java).cancel(alarmPI(c, 1, "timer", "", 0, 0, 0))
}

fun usageOn(c: Context): Boolean {
    val a = c.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    @Suppress("DEPRECATION")
    val m = if (Build.VERSION.SDK_INT >= 29)
        a.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
    else a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
    return m == AppOpsManager.MODE_ALLOWED
}

fun a11yOn(c: Context): Boolean {
    val s = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    return s.contains(c.packageName + "/") && s.contains("BlockService")
}

fun spread(s: Long, t: Long, arr: LongArray) {
    var cur = s
    while (cur < t) {
        val cal = Calendar.getInstance().apply { timeInMillis = cur }
        val h = cal.get(Calendar.HOUR_OF_DAY)
        cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.HOUR_OF_DAY, 1)
        val nx = minOf(t, cal.timeInMillis)
        arr[h] += nx - cur
        cur = nx
    }
}

@Suppress("DEPRECATION")
fun computeUsage(c: Context, from: Long, to: Long): Usage {
    val um = c.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    val cap = minOf(to, System.currentTimeMillis())
    val ev = um.queryEvents(from, cap)
    val e = UsageEvents.Event()
    val start = HashMap<String, Long>()
    val per = HashMap<String, Long>()
    val hr = LongArray(24)
    fun add(pkg: String, s: Long, t: Long) {
        if (t <= s) return
        per[pkg] = (per[pkg] ?: 0L) + (t - s)
        spread(s, t, hr)
    }
    while (ev.hasNextEvent()) {
        ev.getNextEvent(e)
        val pkg = e.packageName ?: continue
        when (e.eventType) {
            UsageEvents.Event.MOVE_TO_FOREGROUND -> start[pkg] = e.timeStamp
            UsageEvents.Event.MOVE_TO_BACKGROUND -> start.remove(pkg)?.let { add(pkg, it, e.timeStamp) }
        }
    }
    start.forEach { (pkg, s) -> add(pkg, s, cap) }
    return Usage(per, hr)
}

fun launcherApps(c: Context): List<Pair<String, String>> {
    val pm = c.packageManager
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(i, 0)
        .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
        .distinctBy { it.first }
        .filter { it.first != c.packageName }
        .sortedBy { it.second.lowercase() }
}

// ═════════════════════════════════════════════════════════════════════
//  RECEIVERS + DEEP FOCUS BLOCKER SERVICE
// ═════════════════════════════════════════════════════════════════════
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val kind = i.getStringExtra("kind") ?: return
        val title = i.getStringExtra("title") ?: "Life OS"
        if (kind == "reminder") {
            val rid = i.getLongExtra("rid", 0L)
            postNote(c, 100 + (rid % 10000).toInt(), "Reminder", title)
            scheduleReminder(c, Reminder(rid, title, i.getIntExtra("h", 0), i.getIntExtra("m", 0), true))
        } else {
            postNote(c, 1, "Life OS", title)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED) return
        try {
            val s = c.getSharedPreferences("lifeos", Context.MODE_PRIVATE).getString("data", null) ?: return
            val arr = JSONObject(s).optJSONArray("reminders") ?: return
            arr.objs().forEach {
                scheduleReminder(c, Reminder(it.getLong("id"), it.getString("title"), it.getInt("h"), it.getInt("m"), it.optBoolean("on", true)))
            }
        } catch (_: Exception) { }
    }
}

class BlockService : AccessibilityService() {
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null || e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName) return
        val sp = getSharedPreferences("lifeos", Context.MODE_PRIVATE)
        if (System.currentTimeMillis() >= sp.getLong("deepEnd", 0L)) return
        val blocked = (sp.getString("blocked", "") ?: "").split(",")
        if (pkg in blocked) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            Toast.makeText(this, "Deep Focus is on", Toast.LENGTH_SHORT).show()
        }
    }
    override fun onInterrupt() {}
}

// ═════════════════════════════════════════════════════════════════════
//  APP STATE (persistent, JSON in SharedPreferences, auto-saved)
// ═════════════════════════════════════════════════════════════════════
class AppState(val ctx: Context) {
    private val sp = ctx.getSharedPreferences("lifeos", Context.MODE_PRIVATE)

    val targets = mutableStateListOf<Target>()
    val habits = mutableStateListOf<Habit>()
    val tasks = mutableStateListOf<Task>()
    val skills = mutableStateListOf<Skill>()
    val reminders = mutableStateListOf<Reminder>()
    val logs = mutableStateListOf<FocusLog>()
    val themes = mutableStateListOf<Preset>()
    val dashOrder = mutableStateListOf<String>()
    val dashHidden = mutableStateListOf<String>()
    val blocked = mutableStateListOf<String>()
    val distracting = mutableStateListOf<String>()

    var mode by mutableIntStateOf(0)
    var accent by mutableIntStateOf(DEF_ACCENT)
    var glass by mutableFloatStateOf(0.5f)
    var dim by mutableFloatStateOf(0.25f)
    var blur by mutableFloatStateOf(0f)
    var pFocus by mutableIntStateOf(25)
    var pShort by mutableIntStateOf(5)
    var pLong by mutableIntStateOf(15)
    var leakLimit by mutableIntStateOf(60)
    var deepEnd by mutableLongStateOf(0L)
    var timerMode by mutableIntStateOf(0)
    var timerEnd by mutableLongStateOf(0L)
    var timerLeftMs by mutableLongStateOf(25 * 60000L)
    var timerRunning by mutableStateOf(false)
    var cycles by mutableIntStateOf(0)
    var wallpaper by mutableStateOf<Bitmap?>(null)
    var resumeTick by mutableIntStateOf(0)

    // ── timer ──
    fun modeMs(): Long = (when (timerMode) { 0 -> pFocus; 1 -> pShort; else -> pLong }) * 60000L
    fun startTimer() {
        timerEnd = System.currentTimeMillis() + timerLeftMs
        timerRunning = true
        setTimerAlarm(ctx, timerEnd, if (timerMode == 0) "Focus session complete. Take a break." else "Break over. Time to focus.")
    }
    fun pauseTimer() {
        timerLeftMs = (timerEnd - System.currentTimeMillis()).coerceAtLeast(0L)
        timerRunning = false
        cancelTimerAlarm(ctx)
    }
    fun resetTimer() { timerRunning = false; cancelTimerAlarm(ctx); timerLeftMs = modeMs() }
    fun setMode(m: Int) { timerMode = m; resetTimer() }
    fun skipTimer() { setMode(if (timerMode == 0) 1 else 0) }
    fun finishTimer() {
        val wasFocus = timerMode == 0
        if (wasFocus) { logs.add(FocusLog(timerEnd - modeMs(), pFocus)); cycles++ }
        timerRunning = false
        cancelTimerAlarm(ctx)
        timerMode = if (wasFocus) (if (cycles % 4 == 0) 2 else 1) else 0
        timerLeftMs = modeMs()
        toast(ctx, if (wasFocus) "Focus session complete" else "Break over")
    }

    // ── habits ──
    fun toggleHabit(id: Long) {
        val d = today()
        habits.upd({ it.id == id }) { h -> h.copy(done = if (d in h.done) h.done - d else h.done + d) }
    }

    // ── wallpaper ──
    fun loadWallpaper() {
        val f = File(ctx.filesDir, "wallpaper.jpg")
        wallpaper = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
    }
    fun setWallpaper(uri: Uri) {
        try {
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, b) }
            var s = 1
            while (b.outWidth / s > 1600 || b.outHeight / s > 1600) s *= 2
            val o = BitmapFactory.Options().apply { inSampleSize = s }
            val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            if (bmp == null) { toast(ctx, "Could not read image"); return }
            File(ctx.filesDir, "wallpaper.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            wallpaper = bmp
        } catch (e: Exception) { toast(ctx, "Wallpaper failed: ${e.message}") }
    }
    fun clearWallpaper() { File(ctx.filesDir, "wallpaper.jpg").delete(); wallpaper = null }

    // ── persistence ──
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("mode", mode); o.put("accent", accent)
        o.put("glass", glass.toDouble()); o.put("dim", dim.toDouble()); o.put("blur", blur.toDouble())
        o.put("pFocus", pFocus); o.put("pShort", pShort); o.put("pLong", pLong); o.put("leakLimit", leakLimit)
        o.put("deepEnd", deepEnd); o.put("timerMode", timerMode); o.put("timerLeft", timerLeftMs)
        o.put("timerEnd", timerEnd); o.put("timerRunning", timerRunning); o.put("cycles", cycles)
        o.put("dashOrder", JSONArray(dashOrder.toList())); o.put("dashHidden", JSONArray(dashHidden.toList()))
        o.put("blocked", JSONArray(blocked.toList())); o.put("distracting", JSONArray(distracting.toList()))
        o.put("targets", JSONArray().also { a ->
            targets.forEach { t ->
                a.put(JSONObject().put("id", t.id).put("title", t.title).put("deadline", t.deadline).put("manual", t.manual)
                    .put("ms", JSONArray().also { b -> t.ms.forEach { m -> b.put(JSONObject().put("t", m.title).put("d", m.done)) } }))
            }
        })
        o.put("habits", JSONArray().also { a ->
            habits.forEach { h -> a.put(JSONObject().put("id", h.id).put("name", h.name).put("routine", h.routine).put("done", JSONArray(h.done))) }
        })
        o.put("tasks", JSONArray().also { a ->
            tasks.forEach { t -> a.put(JSONObject().put("id", t.id).put("title", t.title).put("date", t.date).put("done", t.done)) }
        })
        o.put("skills", JSONArray().also { a ->
            skills.forEach { s -> a.put(JSONObject().put("id", s.id).put("name", s.name).put("goal", s.goalMin).put("logged", s.loggedMin)) }
        })
        o.put("reminders", JSONArray().also { a ->
            reminders.forEach { r -> a.put(JSONObject().put("id", r.id).put("title", r.title).put("h", r.hour).put("m", r.minute).put("on", r.on)) }
        })
        o.put("logs", JSONArray().also { a -> logs.forEach { l -> a.put(JSONObject().put("s", l.start).put("m", l.minutes)) } })
        o.put("themes", JSONArray().also { a ->
            themes.forEach { p ->
                a.put(JSONObject().put("name", p.name).put("mode", p.mode).put("accent", p.accent)
                    .put("glass", p.glass.toDouble()).put("dim", p.dim.toDouble()).put("blur", p.blur.toDouble()))
            }
        })
        return o
    }

    fun loadFrom(o: JSONObject) {
        mode = o.optInt("mode", 0); accent = o.optInt("accent", DEF_ACCENT)
        glass = o.optDouble("glass", 0.5).toFloat(); dim = o.optDouble("dim", 0.25).toFloat(); blur = o.optDouble("blur", 0.0).toFloat()
        pFocus = o.optInt("pFocus", 25); pShort = o.optInt("pShort", 5); pLong = o.optInt("pLong", 15)
        leakLimit = o.optInt("leakLimit", 60); deepEnd = o.optLong("deepEnd", 0L)
        timerMode = o.optInt("timerMode", 0); timerEnd = o.optLong("timerEnd", 0L)
        timerLeftMs = o.optLong("timerLeft", pFocus * 60000L); timerRunning = o.optBoolean("timerRunning", false)
        cycles = o.optInt("cycles", 0)
        dashOrder.clear()
        dashOrder.addAll((o.optJSONArray("dashOrder")?.strs() ?: emptyList()).filter { it in DASH })
        DASH.forEach { if (it !in dashOrder) dashOrder.add(it) }
        dashHidden.clear(); dashHidden.addAll(o.optJSONArray("dashHidden")?.strs() ?: emptyList())
        blocked.clear(); blocked.addAll(o.optJSONArray("blocked")?.strs() ?: emptyList())
        distracting.clear(); distracting.addAll(o.optJSONArray("distracting")?.strs() ?: emptyList())
        targets.clear()
        o.optJSONArray("targets")?.objs()?.forEach { x ->
            targets.add(Target(x.getLong("id"), x.getString("title"), x.optLong("deadline", 0L),
                x.optJSONArray("ms")?.objs()?.map { Milestone(it.getString("t"), it.getBoolean("d")) } ?: emptyList(),
                x.optInt("manual", 0)))
        }
        habits.clear()
        o.optJSONArray("habits")?.objs()?.forEach { x ->
            habits.add(Habit(x.getLong("id"), x.getString("name"), x.optString("routine", "Day"), x.optJSONArray("done")?.strs() ?: emptyList()))
        }
        tasks.clear()
        o.optJSONArray("tasks")?.objs()?.forEach { x ->
            tasks.add(Task(x.getLong("id"), x.getString("title"), x.getString("date"), x.optBoolean("done", false)))
        }
        skills.clear()
        o.optJSONArray("skills")?.objs()?.forEach { x ->
            skills.add(Skill(x.getLong("id"), x.getString("name"), x.optInt("goal", 600), x.optInt("logged", 0)))
        }
        reminders.clear()
        o.optJSONArray("reminders")?.objs()?.forEach { x ->
            reminders.add(Reminder(x.getLong("id"), x.getString("title"), x.getInt("h"), x.getInt("m"), x.optBoolean("on", true)))
        }
        logs.clear()
        o.optJSONArray("logs")?.objs()?.forEach { x -> logs.add(FocusLog(x.getLong("s"), x.getInt("m"))) }
        themes.clear()
        o.optJSONArray("themes")?.objs()?.forEach { x ->
            themes.add(Preset(x.getString("name"), x.optInt("mode", 0), x.optInt("accent", DEF_ACCENT),
                x.optDouble("glass", 0.5).toFloat(), x.optDouble("dim", 0.25).toFloat(), x.optDouble("blur", 0.0).toFloat()))
        }
    }

    fun load() {
        try { loadFrom(JSONObject(sp.getString("data", null) ?: "{}")) } catch (_: Exception) { loadFrom(JSONObject()) }
        loadWallpaper()
        reminders.forEach { scheduleReminder(ctx, it) }
    }

    fun persist(s: String) {
        sp.edit().putString("data", s).putLong("deepEnd", deepEnd).putString("blocked", blocked.joinToString(",")).apply()
    }
    fun flush() = persist(toJson().toString())

    fun restore(text: String): Boolean = try {
        val o = JSONObject(text)
        reminders.forEach { cancelReminder(ctx, it) }
        loadFrom(o)
        reminders.forEach { scheduleReminder(ctx, it) }
        flush()
        true
    } catch (_: Exception) { false }

    fun wipe() {
        reminders.forEach { cancelReminder(ctx, it) }
        cancelTimerAlarm(ctx)
        loadFrom(JSONObject())
        clearWallpaper()
        flush()
    }
}

// ═════════════════════════════════════════════════════════════════════
//  THEME / LIQUID GLASS PRIMITIVES
// ═════════════════════════════════════════════════════════════════════
class Pal(val dark: Boolean, val accent: Color, val glass: Float) {
    val fg: Color = if (dark) Color.White else Color(0xFF111114)
    val sub: Color = fg.copy(alpha = 0.62f)
    val fill: Color = if (dark) Color.White.copy(alpha = 0.06f + glass * 0.16f) else Color.White.copy(alpha = 0.30f + glass * 0.50f)
    val edge1: Color = Color.White.copy(alpha = if (dark) 0.38f else 0.95f)
    val edge2: Color = Color.White.copy(alpha = if (dark) 0.05f else 0.25f)
    val bg: List<Color> = if (dark) listOf(Color(0xFF0B0B14), Color(0xFF1A1030)) else listOf(Color(0xFFE6F0FF), Color(0xFFF8EAFB))
}

val LocalPal = staticCompositionLocalOf { Pal(true, Color(0xFF0A84FF), 0.5f) }
val P: Pal @Composable get() = LocalPal.current

@Composable
fun T(s: String, size: TextUnit = 15.sp, w: FontWeight = FontWeight.Normal, sub: Boolean = false,
      mod: Modifier = Modifier, align: TextAlign? = null, color: Color? = null) {
    val p = P
    Text(s, modifier = mod, fontSize = size, fontWeight = w, color = color ?: (if (sub) p.sub else p.fg), textAlign = align)
}

@Composable
fun Glass(mod: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = P
    val sh = RoundedCornerShape(26.dp)
    Column(
        mod.fillMaxWidth().clip(sh)
            .background(Brush.verticalGradient(listOf(p.fill.copy(alpha = (p.fill.alpha * 1.25f).coerceAtMost(1f)), p.fill)))
            .border(1.dp, Brush.linearGradient(listOf(p.edge1, p.edge2)), sh)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
fun Btn(label: String, mod: Modifier = Modifier, filled: Boolean = true, onClick: () -> Unit) {
    val p = P
    Box(
        mod.clip(CircleShape).background(if (filled) p.accent else p.fg.copy(alpha = 0.10f))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) { T(label, 14.sp, FontWeight.SemiBold, color = if (filled) Color.White else p.fg) }
}

@Composable
fun Chip(label: String, sel: Boolean, onClick: () -> Unit) {
    val p = P
    Box(
        Modifier.clip(CircleShape).background(if (sel) p.accent else p.fg.copy(alpha = 0.09f))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)
    ) { T(label, 13.sp, FontWeight.Medium, color = if (sel) Color.White else p.fg) }
}

@Composable
fun Tabs(names: List<String>, sel: Int, on: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        names.forEachIndexed { i, n -> Chip(n, i == sel) { on(i) } }
    }
}

@Composable
fun Field(v: String, on: (String) -> Unit, hint: String, num: Boolean = false) {
    val p = P
    TextField(
        value = v, onValueChange = on, singleLine = true, modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(hint, color = p.sub) }, shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = if (num) KeyboardType.Number else KeyboardType.Text),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = p.fg.copy(alpha = 0.08f), unfocusedContainerColor = p.fg.copy(alpha = 0.06f),
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = p.fg, unfocusedTextColor = p.fg, cursorColor = p.accent
        )
    )
}

@Composable
fun Progress(f: Float, color: Color? = null) {
    val p = P
    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(p.fg.copy(alpha = 0.12f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(f.coerceIn(0f, 1f)).clip(CircleShape).background(color ?: p.accent))
    }
}

@Composable
fun Stepper(label: String, value: Int, unit: String, min: Int, max: Int, step: Int = 1, on: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        T(label, 15.sp, mod = Modifier.weight(1f))
        Btn("−", filled = false) { on((value - step).coerceAtLeast(min)) }
        T("$value$unit", 15.sp, FontWeight.SemiBold, mod = Modifier.width(72.dp), align = TextAlign.Center)
        Btn("+", filled = false) { on((value + step).coerceAtMost(max)) }
    }
}

@Composable
fun ckc() = CheckboxDefaults.colors(checkedColor = P.accent, uncheckedColor = P.sub, checkmarkColor = Color.White)

@Composable
fun Bars(vals: List<Float>, labels: List<String>, color: Color, h: Dp = 120.dp) {
    val mx = (vals.maxOrNull() ?: 0f).coerceAtLeast(0.0001f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().height(h), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            vals.forEach { v ->
                Box(Modifier.weight(1f).fillMaxHeight((v / mx).coerceIn(0.02f, 1f)).clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp)).background(color))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            labels.forEach { T(it, 10.sp, sub = true, mod = Modifier.weight(1f), align = TextAlign.Center) }
        }
    }
}

@Composable
fun Screen(title: String, content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { T(title, 32.sp, FontWeight.Bold, mod = Modifier.padding(top = 8.dp, start = 4.dp)) }
        content()
    }
}

@Composable
fun rememberNow(): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) { value = System.currentTimeMillis(); delay(1000 - value % 1000 + 5) }
}

// ═════════════════════════════════════════════════════════════════════
//  ACTIVITY + ROOT
// ═════════════════════════════════════════════════════════════════════
class MainActivity : ComponentActivity() {
    private lateinit var st: AppState
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ensureChannel(this)
        st = AppState(applicationContext).also { it.load() }
        setContent { LifeApp(st) }
    }
    override fun onStop() { super.onStop(); st.flush() }
}

@Composable
fun LifeApp(st: AppState) {
    val dark = when (st.mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val pal = Pal(dark, Color(st.accent), st.glass)
    val view = LocalView.current
    SideEffect {
        val w = (view.context as Activity).window
        WindowCompat.getInsetsController(w, view).isAppearanceLightStatusBars = !dark
    }
    LaunchedEffect(Unit) {
        snapshotFlow { st.toJson().toString() }.drop(1).collectLatest { delay(500); st.persist(it) }
    }
    val lo = LocalLifecycleOwner.current
    DisposableEffect(lo) {
        val ob = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) st.resumeTick++ }
        lo.lifecycle.addObserver(ob)
        onDispose { lo.lifecycle.removeObserver(ob) }
    }
    CompositionLocalProvider(LocalPal provides pal) {
        var tab by rememberSaveable { mutableIntStateOf(0) }
        Box(Modifier.fillMaxSize()) {
            Backdrop(st, pal)
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Box(Modifier.weight(1f)) {
                    when (tab) {
                        0 -> HomeScreen(st) { tab = it }
                        1 -> PlanScreen(st)
                        2 -> FocusScreen(st)
                        3 -> InsightsScreen(st)
                        else -> SettingsScreen(st)
                    }
                }
                NavBar(tab) { tab = it }
            }
        }
    }
}

@Composable
fun Backdrop(st: AppState, p: Pal) {
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(p.bg)))
    val bm = st.wallpaper
    if (bm != null) {
        Image(bm.asImageBitmap(), null, Modifier.fillMaxSize().blur((st.blur * 30f).dp), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = st.dim)))
    } else {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(p.accent.copy(alpha = 0.35f), Color.Transparent), center = Offset(250f, 350f), radius = 1000f)))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFFBF5AF2).copy(alpha = 0.18f), Color.Transparent), center = Offset(900f, 1700f), radius = 1100f)))
    }
}

@Composable
fun NavBar(sel: Int, on: (Int) -> Unit) {
    val p = P
    val items = listOf("Home" to Icons.Default.Home, "Plan" to Icons.Default.CheckCircle, "Focus" to Icons.Default.PlayArrow,
        "Insights" to Icons.Default.DateRange, "Settings" to Icons.Default.Settings)
    val sh = RoundedCornerShape(30.dp)
    Row(
        Modifier.padding(horizontal = 14.dp, vertical = 8.dp).fillMaxWidth().clip(sh)
            .background(p.fill.copy(alpha = (p.fill.alpha + 0.15f).coerceAtMost(1f)))
            .border(1.dp, Brush.linearGradient(listOf(p.edge1, p.edge2)), sh).padding(6.dp)
    ) {
        items.forEachIndexed { i, (n, ic) ->
            val s = i == sel
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                    .background(if (s) p.accent.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable { on(i) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(ic, n, tint = if (s) p.accent else p.sub, modifier = Modifier.size(22.dp))
                T(n, 11.sp, FontWeight.Medium, color = if (s) p.accent else p.sub)
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════
//  HOME
// ═════════════════════════════════════════════════════════════════════
@Composable
fun HomeScreen(st: AppState, go: (Int) -> Unit) {
    val now by rememberNow()
    val ctx = LocalContext.current
    val usage by produceState<Long?>(null, st.resumeTick) {
        value = if (usageOn(ctx)) withContext(Dispatchers.Default) {
            computeUsage(ctx, dayStart(0), System.currentTimeMillis()).total
        } else null
    }
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val hr = cal.get(Calendar.HOUR_OF_DAY)
    val greet = when { hr < 5 -> "Good night"; hr < 12 -> "Good morning"; hr < 17 -> "Good afternoon"; else -> "Good evening" }
    Screen(greet) {
        item {
            Glass {
                T(SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(now)), 58.sp, FontWeight.Bold)
                T(SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date(now)), 16.sp, sub = true)
            }
        }
        st.dashOrder.filter { it !in st.dashHidden }.forEach { key ->
            item(key = key) {
                when (key) {
                    "countdown" -> CountdownCard(st, now)
                    "targets" -> Glass {
                        T("TARGETS", 12.sp, FontWeight.SemiBold, sub = true)
                        if (st.targets.isEmpty()) T("No targets yet. Add one in Plan.", 14.sp, sub = true)
                        st.targets.take(3).forEach { t ->
                            Row { T(t.title, 15.sp, FontWeight.Medium, mod = Modifier.weight(1f)); T("${t.pct()}%", 15.sp, color = P.accent) }
                            Progress(t.pct() / 100f)
                        }
                        Btn("Open Plan", filled = false) { go(1) }
                    }
                    "habits" -> Glass {
                        val d = today()
                        val done = st.habits.count { d in it.done }
                        T("TODAY'S HABITS  $done/${st.habits.size}", 12.sp, FontWeight.SemiBold, sub = true)
                        if (st.habits.isNotEmpty()) Progress(done / st.habits.size.toFloat())
                        if (st.habits.isEmpty()) T("No habits yet. Add them in Plan.", 14.sp, sub = true)
                        st.habits.take(6).forEach { h ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(d in h.done, { st.toggleHabit(h.id) }, colors = ckc())
                                T(h.name, 15.sp, mod = Modifier.weight(1f))
                                T("🔥 ${streak(h)}", 13.sp, sub = true)
                            }
                        }
                    }
                    "focus" -> Glass {
                        val tdy = st.logs.filter { it.start >= dayStart(0) }
                        T("FOCUS TODAY", 12.sp, FontWeight.SemiBold, sub = true)
                        T("${tdy.sumOf { it.minutes }} min", 34.sp, FontWeight.Bold)
                        T("${tdy.size} sessions completed", 14.sp, sub = true)
                        Btn("Start a session") { go(2) }
                    }
                    "skills" -> Glass {
                        T("SKILLS", 12.sp, FontWeight.SemiBold, sub = true)
                        if (st.skills.isEmpty()) T("No skills yet. Add them in Plan.", 14.sp, sub = true)
                        st.skills.take(3).forEach { s ->
                            Row { T(s.name, 15.sp, FontWeight.Medium, mod = Modifier.weight(1f)); T("${dur(s.loggedMin * 60000L)} / ${dur(s.goalMin * 60000L)}", 13.sp, sub = true) }
                            Progress(s.loggedMin / s.goalMin.coerceAtLeast(1).toFloat())
                        }
                    }
                    "usage" -> Glass {
                        T("SCREEN TIME TODAY", 12.sp, FontWeight.SemiBold, sub = true)
                        val u = usage
                        if (u != null) T(dur(u), 34.sp, FontWeight.Bold)
                        else if (usageOn(ctx)) T("Loading…", 14.sp, sub = true)
                        else {
                            T("Allow usage access to see your phone usage.", 14.sp, sub = true)
                            Btn("Grant access") { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CountdownCard(st: AppState, now: Long) {
    val t = st.targets.filter { it.deadline > now }.minByOrNull { it.deadline }
    Glass {
        T("NEXT DEADLINE", 12.sp, FontWeight.SemiBold, sub = true)
        if (t == null) {
            T("No upcoming deadlines. Add a target with a date in Plan.", 14.sp, sub = true)
        } else {
            T(t.title, 20.sp, FontWeight.Bold)
            val d = t.deadline - now
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(d / 86400000 to "days", (d / 3600000) % 24 to "hrs", (d / 60000) % 60 to "min", (d / 1000) % 60 to "sec").forEach { (v, l) ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(P.fg.copy(alpha = 0.07f)).padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) { T("$v", 24.sp, FontWeight.Bold); T(l, 11.sp, sub = true) }
                }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════
//  PLAN: TARGETS / HABITS / SKILLS
// ═════════════════════════════════════════════════════════════════════
@Composable
fun PlanScreen(st: AppState) {
    var sub by rememberSaveable { mutableIntStateOf(0) }
    Screen("Plan") {
        item { Tabs(listOf("Targets", "Habits", "Skills"), sub) { sub = it } }
        when (sub) { 0 -> targetItems(st); 1 -> habitItems(st); else -> skillItems(st) }
    }
}

fun LazyListScope.targetItems(st: AppState) {
    item { AddTarget(st) }
    items(st.targets.toList(), key = { it.id }) { t -> TargetCard(st, t) }
}

@Composable
fun AddTarget(st: AppState) {
    val ctx = LocalContext.current
    var title by remember { mutableStateOf("") }
    var dl by remember { mutableLongStateOf(0L) }
    Glass {
        T("New target", 16.sp, FontWeight.SemiBold)
        Field(title, { title = it }, "What do you want to achieve?")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Btn(if (dl > 0) fmtDate(dl) else "Pick deadline", filled = false) { pickDate(ctx, dl) { dl = it } }
            Spacer(Modifier.weight(1f))
            Btn("Add") {
                if (title.isNotBlank()) { st.targets.add(0, Target(nid(), title.trim(), dl, emptyList(), 0)); title = ""; dl = 0L }
            }
        }
    }
}

@Composable
fun TargetCard(st: AppState, t: Target) {
    val ctx = LocalContext.current
    var msText by remember { mutableStateOf("") }
    Glass {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(t.title, 18.sp, FontWeight.SemiBold, mod = Modifier.weight(1f))
            T("${t.pct()}%", 16.sp, FontWeight.SemiBold, color = P.accent)
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Default.Delete, "Delete", tint = P.sub, modifier = Modifier.size(22.dp).clickable { st.targets.removeAll { it.id == t.id } })
        }
        Progress(t.pct() / 100f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val left = if (t.deadline > 0) ((t.deadline - System.currentTimeMillis()) / 86400000).toInt() else 0
            T(if (t.deadline > 0) "Due ${fmtDate(t.deadline)}  ·  ${if (left >= 0) "$left days left" else "overdue"}" else "No deadline", 13.sp, sub = true, mod = Modifier.weight(1f))
            Btn("Date", filled = false) { pickDate(ctx, t.deadline) { d -> st.targets.upd({ it.id == t.id }) { x -> x.copy(deadline = d) } } }
        }
        t.ms.forEachIndexed { i, m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(m.done, { v ->
                    st.targets.upd({ it.id == t.id }) { x -> x.copy(ms = x.ms.mapIndexed { j, y -> if (j == i) y.copy(done = v) else y }) }
                }, colors = ckc())
                T(m.title, 15.sp, sub = m.done, mod = Modifier.weight(1f))
                Icon(Icons.Default.Close, "Remove", tint = P.sub, modifier = Modifier.size(18.dp).clickable {
                    st.targets.upd({ it.id == t.id }) { x -> x.copy(ms = x.ms.filterIndexed { j, _ -> j != i }) }
                })
            }
        }
        if (t.ms.isEmpty()) {
            T("Manual progress", 13.sp, sub = true)
            Slider(
                value = t.manual / 100f,
                onValueChange = { v -> st.targets.upd({ it.id == t.id }) { x -> x.copy(manual = (v * 100).toInt()) } },
                colors = SliderDefaults.colors(thumbColor = P.accent, activeTrackColor = P.accent, inactiveTrackColor = P.fg.copy(alpha = 0.15f))
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { Field(msText, { msText = it }, "Add milestone") }
            Btn("Add") {
                if (msText.isNotBlank()) {
                    st.targets.upd({ it.id == t.id }) { x -> x.copy(ms = x.ms + Milestone(msText.trim(), false)) }
                    msText = ""
                }
            }
        }
    }
}

fun LazyListScope.habitItems(st: AppState) {
    item { AddHabit(st) }
    item {
        val d = today()
        var tt by remember { mutableStateOf("") }
        val todays = st.tasks.filter { it.date == d }
        Glass {
            T("Today's checklist", 16.sp, FontWeight.SemiBold)
            todays.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(t.done, { v -> st.tasks.upd({ it.id == t.id }) { x -> x.copy(done = v) } }, colors = ckc())
                    T(t.title, 15.sp, sub = t.done, mod = Modifier.weight(1f))
                    Icon(Icons.Default.Close, "Remove", tint = P.sub, modifier = Modifier.size(18.dp).clickable { st.tasks.removeAll { it.id == t.id } })
                }
            }
            if (todays.isEmpty()) T("Nothing planned for today.", 14.sp, sub = true)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { Field(tt, { tt = it }, "Add a task for today") }
                Btn("Add") { if (tt.isNotBlank()) { st.tasks.add(Task(nid(), tt.trim(), d, false)); tt = "" } }
            }
        }
    }
    listOf("Morning", "Day", "Evening").forEach { r ->
        item(key = "routine-$r") {
            val d = today()
            val hs = st.habits.filter { it.routine == r }
            Glass {
                Row {
                    T("$r routine", 16.sp, FontWeight.SemiBold, mod = Modifier.weight(1f))
                    if (hs.isNotEmpty()) T("${hs.count { d in it.done }}/${hs.size}", 14.sp, sub = true)
                }
                if (hs.isEmpty()) T("No habits in this routine.", 14.sp, sub = true)
                hs.forEach { h ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(d in h.done, { st.toggleHabit(h.id) }, colors = ckc())
                        T(h.name, 15.sp, mod = Modifier.weight(1f))
                        T("🔥 ${streak(h)}", 13.sp, sub = true)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Default.Delete, "Delete", tint = P.sub, modifier = Modifier.size(20.dp).clickable { st.habits.removeAll { it.id == h.id } })
                    }
                }
            }
        }
    }
}

@Composable
fun AddHabit(st: AppState) {
    var name by remember { mutableStateOf("") }
    var routine by remember { mutableStateOf("Morning") }
    Glass {
        T("New habit", 16.sp, FontWeight.SemiBold)
        Field(name, { name = it }, "e.g. Read 20 pages")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Morning", "Day", "Evening").forEach { Chip(it, routine == it) { routine = it } }
            Spacer(Modifier.weight(1f))
            Btn("Add") { if (name.isNotBlank()) { st.habits.add(Habit(nid(), name.trim(), routine, emptyList())); name = "" } }
        }
    }
}

fun LazyListScope.skillItems(st: AppState) {
    item {
        var name by remember { mutableStateOf("") }
        var hours by remember { mutableStateOf("") }
        Glass {
            T("New skill", 16.sp, FontWeight.SemiBold)
            Field(name, { name = it }, "e.g. Guitar, Kotlin, Spanish")
            Field(hours, { hours = it.filter { c -> c.isDigit() } }, "Goal in hours (e.g. 100)", num = true)
            Btn("Add skill") {
                if (name.isNotBlank()) {
                    st.skills.add(Skill(nid(), name.trim(), (hours.toIntOrNull() ?: 100) * 60, 0)); name = ""; hours = ""
                }
            }
        }
    }
    items(st.skills.toList(), key = { it.id }) { s ->
        Glass {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(s.name, 18.sp, FontWeight.SemiBold, mod = Modifier.weight(1f))
                Icon(Icons.Default.Delete, "Delete", tint = P.sub, modifier = Modifier.size(22.dp).clickable { st.skills.removeAll { it.id == s.id } })
            }
            Progress(s.loggedMin / s.goalMin.coerceAtLeast(1).toFloat())
            T("${dur(s.loggedMin * 60000L)} of ${dur(s.goalMin * 60000L)}  ·  ${(s.loggedMin * 100 / s.goalMin.coerceAtLeast(1))}%", 13.sp, sub = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60).forEach { m ->
                    Btn("+${m}m", filled = false) { st.skills.upd({ it.id == s.id }) { x -> x.copy(loggedMin = x.loggedMin + m) } }
                }
                Btn("−15m", filled = false) { st.skills.upd({ it.id == s.id }) { x -> x.copy(loggedMin = (x.loggedMin - 15).coerceAtLeast(0)) } }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════
//  FOCUS: POMODORO + DEEP FOCUS BLOCKER
// ═════════════════════════════════════════════════════════════════════
@Composable
fun FocusScreen(st: AppState) {
    val ctx = LocalContext.current
    var sub by rememberSaveable { mutableIntStateOf(0) }
    var q by rememberSaveable { mutableStateOf("") }
    val apps = remember { launcherApps(ctx) }
    Screen("Focus") {
        item { Tabs(listOf("Timer", "Deep Focus"), sub) { sub = it } }
        if (sub == 0) timerItems(st) else deepItems(st, apps, q) { q = it }
    }
}

fun LazyListScope.timerItems(st: AppState) {
    item {
        val now by rememberNow()
        val p = P
        val total = st.modeMs().coerceAtLeast(1L)
        val rem = if (st.timerRunning) (st.timerEnd - now).coerceAtLeast(0L) else st.timerLeftMs
        LaunchedEffect(now / 1000, st.timerRunning) {
            if (st.timerRunning && System.currentTimeMillis() >= st.timerEnd) st.finishTimer()
        }
        Glass {
            Tabs(listOf("Focus", "Short break", "Long break"), st.timerMode) { st.setMode(it) }
            Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(240.dp)) {
                    val sw = 18.dp.toPx()
                    val tl = Offset(sw / 2, sw / 2)
                    val sz = Size(size.width - sw, size.height - sw)
                    drawArc(p.fg.copy(alpha = 0.10f), -90f, 360f, false, tl, sz, style = Stroke(sw))
                    drawArc(p.accent, -90f, 360f * (1f - rem / total.toFloat()), false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val s = rem / 1000
                    T("%02d:%02d".format(s / 60, s % 60), 54.sp, FontWeight.Bold)
                    T(when (st.timerMode) { 0 -> "Focus"; 1 -> "Short break"; else -> "Long break" }, 14.sp, sub = true)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                Btn(if (st.timerRunning) "Pause" else "Start") { if (st.timerRunning) st.pauseTimer() else st.startTimer() }
                Btn("Reset", filled = false) { st.resetTimer() }
                Btn("Skip", filled = false) { st.skipTimer() }
            }
        }
    }
    item {
        Glass {
            val tdy = st.logs.filter { it.start >= dayStart(0) }
            T("Today", 13.sp, FontWeight.SemiBold, sub = true)
            T("${tdy.sumOf { it.minutes }} min  ·  ${tdy.size} sessions", 20.sp, FontWeight.Bold)
            T("Long break after every 4 focus sessions. Completed: ${st.cycles % 4}/4 in this cycle.", 13.sp, sub = true)
        }
    }
    item {
        Glass {
            T("Pomodoro lengths", 16.sp, FontWeight.SemiBold)
            Stepper("Focus", st.pFocus, " min", 1, 120) { st.pFocus = it; if (!st.timerRunning && st.timerMode == 0) st.timerLeftMs = st.modeMs() }
            Stepper("Short break", st.pShort, " min", 1, 60) { st.pShort = it; if (!st.timerRunning && st.timerMode == 1) st.timerLeftMs = st.modeMs() }
            Stepper("Long break", st.pLong, " min", 1, 90) { st.pLong = it; if (!st.timerRunning && st.timerMode == 2) st.timerLeftMs = st.modeMs() }
        }
    }
}

fun LazyListScope.deepItems(st: AppState, apps: List<Pair<String, String>>, q: String, setQ: (String) -> Unit) {
    item {
        val ctx = LocalContext.current
        val now by rememberNow()
        var mins by rememberSaveable { mutableIntStateOf(30) }
        val active = now < st.deepEnd
        val a11y = remember(st.resumeTick) { a11yOn(ctx) }
        Glass {
            T("Deep Focus blocker", 18.sp, FontWeight.SemiBold)
            if (active) {
                T(dur(st.deepEnd - now), 44.sp, FontWeight.Bold)
                T("remaining. ${st.blocked.size} apps are blocked.", 14.sp, sub = true)
                Btn("End early", filled = false) { st.deepEnd = 0L; st.flush() }
            } else {
                T("Blocked apps are sent back to the home screen while Deep Focus is running.", 14.sp, sub = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60, 90, 120).forEach { Chip("${it}m", mins == it) { mins = it } }
                }
                Btn("Start Deep Focus") {
                    if (st.blocked.isEmpty()) toast(ctx, "Select at least one app to block")
                    else if (!a11y) toast(ctx, "Enable the Life OS Deep Focus accessibility service first")
                    else { st.deepEnd = System.currentTimeMillis() + mins * 60000L; st.flush() }
                }
            }
        }
    }
    item {
        val ctx = LocalContext.current
        val a11y = remember(st.resumeTick) { a11yOn(ctx) }
        Glass {
            T("Accessibility service: ${if (a11y) "ON" else "OFF"}", 15.sp, FontWeight.SemiBold, color = if (a11y) Color(0xFF30D158) else Color(0xFFFF9F0A))
            if (!a11y) {
                T("Android needs this to detect which app is open. Settings → Accessibility → Installed apps → Life OS → turn on. On Android 13+ you may first need App info → ⋮ → Allow restricted settings.", 13.sp, sub = true)
                Btn("Open accessibility settings") { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            }
        }
    }
    item {
        Glass {
            T("Apps to block (${st.blocked.size} selected)", 16.sp, FontWeight.SemiBold)
            Field(q, setQ, "Search apps")
        }
    }
    appItems(apps.filter { it.second.contains(q, ignoreCase = true) }, st.blocked)
}

fun LazyListScope.appItems(apps: List<Pair<String, String>>, selected: MutableList<String>) {
    items(apps, key = { it.first }) { a ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(P.fill).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(a.first in selected, { v -> if (v) { if (a.first !in selected) selected.add(a.first) } else selected.remove(a.first) }, colors = ckc())
            T(a.second, 15.sp)
        }
    }
}

// ═════════════════════════════════════════════════════════════════════
//  INSIGHTS: USAGE / LEAKAGE / REPORTS / TIME MAP
// ═════════════════════════════════════════════════════════════════════
@Composable
fun InsightsScreen(st: AppState) {
    val ctx = LocalContext.current
    var sub by rememberSaveable { mutableIntStateOf(0) }
    val has = remember(st.resumeTick) { usageOn(ctx) }
    val data by produceState<List<Usage>?>(null, st.resumeTick, has) {
        value = if (has) withContext(Dispatchers.Default) {
            (6 downTo 0).map { computeUsage(ctx, dayStart(-it), dayStart(-it + 1)) }
        } else null
    }
    val apps = remember { launcherApps(ctx) }
    val labels = remember { apps.toMap() }
    val lab: (String) -> String = { labels[it] ?: it.substringAfterLast('.').replaceFirstChar { c -> c.uppercase() } }
    Screen("Insights") {
        item { Tabs(listOf("Usage", "Leakage", "Reports", "Time Map"), sub) { sub = it } }
        val d = data
        when (sub) {
            0 -> if (!has) permItem(ctx) else if (d == null) loadingItem() else usageItems(d.last(), lab)
            1 -> if (!has) permItem(ctx) else if (d == null) loadingItem() else leakItems(st, d, lab, apps)
            2 -> reportItems(st, d)
            else -> mapItems(st, d?.last(), has, ctx)
        }
    }
}

fun LazyListScope.permItem(ctx: Context) {
    item {
        Glass {
            T("Usage access needed", 18.sp, FontWeight.SemiBold)
            T("Life OS reads on-device app usage statistics to build these insights. The data never leaves your phone.", 14.sp, sub = true)
            Btn("Grant usage access") { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        }
    }
}

fun LazyListScope.loadingItem() { item { Glass { T("Loading usage data…", 14.sp, sub = true) } } }

fun LazyListScope.usageItems(t: Usage, lab: (String) -> String) {
    item { Glass { T("SCREEN TIME TODAY", 12.sp, FontWeight.SemiBold, sub = true); T(dur(t.total), 44.sp, FontWeight.Bold) } }
    item {
        val top = t.perApp.entries.sortedByDescending { it.value }.take(12)
        val mx = (top.firstOrNull()?.value ?: 1L).coerceAtLeast(1L)
        Glass {
            T("Most used apps", 16.sp, FontWeight.SemiBold)
            if (top.isEmpty()) T("No usage recorded yet today.", 14.sp, sub = true)
            top.forEach { e ->
                Row { T(lab(e.key), 14.sp, mod = Modifier.weight(1f)); T(dur(e.value), 14.sp, sub = true) }
                Progress(e.value.toFloat() / mx)
            }
        }
    }
}

fun LazyListScope.leakItems(st: AppState, week: List<Usage>, lab: (String) -> String, apps: List<Pair<String, String>>) {
    val custom = st.distracting.toList()
    fun leakOf(u: Usage): Long = u.perApp.filter { it.key in custom }.values.sum()
    val today = week.last()
    val leak = leakOf(today)
    val lim = st.leakLimit * 60000L
    val red = Color(0xFFFF453A)
    item {
        Glass {
            T("TIME LEAKED TODAY", 12.sp, FontWeight.SemiBold, sub = true)
            T(dur(leak), 44.sp, FontWeight.Bold, color = if (leak > lim) red else P.fg)
            Progress(leak / lim.toFloat(), if (leak > lim) red else null)
            T(if (leak > lim) "Over your ${st.leakLimit} min limit by ${dur(leak - lim)}." else "${dur(lim - leak)} left before your ${st.leakLimit} min limit.", 14.sp, sub = true)
            Stepper("Daily leak limit", st.leakLimit, " min", 15, 480, 15) { st.leakLimit = it }
        }
    }
    item {
        val avg = week.sumOf { leakOf(it) } / week.size
        val labels = (6 downTo 0).map { i -> SimpleDateFormat("EEE", Locale.getDefault()).format(Date(dayStart(-i))).take(2) }
        Glass {
            T("Last 7 days (minutes leaked)", 16.sp, FontWeight.SemiBold)
            Bars(week.map { leakOf(it) / 60000f }, labels, red)
            T("Average ${dur(avg)} a day. At this pace that is about ${"%.1f".format(avg * 365 / 86400000.0)} full days a year.", 13.sp, sub = true)
        }
    }
    item {
        val ctx = LocalContext.current
        Glass {
            T("What counts as a leak?", 16.sp, FontWeight.SemiBold)
            T("Mark the apps that waste your time. Tap to toggle.", 13.sp, sub = true)
            Btn("Auto-detect social & video apps", filled = false) {
                var n = 0
                apps.filter { a -> LEAK_HINTS.any { a.first.contains(it) } }.forEach { if (it.first !in st.distracting) { st.distracting.add(it.first); n++ } }
                toast(ctx, if (n > 0) "Added $n apps" else "Nothing new found")
            }
        }
    }
    val top = today.perApp.entries.sortedByDescending { it.value }.take(10)
    items(top, key = { it.key }) { e ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(P.fill).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T(lab(e.key), 15.sp); T(dur(e.value), 12.sp, sub = true) }
            Chip(if (e.key in st.distracting) "Leak" else "Mark", e.key in st.distracting) {
                if (e.key in st.distracting) st.distracting.remove(e.key) else st.distracting.add(e.key)
            }
        }
    }
}

fun LazyListScope.reportItems(st: AppState, week: List<Usage>?) {
    val labels = (6 downTo 0).map { i -> SimpleDateFormat("EEE", Locale.getDefault()).format(Date(dayStart(-i))).take(2) }
    item {
        Glass {
            T("Screen time (hours)", 16.sp, FontWeight.SemiBold)
            if (week == null) T("Grant usage access in the Usage tab to see this chart.", 14.sp, sub = true)
            else Bars(week.map { it.total / 3600000f }, labels, P.accent)
        }
    }
    item {
        Glass {
            T("Focus minutes", 16.sp, FontWeight.SemiBold)
            Bars((6 downTo 0).map { i -> st.logs.filter { it.start >= dayStart(-i) && it.start < dayStart(-i + 1) }.sumOf { it.minutes }.toFloat() }, labels, Color(0xFF30D158))
        }
    }
    item {
        Glass {
            T("Habit completion (%)", 16.sp, FontWeight.SemiBold)
            if (st.habits.isEmpty()) T("Add habits in Plan to see this chart.", 14.sp, sub = true)
            else Bars((6 downTo 0).map { i ->
                val key = dateFmt().format(Date(dayStart(-i)))
                st.habits.count { key in it.done } * 100f / st.habits.size
            }, labels, Color(0xFFFF9F0A))
        }
    }
    item {
        Glass {
            T("Summary", 16.sp, FontWeight.SemiBold)
            val avg = if (st.targets.isEmpty()) 0 else st.targets.sumOf { it.pct() } / st.targets.size
            T("Targets: ${st.targets.size} active, average progress $avg%", 14.sp)
            T("Skills: ${dur(st.skills.sumOf { it.loggedMin } * 60000L)} logged in total", 14.sp)
            T("Focus: ${dur(st.logs.sumOf { it.minutes } * 60000L)} across ${st.logs.size} sessions", 14.sp)
            T("Best habit streak: ${st.habits.maxOfOrNull { streak(it) } ?: 0} days", 14.sp)
        }
    }
}

fun LazyListScope.mapItems(st: AppState, t: Usage?, has: Boolean, ctx: Context) {
    if (!has) permItem(ctx)
    item {
        val p = P
        val focus = LongArray(24)
        st.logs.filter { it.start >= dayStart(0) }.forEach { spread(it.start, it.start + it.minutes * 60000L, focus) }
        Glass {
            T("Daily Time Map", 18.sp, FontWeight.SemiBold)
            Box(Modifier.fillMaxWidth().height(290.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(280.dp)) {
                    fun ring(arr: LongArray?, inset: Float, sw: Float, col: Color) {
                        for (h in 0 until 24) {
                            val f = ((arr?.get(h) ?: 0L) / 3600000f).coerceIn(0f, 1f)
                            val tl = Offset(inset, inset)
                            val sz = Size(size.width - 2 * inset, size.height - 2 * inset)
                            drawArc(p.fg.copy(alpha = 0.07f), -90f + h * 15f + 0.6f, 14f, false, tl, sz, style = Stroke(sw))
                            if (f > 0f) drawArc(col.copy(alpha = 0.25f + 0.75f * f), -90f + h * 15f + 0.6f, 14f, false, tl, sz, style = Stroke(sw))
                        }
                    }
                    ring(t?.perHour, 12.dp.toPx(), 22.dp.toPx(), p.accent)
                    ring(focus, 38.dp.toPx(), 22.dp.toPx(), Color(0xFF30D158))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    T("24h", 28.sp, FontWeight.Bold)
                    T("midnight at top", 11.sp, sub = true)
                }
            }
            T("Outer ring: phone use per hour. Inner ring: focus sessions. Clockwise from midnight; brighter means more minutes.", 13.sp, sub = true)
            val peak = t?.perHour?.withIndex()?.maxByOrNull { it.value }
            if (peak != null && peak.value > 0) T("Peak phone hour: %02d:00 (${dur(peak.value)})".format(peak.index), 14.sp, FontWeight.Medium)
        }
    }
    item {
        Glass {
            T("Phone use by hour (minutes)", 16.sp, FontWeight.SemiBold)
            if (t == null) T("Grant usage access to see hourly usage.", 14.sp, sub = true)
            else Bars(t.perHour.map { it / 60000f }, (0 until 24).map { if (it % 6 == 0) "$it" else "" }, P.accent)
        }
    }
}

// ═════════════════════════════════════════════════════════════════════
//  SETTINGS: APPEARANCE, THEMES, DASHBOARD, REMINDERS, BACKUP, PRIVACY
// ═════════════════════════════════════════════════════════════════════
@Composable
fun SettingsScreen(st: AppState) {
    val ctx = LocalContext.current
    var notif by remember { mutableStateOf(notifOk(ctx)) }
    var confirmWipe by remember { mutableStateOf(false) }
    val notifL = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notif = it }
    val wallL = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) st.setWallpaper(u) }
    val expL = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u ->
        if (u != null) try {
            ctx.contentResolver.openOutputStream(u)?.use { it.write(st.toJson().toString(2).toByteArray()) }
            toast(ctx, "Backup saved")
        } catch (e: Exception) { toast(ctx, "Backup failed: ${e.message}") }
    }
    val impL = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) try {
            val text = ctx.contentResolver.openInputStream(u)?.use { String(it.readBytes()) } ?: ""
            toast(ctx, if (st.restore(text)) "Backup restored" else "Not a valid Life OS backup")
        } catch (e: Exception) { toast(ctx, "Restore failed: ${e.message}") }
    }
    val usage = remember(st.resumeTick) { usageOn(ctx) }
    val a11y = remember(st.resumeTick) { a11yOn(ctx) }

    Screen("Settings") {
        // ── Appearance ──
        item {
            var hue by remember { mutableFloatStateOf(210f) }
            val sc = SliderDefaults.colors(thumbColor = P.accent, activeTrackColor = P.accent, inactiveTrackColor = P.fg.copy(alpha = 0.15f))
            Glass {
                T("Appearance", 18.sp, FontWeight.SemiBold)
                Tabs(listOf("System", "Light", "Dark"), st.mode) { st.mode = it }
                T("Accent colour", 13.sp, sub = true)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ACCENTS.forEach { c ->
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(Color(c))
                                .border(if (st.accent == c) 3.dp else 1.dp, if (st.accent == c) P.fg else P.edge2, CircleShape)
                                .clickable { st.accent = c }
                        )
                    }
                }
                T("Custom hue", 13.sp, sub = true)
                Slider(hue, { hue = it; st.accent = android.graphics.Color.HSVToColor(floatArrayOf(it, 0.75f, 1f)) }, valueRange = 0f..360f, colors = sc)
                T("Glass intensity", 13.sp, sub = true)
                Slider(st.glass, { st.glass = it }, colors = sc)
                T("Wallpaper dim", 13.sp, sub = true)
                Slider(st.dim, { st.dim = it }, valueRange = 0f..0.8f, colors = sc)
                T("Wallpaper blur", 13.sp, sub = true)
                Slider(st.blur, { st.blur = it }, colors = sc)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("Choose wallpaper") { wallL.launch("image/*") }
                    if (st.wallpaper != null) Btn("Remove", filled = false) { st.clearWallpaper() }
                }
            }
        }
        // ── Saved themes ──
        item {
            var name by remember { mutableStateOf("") }
            Glass {
                T("Saved themes", 18.sp, FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { Field(name, { name = it }, "Name current look") }
                    Btn("Save") {
                        if (name.isNotBlank()) { st.themes.add(Preset(name.trim(), st.mode, st.accent, st.glass, st.dim, st.blur)); name = "" }
                    }
                }
                if (st.themes.isEmpty()) T("No saved themes yet.", 14.sp, sub = true)
                st.themes.toList().forEach { pr ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(Color(pr.accent)))
                        T(pr.name, 15.sp, mod = Modifier.weight(1f))
                        Btn("Apply", filled = false) { st.mode = pr.mode; st.accent = pr.accent; st.glass = pr.glass; st.dim = pr.dim; st.blur = pr.blur }
                        Icon(Icons.Default.Delete, "Delete", tint = P.sub, modifier = Modifier.size(20.dp).clickable { st.themes.remove(pr) })
                    }
                }
            }
        }
        // ── Dashboard ──
        item {
            Glass {
                T("Customize dashboard", 18.sp, FontWeight.SemiBold)
                st.dashOrder.toList().forEachIndexed { i, k ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T(DASH_NAMES[k] ?: k, 15.sp, mod = Modifier.weight(1f))
                        Icon(Icons.Default.KeyboardArrowUp, "Up", tint = P.sub, modifier = Modifier.size(28.dp).clickable {
                            if (i > 0) { val x = st.dashOrder[i]; st.dashOrder[i] = st.dashOrder[i - 1]; st.dashOrder[i - 1] = x }
                        })
                        Icon(Icons.Default.KeyboardArrowDown, "Down", tint = P.sub, modifier = Modifier.size(28.dp).clickable {
                            if (i < st.dashOrder.size - 1) { val x = st.dashOrder[i]; st.dashOrder[i] = st.dashOrder[i + 1]; st.dashOrder[i + 1] = x }
                        })
                        Switch(k !in st.dashHidden, { v -> if (v) st.dashHidden.remove(k) else if (k !in st.dashHidden) st.dashHidden.add(k) },
                            colors = SwitchDefaults.colors(checkedTrackColor = P.accent, checkedThumbColor = Color.White))
                    }
                }
            }
        }
        // ── Reminders ──
        item {
            var title by remember { mutableStateOf("") }
            var rh by remember { mutableIntStateOf(8) }
            var rm by remember { mutableIntStateOf(0) }
            Glass {
                T("Reminders", 18.sp, FontWeight.SemiBold)
                if (!notif) {
                    T("Allow notifications so reminders and timers can alert you.", 13.sp, sub = true)
                    Btn("Allow notifications") {
                        if (Build.VERSION.SDK_INT >= 33) notifL.launch(Manifest.permission.POST_NOTIFICATIONS) else notif = true
                    }
                }
                Field(title, { title = it }, "Reminder text")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("%02d:%02d".format(rh, rm), filled = false) {
                        AndroidTimePicker(ctx, { _, h, m -> rh = h; rm = m }, rh, rm, true).show()
                    }
                    Spacer(Modifier.weight(1f))
                    Btn("Add daily") {
                        if (title.isNotBlank()) {
                            val r = Reminder(nid(), title.trim(), rh, rm, true)
                            st.reminders.add(r); scheduleReminder(ctx, r); title = ""
                        }
                    }
                }
                st.reminders.toList().forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { T(r.title, 15.sp); T("Daily at %02d:%02d".format(r.hour, r.minute), 12.sp, sub = true) }
                        Switch(r.on, { v ->
                            st.reminders.upd({ it.id == r.id }) { x -> x.copy(on = v) }
                            scheduleReminder(ctx, r.copy(on = v))
                        }, colors = SwitchDefaults.colors(checkedTrackColor = P.accent, checkedThumbColor = Color.White))
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Default.Delete, "Delete", tint = P.sub, modifier = Modifier.size(20.dp).clickable {
                            cancelReminder(ctx, r); st.reminders.removeAll { it.id == r.id }
                        })
                    }
                }
            }
        }
        // ── Backup ──
        item {
            Glass {
                T("Backup & restore", 18.sp, FontWeight.SemiBold)
                T("Saves all targets, habits, skills, reminders, themes, focus history and settings to a JSON file you choose. The wallpaper image is not included.", 13.sp, sub = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("Export") { expL.launch("lifeos-backup-${today()}.json") }
                    Btn("Restore", filled = false) { impL.launch(arrayOf("*/*")) }
                }
            }
        }
        // ── Privacy Center ──
        item {
            Glass {
                T("Privacy Center", 18.sp, FontWeight.SemiBold)
                T("Everything stays on this phone. Life OS does not request internet permission, has no accounts, no ads and no analytics. Nothing is uploaded anywhere.", 13.sp, sub = true)
                PermRow("Usage access", usage, "Phone usage, leakage and time map") { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                PermRow("Accessibility (Deep Focus)", a11y, "Only checks which app is open while Deep Focus runs. No screen content is read.") { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                PermRow("Notifications", notif, "Reminders and timer alerts") {
                    if (Build.VERSION.SDK_INT >= 33 && !notif) notifL.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                }
                T("Stored: ${st.targets.size} targets, ${st.habits.size} habits, ${st.skills.size} skills, ${st.reminders.size} reminders, ${st.logs.size} focus sessions.", 13.sp, sub = true)
                Btn("Delete all my data", filled = false) { confirmWipe = true }
            }
        }
    }
    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("Delete all data?") },
            text = { Text("This permanently removes everything stored by Life OS on this phone, including the wallpaper. It cannot be undone.") },
            confirmButton = { TextButton({ st.wipe(); confirmWipe = false }) { Text("Delete") } },
            dismissButton = { TextButton({ confirmWipe = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun PermRow(name: String, on: Boolean, why: String, manage: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(name, 15.sp, FontWeight.Medium)
            T(why, 12.sp, sub = true)
        }
        Spacer(Modifier.width(8.dp))
        T(if (on) "ON" else "OFF", 13.sp, FontWeight.Bold, color = if (on) Color(0xFF30D158) else Color(0xFFFF9F0A))
        Spacer(Modifier.width(8.dp))
        Btn("Manage", filled = false, onClick = manage)
    }
}
