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
import kotlin.math.roundToInt

/** Toca sons e vibrações, com volume e força próprios de cada contato. */
object Player {
    private const val TAG = "Player"
    private val main = Handler(Looper.getMainLooper())

    private var tocandoMsg: MediaPlayer? = null
    private var tocandoChamada: MediaPlayer? = null
    private var previa: MediaPlayer? = null
    private var chamadaAtiva: String? = null
    private var wake: PowerManager.WakeLock? = null
    private var appCtx: Context? = null
    private val pararChamadaRun = Runnable { pararChamada(null) }
    private val pararPreviaRun = Runnable { pararPrevia() }

    // ------------------------------------------------------------ volume

    /** Volume do alarme antes de o app mexer (para devolver depois). */
    private var volumeOriginal: Int? = null

    private fun usaAlarme(ctx: Context) = Repo.atual(ctx).tocarNoSilencioso

    /**
     * No modo "tocar mesmo no silencioso" o som sai pelo canal de alarme: aí o app ajusta o volume
     * desse canal para a porcentagem do contato (absoluto, não depende do volume do celular) e
     * devolve o volume anterior quando termina. Fora desse modo, a porcentagem é aplicada sobre o
     * volume de notificação/toque do celular.
     */
    private fun aplicarVolume(ctx: Context, mp: MediaPlayer, pct: Int) {
        val p = pct.coerceIn(0, 100)
        if (usaAlarme(ctx)) {
            runCatching {
                val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                if (volumeOriginal == null) volumeOriginal = am.getStreamVolume(AudioManager.STREAM_ALARM)
                val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                val alvo = if (p == 0) 0 else (max * p / 100f).roundToInt().coerceIn(1, max)
                am.setStreamVolume(AudioManager.STREAM_ALARM, alvo, 0)
            }
            mp.setVolume(if (p == 0) 0f else 1f, if (p == 0) 0f else 1f)
        } else {
            // curva suave: 50% soa como "metade" para o ouvido
            val v = (p / 100f).let { it * it }
            mp.setVolume(v, v)
        }
    }

    /** Devolve o volume do alarme quando nada mais está tocando. */
    private fun talvezRestaurarVolume(ctx: Context) {
        if (tocandoMsg != null || tocandoChamada != null || previa != null) return
        val orig = volumeOriginal ?: return
        volumeOriginal = null
        runCatching {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.setStreamVolume(AudioManager.STREAM_ALARM, orig, 0)
        }
    }

    // ------------------------------------------------------------ base

