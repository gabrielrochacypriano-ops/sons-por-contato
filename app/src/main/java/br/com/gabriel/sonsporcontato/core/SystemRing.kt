package br.com.gabriel.sonsporcontato.core

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings

/**
 * Deixa o toque padrão do telefone mudo (para "todos os outros" ficarem em silêncio)
 * e guarda o anterior para poder voltar.
 */
object SystemRing {
    private const val PREFS = "system_ring"

    fun podeAlterar(ctx: Context) = Settings.System.canWrite(ctx)

    fun pedirPermissao(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun estaMudo(ctx: Context): Boolean =
        RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_RINGTONE) == null

    fun silenciar(ctx: Context): Boolean = runCatching {
        val atual = RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_RINGTONE)
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (atual != null) p.edit().putString("anterior", atual.toString()).apply()
        RingtoneManager.setActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_RINGTONE, null)
        // tenta desligar o "vibrar ao tocar" (alguns celulares não deixam)
        runCatching {
            p.edit().putInt("vibrar", Settings.System.getInt(ctx.contentResolver, "vibrate_when_ringing", 0)).apply()
            Settings.System.putInt(ctx.contentResolver, "vibrate_when_ringing", 0)
        }
        true
    }.getOrDefault(false)

    fun restaurar(ctx: Context): Boolean = runCatching {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val anterior = p.getString("anterior", null)?.let(Uri::parse)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        RingtoneManager.setActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_RINGTONE, anterior)
        runCatching { Settings.System.putInt(ctx.contentResolver, "vibrate_when_ringing", p.getInt("vibrar", 1)) }
        true
    }.getOrDefault(false)
}
