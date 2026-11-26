package io.github.fredfokan.cleaner

import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/** Résultat d'une commande shell lancée via Shizuku. */
data class CmdResult(val cmd: String, val code: Int, val out: String) {
    val ok get() = code == 0
}

/**
 * Accès au shell ADB (uid 2000) via Shizuku : c'est ce qui permet de désactiver une appli
 * système, de retirer une permission, de forcer un arrêt, etc.
 */
object Shell {
    const val REQUEST_CODE = 4242

    fun binderAlive(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun granted(): Boolean = binderAlive() && runCatching {
        !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun request() = runCatching { Shizuku.requestPermission(REQUEST_CODE) }

    /** Noms de paquets uniquement : rien d'autre n'est jamais injecté dans une commande. */
    private val SAFE = Regex("^[A-Za-z0-9._]+$")
    fun safe(s: String): String = s.also { require(SAFE.matches(it)) { "nom refusé : $it" } }

    suspend fun run(cmd: String): CmdResult = withContext(Dispatchers.IO) {
        if (!granted()) return@withContext CmdResult(cmd, -1, "Shizuku indisponible")
        runCatching {
            // newProcess est privé depuis l'API 13 mais reste le moyen le plus simple
            // pour une commande ponctuelle (pas besoin d'un UserService AIDL).
            val m = Shizuku::class.java.getDeclaredMethod(
                "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java,
            ).apply { isAccessible = true }
            val p = m.invoke(null, arrayOf("sh", "-c", "$cmd 2>&1"), null, null) as Process
            val out = p.inputStream.bufferedReader().readText().trim()
            CmdResult(cmd, p.waitFor(), out)
        }.getOrElse { CmdResult(cmd, -1, it.message ?: it.toString()) }
    }
}