    private fun vibrator(ctx: Context): Vibrator =
        if (Build.VERSION.SDK_INT >= 31) {
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    private fun atributos(ctx: Context, chamada: Boolean): AudioAttributes {
        val uso = when {
            usaAlarme(ctx) -> AudioAttributes.USAGE_ALARM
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
        if (usaAlarme(ctx)) return true
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return am.ringerMode == AudioManager.RINGER_MODE_NORMAL
    }

    private fun criar(ctx: Context, somId: String?, chamada: Boolean, loop: Boolean, aoTerminar: (MediaPlayer) -> Unit): MediaPlayer? {
        val uri = Sons.uri(ctx, somId) ?: Sons.uri(ctx, if (chamada) Sons.PADRAO_CHAMADA else Sons.PADRAO_MENSAGEM)
        ?: return null
        return try {
            MediaPlayer().apply {
                setAudioAttributes(atributos(ctx, chamada))
                setDataSource(ctx, uri)
                isLooping = loop
                setOnCompletionListener { mp -> if (!loop) aoTerminar(mp) }
                prepare()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao abrir som $somId", e)
            if (somId != null && somId != Sons.PADRAO_MENSAGEM && somId != Sons.PADRAO_CHAMADA) {
                criar(ctx, null, chamada, loop, aoTerminar) // som apagado do celular: usa o padrão
            } else null
        }
    }

    /** Monta a vibração com a força escolhida (10 a 100%). */
    private fun efeito(v: Vibrator, id: String?, forcaPct: Int, repetir: Boolean): VibrationEffect {
        val p = Vibracoes.porId(id)
        val f = forcaPct.coerceIn(10, 100) / 100f
        val rep = if (repetir) 0 else -1
        return if (v.hasAmplitudeControl()) {
            val base = p.forcas ?: IntArray(p.tempos.size) { i -> if (i % 2 == 1) 255 else 0 }
            val amps = IntArray(base.size) { i -> if (base[i] == 0) 0 else (base[i] * f).roundToInt().coerceIn(1, 255) }
            VibrationEffect.createWaveform(p.tempos, amps, rep)
        } else {
            // Sem controle de força: imita com pulsos mais curtos (fraca) ou cheios (forte).
            val tempos = LongArray(p.tempos.size) { i ->
                val t = p.tempos[i]
                if (i % 2 == 1) (t * (0.35f + 0.65f * f)).toLong().coerceAtLeast(15)
                else if (i == 0) t else (t + p.tempos.getOrElse(i - 1) { 0L } * (1 - f) * 0.65f).toLong()
            }
            VibrationEffect.createWaveform(tempos, rep)
        }
    }

    private fun vibrar(ctx: Context, id: String?, forca: Int, repetir: Boolean, alarme: Boolean) {
        val v = vibrator(ctx)
        if (!v.hasVibrator()) return
        try {
            val e = efeito(v, id, forca, repetir)
            if (Build.VERSION.SDK_INT >= 33) {
                val uso = if (alarme) VibrationAttributes.USAGE_ALARM
                else if (repetir) VibrationAttributes.USAGE_RINGTONE else VibrationAttributes.USAGE_NOTIFICATION
                v.vibrate(e, VibrationAttributes.createForUsage(uso))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(e, atributos(ctx, repetir))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao vibrar", e)
        }
    }

    // ------------------------------------------------------------ mensagens

    fun mensagem(ctx: Context, r: Regra) {
        val c = ctx.applicationContext
        main.post {
            if (r.modo.temSom && podeTocarSom(c) && r.volume > 0) {
                tocandoMsg?.runCatching { stop(); release() }
                tocandoMsg = null
                tocandoMsg = criar(c, r.som, chamada = false, loop = false) { mp ->
                    mp.release()
                    if (tocandoMsg === mp) tocandoMsg = null
                    talvezRestaurarVolume(c)
                }?.also { aplicarVolume(c, it, r.volume); it.start() }
            }
            if (r.modo.temVibracao) vibrar(c, r.vibracao, r.forca, repetir = false, alarme = usaAlarme(c))
        }
    }

    // ------------------------------------------------------------ chamadas

    /** Começa a tocar uma chamada até [pararChamada] (ou 60 s). */
    fun chamada(ctx: Context, chave: String, r: Regra) {
        val c = ctx.applicationContext
        appCtx = c
        main.post {
            if (chamadaAtiva == chave) return@post
            pararChamadaAgora(c)
            chamadaAtiva = chave
            if (r.modo.temSom && podeTocarSom(c) && r.volume > 0) {
                tocandoChamada = criar(c, r.som, chamada = true, loop = true) { }?.also {
                    aplicarVolume(c, it, r.volume); it.start()
                }
            }
            if (r.modo.temVibracao) vibrar(c, r.vibracao, r.forca, repetir = true, alarme = usaAlarme(c))
            runCatching {
                val pm = c.getSystemService(Context.POWER_SERVICE) as PowerManager
                wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sonsporcontato:chamada").apply { acquire(65_000) }
            }
            main.removeCallbacks(pararChamadaRun)
            main.postDelayed(pararChamadaRun, 60_000)
        }
    }

    /** Para a chamada. Se [chave] vier, só para se for a mesma chamada. */
    fun pararChamada(chave: String?) {
        main.post {
            if (chave != null && chave != chamadaAtiva) return@post
            appCtx?.let { pararChamadaAgora(it) }
        }
    }

    private fun pararChamadaAgora(ctx: Context) {
        main.removeCallbacks(pararChamadaRun)
        tocandoChamada?.runCatching { stop(); release() }
        tocandoChamada = null
        if (chamadaAtiva != null) runCatching { vibrator(ctx).cancel() }
        chamadaAtiva = null
        wake?.runCatching { if (isHeld) release() }
        wake = null
        talvezRestaurarVolume(ctx)
    }

    // ------------------------------------------------------------ pré-visualização no app

    fun previa(ctx: Context, somId: String?, chamada: Boolean, volume: Int = 80) {
        val c = ctx.applicationContext
        appCtx = c
        pararPrevia()
        if (volume <= 0) return
        previa = criar(c, somId, chamada, loop = false) { mp ->
            mp.release()
            if (previa === mp) previa = null
            talvezRestaurarVolume(c)
        }?.also { aplicarVolume(c, it, volume); it.start() }
        main.postDelayed(pararPreviaRun, 6_000)
    }

    /**
     * Teste de vibração na tela do app. Usa a categoria "alarme" para vibrar mesmo com o
     * celular no silencioso (no silencioso o Android corta a vibração de notificação).
     */
    fun previaVibracao(ctx: Context, id: String, forca: Int = 100) {
        runCatching { vibrator(ctx).cancel() }
        main.postDelayed({ vibrar(ctx, id, forca, repetir = false, alarme = true) }, 60)
    }

    fun previaRegra(ctx: Context, r: Regra, chamada: Boolean) {
        if (r.modo.temSom) previa(ctx, r.som, chamada, r.volume)
        if (r.modo.temVibracao) previaVibracao(ctx, r.vibracao, r.forca)
    }

    fun pararPrevia() {
        main.removeCallbacks(pararPreviaRun)
        previa?.runCatching { stop(); release() }
        previa = null
        appCtx?.let { talvezRestaurarVolume(it) }
    }
}
