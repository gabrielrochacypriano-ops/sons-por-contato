package br.com.gabriel.sonsporcontato.core

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Procura versão nova no GitHub, baixa e abre a instalação. */
object Atualizador {
    private const val API = "https://api.github.com/repos/gabrielrochacypriano-ops/sons-por-contato/releases/latest"
    private const val PREFS = "atualizador"

    data class Versao(val numero: Int, val nome: String, val url: String, val novidades: String)

    fun versaoAtual(ctx: Context): Int = runCatching {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
    }.getOrDefault(0)

    fun nomeVersaoAtual(ctx: Context): String = runCatching {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
    }.getOrDefault("")

    /** Só consulta automaticamente a cada 6 horas (o botão manual ignora isso). */
    fun deveVerificarSozinho(ctx: Context): Boolean {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return System.currentTimeMillis() - p.getLong("ultima", 0L) > 6 * 3600_000L
    }

    /** Retorna a versão nova, ou null se já está na mais recente. Lança exceção se não conseguir consultar. */
    suspend fun verificar(ctx: Context): Versao? = withContext(Dispatchers.IO) {
        val con = (URL(API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Clave-Android")
        }
        try {
            if (con.responseCode != 200) error("GitHub respondeu ${con.responseCode}")
            val json = JSONObject(con.inputStream.bufferedReader().readText())
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong("ultima", System.currentTimeMillis()).apply()
            val tag = json.optString("tag_name") // ex.: v1.0.7
            val numero = tag.substringAfterLast('.').toIntOrNull() ?: return@withContext null
            val assets = json.optJSONArray("assets")
            var url: String? = null
            if (assets != null) for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) url = a.optString("browser_download_url")
            }
            val novidades = json.optString("body").lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() && !it.startsWith("Baixe") && !it.startsWith("Co-Authored") } ?: ""
            if (url == null || numero <= versaoAtual(ctx)) null
            else Versao(numero, tag.removePrefix("v"), url, novidades)
        } finally {
            con.disconnect()
        }
    }

    /** O Android precisa autorizar o Clave a instalar apps (só na primeira vez). */
    fun podeInstalar(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun pedirPermissaoInstalar(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Baixa o APK (informando o progresso de 0 a 1) e abre a tela de instalação do Android. */
    suspend fun baixarEInstalar(ctx: Context, v: Versao, progresso: (Float) -> Unit) {
        val arquivo = File(ctx.cacheDir, "Clave-atualizacao.apk")
        withContext(Dispatchers.IO) {
            var endereco = v.url
            var con: HttpURLConnection
            var redirecionamentos = 0
            while (true) {
                con = (URL(endereco).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "Clave-Android")
                }
                val code = con.responseCode
                if (code in 300..399 && redirecionamentos < 5) {
                    endereco = con.getHeaderField("Location") ?: error("Redirecionamento sem destino")
                    con.disconnect()
                    redirecionamentos++
                    continue
                }
                if (code != 200) error("Download falhou ($code)")
                break
            }
            val total = con.contentLengthLong.takeIf { it > 0 } ?: -1L
            con.inputStream.use { input ->
                arquivo.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var lido = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        lido += n
                        if (total > 0) withContext(Dispatchers.Main) { progresso(lido.toFloat() / total) }
                    }
                }
            }
            con.disconnect()
            instalar(ctx, arquivo)
        }
    }

    private fun instalar(ctx: Context, arquivo: File) {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(ctx.packageName)
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("clave.apk", 0, arquivo.length()).use { out ->
                arquivo.inputStream().use { it.copyTo(out) }
                s.fsync(out)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val intent = Intent(ctx, InstalacaoReceiver::class.java)
            val pending = PendingIntent.getBroadcast(ctx, id, intent, flags)
            s.commit(pending.intentSender)
        }
    }
}

/** Recebe o resultado da instalação. Se o Android pedir confirmação, abre a tela dele. */
class InstalacaoReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirmar = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                confirmar.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { ctx.startActivity(confirmar) }
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> Log.w("Atualizador", "Instalação: " + intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
        }
    }
}
