package io.github.fredfokan.cleaner

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import java.io.File

data class AppEntry(
    val pkg: String,
    val label: String,
    val system: Boolean,
    val enabled: Boolean,
    val installed: Boolean,
    val version: String,
    val firstInstall: Long,
    val lastUpdate: Long,
    val apkBytes: Long,
    val dataBytes: Long,
    val cacheBytes: Long,
    val lastUsed: Long,
    val apkPaths: List<String>,
) {
    val totalBytes get() = apkBytes + dataBytes
    val launchable get() = installed && enabled
}

data class Perm(val name: String, val granted: Boolean) {
    val short get() = name.substringAfterLast('.')
}

data class Storage(val total: Long, val free: Long)

enum class Filter(val label: String) { USER("USER"), SYSTEM("SYSTÈME"), BLOAT("BLOAT"), REMOVED("RETIRÉES") }

enum class Sort(val label: String) { SIZE("TAILLE"), IDLE("INACTIVES"), NAME("NOM"), RECENT("RÉCENTES") }

/** Paquets qu'on refuse de désactiver / désinstaller / vider : risque de bloquer le téléphone. */
private val PROTECTED = setOf(
    "android", "com.android.systemui", "com.android.phone", "com.android.settings",
    "com.android.shell", "com.android.packageinstaller", "com.google.android.packageinstaller",
    "com.android.permissioncontroller", "com.google.android.permissioncontroller",
    "com.sec.android.app.launcher", "com.samsung.android.dialer", "com.android.server.telecom",
    "com.google.android.gms", "com.google.android.gsf", "com.android.vending",
    "moe.shizuku.privileged.api", "com.termux", BuildConfigPkg.NAME,
)
private val PROTECTED_PREFIX = listOf("com.android.providers.", "com.android.networkstack", "com.android.bluetooth")

object BuildConfigPkg { const val NAME = "io.github.fredfokan.cleaner" }

fun isProtected(pkg: String) = pkg in PROTECTED || PROTECTED_PREFIX.any { pkg.startsWith(it) }

object Apps {
    private const val DAY = 86_400_000L

    fun hasUsageAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= 29)
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        else @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun storage(): Storage {
        val s = StatFs(Environment.getDataDirectory().path)
        return Storage(s.totalBytes, s.availableBytes)
    }

    @Suppress("DEPRECATION")
    private fun installed(pm: PackageManager, flags: Int): List<PackageInfo> =
        if (Build.VERSION.SDK_INT >= 33) pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
        else pm.getInstalledPackages(flags)

    @Suppress("DEPRECATION")
    private fun info(pm: PackageManager, pkg: String, flags: Int): PackageInfo =
        if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(flags.toLong()))
        else pm.getPackageInfo(pkg, flags)

    /** Dernière utilisation par paquet (sur ~2 ans, selon ce qu'Android a gardé). */
    private fun lastUsed(ctx: Context): Map<String, Long> = runCatching {
        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        usm.queryAndAggregateUsageStats(now - 730 * DAY, now).mapValues { (_, u) ->
            maxOf(u.lastTimeUsed, if (Build.VERSION.SDK_INT >= 29) u.lastTimeVisible else 0L)
        }
    }.getOrDefault(emptyMap())

    fun load(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        val usage = if (hasUsageAccess(ctx)) lastUsed(ctx) else emptyMap()
        val ssm = ctx.getSystemService(StorageStatsManager::class.java)
        val user = Process.myUserHandle()
        val flags = PackageManager.MATCH_UNINSTALLED_PACKAGES or PackageManager.MATCH_DISABLED_COMPONENTS
        return installed(pm, flags).mapNotNull { p ->
            val ai = p.applicationInfo ?: return@mapNotNull null
            val isInstalled = ai.flags and ApplicationInfo.FLAG_INSTALLED != 0
            val paths = listOfNotNull(ai.sourceDir) + (ai.splitSourceDirs?.toList() ?: emptyList())
            val stats = if (isInstalled) runCatching { ssm.queryStatsForPackage(ai.storageUuid, p.packageName, user) }.getOrNull() else null
            AppEntry(
                pkg = p.packageName,
                label = runCatching { ai.loadLabel(pm).toString() }.getOrDefault(p.packageName),
                system = ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0,
                enabled = ai.enabled,
                installed = isInstalled,
                version = p.versionName ?: "?",
                firstInstall = p.firstInstallTime,
                lastUpdate = p.lastUpdateTime,
                apkBytes = stats?.appBytes ?: if (isInstalled) paths.sumOf { File(it).length() } else 0L,
                dataBytes = stats?.dataBytes ?: 0L,
                cacheBytes = stats?.cacheBytes ?: 0L,
                lastUsed = usage[p.packageName] ?: 0L,
                apkPaths = paths,
            )
        }
    }

    /** Permissions « dangereuses » (caméra, micro, position…) demandées par l'appli. */
    fun permissions(ctx: Context, pkg: String): List<Perm> = runCatching {
        val pm = ctx.packageManager
        val p = info(pm, pkg, PackageManager.GET_PERMISSIONS or PackageManager.MATCH_UNINSTALLED_PACKAGES)
        val names = p.requestedPermissions ?: return@runCatching emptyList()
        val flags = p.requestedPermissionsFlags ?: IntArray(names.size)
        names.indices.mapNotNull { i ->
            val pi = runCatching { pm.getPermissionInfo(names[i], 0) }.getOrNull() ?: return@mapNotNull null
            val dangerous = if (Build.VERSION.SDK_INT >= 28) pi.protection == PermissionInfo.PROTECTION_DANGEROUS
            else @Suppress("DEPRECATION") (pi.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE) == PermissionInfo.PROTECTION_DANGEROUS
            if (!dangerous) null else Perm(names[i], flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0)
        }.distinctBy { it.name }.sortedWith(compareBy({ !it.granted }, { it.short }))
    }.getOrDefault(emptyList())

    fun sorted(list: List<AppEntry>, sort: Sort): List<AppEntry> = when (sort) {
        Sort.SIZE -> list.sortedByDescending { it.totalBytes }
        Sort.IDLE -> list.sortedWith(compareBy({ if (it.lastUsed == 0L) Long.MIN_VALUE else it.lastUsed }, { -it.totalBytes }))
        Sort.NAME -> list.sortedBy { it.label.lowercase() }
        Sort.RECENT -> list.sortedByDescending { it.firstInstall }
    }

    fun filtered(list: List<AppEntry>, filter: Filter, query: String): List<AppEntry> = list.filter {
        when (filter) {
            Filter.USER -> it.installed && !it.system
            Filter.SYSTEM -> it.installed && it.system
            Filter.BLOAT -> it.installed && it.pkg in BloatList.map
            Filter.REMOVED -> !it.installed
        } && (query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true) ||
            BloatList.map[it.pkg]?.desc?.contains(query, true) == true)
    }
}

fun bytes(b: Long): String = when {
    b >= 1L shl 30 -> "%.1f Go".format(b / (1L shl 30).toDouble())
    b >= 1L shl 20 -> "%.0f Mo".format(b / (1L shl 20).toDouble())
    b >= 1L shl 10 -> "%.0f Ko".format(b / (1L shl 10).toDouble())
    else -> "$b o"
}

fun ago(t: Long, now: Long = System.currentTimeMillis()): String {
    if (t <= 0) return "jamais vu"
    val d = (now - t) / 86_400_000L
    return when {
        d < 1 -> "aujourd'hui"
        d < 2 -> "hier"
        d < 60 -> "il y a $d j"
        d < 730 -> "il y a ${d / 30} mois"
        else -> "il y a ${d / 365} ans"
    }
}
