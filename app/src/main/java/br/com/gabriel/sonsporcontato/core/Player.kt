package br.com.gabriel.sonsporcontato.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import br.com.gabriel.sonsporcontato.data.Regra
import br.com.gabriel.sonsporcontato.data.Repo
import br.com.gabriel.sonsporcontato.data.Sons
import br.com.gabriel.sonsporcontato.data.Vibracoes

/** Toca sons e vibrações. Uma chamada por vez; mensagens podem tocar por cima. */
object Player {
    private const val TAG = "Player"
    private val main = Handler(Looper.getMainLooper())

    private var tocandoMsg: MediaPlayer? = null
    private var tocandoChamada: MediaPlayer? = null
    private var chamadaAtiva: String? = null
    private var wake: PowerManager.WakeLock? = null
    private val pararChamada = Runnable { pararChamada(null) }

    private fun vibrator(ctx: Context): Vibrator =
        if (Build.VERSION.SDK_INT >= 31) {
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    private fun atributos(ctx: Context, chamada: Boolean): AudioAttributes {
        val noSilencioso = Repo.atual(ctx).tocarNoSilencioso
        val uso = when {
            noSilencioso -> AudioAttributes.USAGE_ALARM
            chamada -> AudioAttributes.USAGE_NOTIFICATION_RINGTONE
            else -> AudioAttributes.USAGE_NOTIFICATION
        }
        return AudioAttributes.Builder()
            .setUsage(uso)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }

    /** Se não for para furar o silencioso, respeita o modo silencioso / vibrar do celular. */
    private fun podeTocarSom(ctx: Context): Boolean {
        if (Repo.atual(ctx).tocarNoSilencioso) return true
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return am.ringerMode == AudioManager.RINGER_MODE_NORMAL
    }

    private fun criar(ctx: Context, somId: String?, chamada: Boolean, loop: Boolean): MediaPlayer? {
        val uri = Sons.uri(ctx, somId) ?: Sons.uri(ctx, if (chamada) Sons.PADRAO_CHAMADA else Sons.PADRAO_MENSAGEM)
        ?: return null
        return try {
            MediaPlayer().apply {
                setAudioAttributes(atributos(ctx, chamada))
                setDataSource(ctx, uri)
                isLooping = loop
                setOnCompletionListener { if (!loop) it.release().also { if (tocandoMsg === this) tocandoMsg = null } }
                prepare()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao abrir som $somId", e)
            if (somId != null && somId != Sons.PADRAO_MENSAGEM && somId != Sons.PADRAO_CHAMADA) {
                criar(ctx, null, chamada, loop) // som apagado do celular: usa o padrão
            } else null
        }
    }

    private fun vibrar(ctx: Context, id: String?, repetir: Boolean, alarme: Boolean) {
        val v = vibrator(ctx)
        if (!v.hasVibrator()) return
        val p = Vibracoes.porId(id)
        val rep = if (repetir) 0 else -1
        val efeito = if (p.forcas != null && v.hasAmplitudeControl()) {
            VibrationEffect.createWaveform(p.tempos, p.forcas, rep)
        } else {
            VibrationEffect.createWaveform(p.tempos, rep)
        }
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                val uso = if (alarme) VibrationAttributes.USAGE_ALARM
                else if (repetir) VibrationAttributes.USAGE_RINGTONE else VibrationAttributes.USAGE_NOTIFICATION
                v.vibrate(efeito, VibrationAttributes.createForUsage(uso))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(efeito, atributos(ctx, repetir))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao vibrar", e)
        }
    }

    /** Mensagem chegou. */
    fun mensagem(ctx: Context, r: Regra) {
        main.post {
            if (r.modo.temSom && podeTocarSom(ctx)) {
                tocandoMsg?.runCatching { stop(); release() }
                tocandoMsg = criar(ctx, r.som, chamada = false, loop = false)?.also { it.start() }
            }
            if (r.modo.temVibracao) vibrar(ctx, r.vibracao, repetir = false, alarme = Repo.atual(ctx).tocarNoSilencioso)
        }
    }

    /** Começa a tocar uma chamada até [pararChamada] (ou 60 s). */
    fun chamada(ctx: Context, chave: String, r: Regra) {
        main.post {
            if (chamadaAtiva == chave) return@post
            pararChamadaAgora(ctx)
            chamadaAtiva = chave
            if (r.modo.temSom && podeTocarSom(ctx)) {
                tocandoChamada = criar(ctx, r.som, chamada = true, loop = true)?.also { it.start() }
            }
            if (r.modo.temVibracao) {
                val vib = if (r.vibracao.startsWith("chamada")) r.vibracao else r.vibracao
                vibrar(ctx, vib, repetir = true, alarme = Repo.atual(ctx).tocarNoSilencioso)
            }
            runCatching {
                val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
                wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sonsporcontato:chamada").apply { acquire(65_000) }
            }
            main.removeCallbacks(pararChamada)
            main.postDelayed(pararChamada, 60_000)
            appCtx = ctx.applicationContext
        }
    }

    private var appCtx: Context? = null

    /** Para a chamada. Se [chave] vier, só para se for a mesma chamada. */
    fun pararChamada(chave: String?) {
        main.post {
            if (chave != null && chave != chamadaAtiva) return@post
            appCtx?.let { pararChamadaAgora(it) }
        }
    }

    private fun pararChamadaAgora(ctx: Context) {
        main.removeCallbacks(pararChamada)
        tocandoChamada?.runCatching { stop(); release() }
        tocandoChamada = null
        if (chamadaAtiva != null) runCatching { vibrator(ctx).cancel() }
        chamadaAtiva = null
        wake?.runCatching { if (isHeld) release() }
        wake = null
    }

    // ---- pré-visualização no app ----
    private var previa: MediaPlayer? = null
    private val pararPrevia = Runnable { pararPrevia() }

    fun previa(ctx: Context, somId: String?, chamada: Boolean) {
        pararPrevia()
        previa = criar(ctx, somId, chamada, loop = false)?.also { it.start() }
        main.postDelayed(pararPrevia, 6_000)
    }

    fun previaVibracao(ctx: Context, id: String) {
        vibrar(ctx, id, repetir = false, alarme = false)
    }

    fun previaRegra(ctx: Context, r: Regra, chamada: Boolean) {
        if (r.modo.temSom) previa(ctx, r.som, chamada)
        if (r.modo.temVibracao) previaVibracao(ctx, r.vibracao)
    }

    fun pararPrevia() {
        main.removeCallbacks(pararPrevia)
        previa?.runCatching { stop(); release() }
        previa = null
    }
}
