package br.com.gabriel.sonsporcontato.core

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Parcelable
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import br.com.gabriel.sonsporcontato.data.Canal
import br.com.gabriel.sonsporcontato.data.Modo
import br.com.gabriel.sonsporcontato.data.Repo

/**
 * Lê as notificações (silenciosas) do WhatsApp e do app de SMS e decide,
 * contato por contato, se toca som, vibra, mostra pop-up ou fica quieto.
 */
class NotificationWatcher : NotificationListenerService() {

    companion object {
        private const val TAG = "Watcher"
        val WHATSAPP = setOf("com.whatsapp", "com.whatsapp.w4b")
        val SMS = setOf(
            "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms",
            "com.android.messaging", "com.motorola.messaging", "com.oneplus.mms", "com.miui.mms",
            "com.sonyericsson.conversations", "com.asus.message",
        )

        /** Última mensagem já tratada por conversa (para não tocar de novo quando a notificação é atualizada). */
        private val vistos = HashMap<String, Long>()
        /** chave da notificação original -> conversa */
        private val chaveParaConversa = HashMap<String, String>()
        private val ultimoAlerta = HashMap<String, Long>()

        fun ativo(ctx: Context): Boolean {
            val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(ctx, NotificationWatcher::class.java)
            return flat.split(":").any { ComponentName.unflattenFromString(it) == me }
        }
    }

    override fun onListenerConnected() {
        Repo.init(applicationContext)
        Notifier.criarCanais(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            tratar(sbn)
        } catch (e: Exception) {
            Log.e(TAG, "erro tratando notificação", e)
        }
    }

    private fun tratar(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg == packageName) return
        val ehWhats = pkg in WHATSAPP
        val ehSms = pkg in SMS
        if (!ehWhats && !ehSms) return

        val cfg = Repo.atual(this)
        if (!cfg.ativo) return

        val n = sbn.notification
        val ex = n.extras ?: Bundle()
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) {
            // resumo "WhatsApp: 5 mensagens de 3 conversas" — some junto se estamos apagando
            agendarLimpeza()
            return
        }

        val canalApp = n.channelId?.lowercase() ?: ""
        val ehChamada = ehWhats && (n.category == Notification.CATEGORY_CALL ||
            canalApp.contains("voip") || canalApp.contains("call"))
        val emLigacao = ex.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)

        if (ehChamada) {
            tratarChamada(sbn, n, ex, emLigacao)
            return
        }
        // notificações contínuas (backup, WhatsApp Web, "verificando mensagens") não interessam
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return

        val canal = if (ehWhats) Canal.MENSAGEM_WHATSAPP else Canal.SMS
        val msgs = mensagens(ex)
        val titulo = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val conversa = ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
        val textoSimples = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""

        val nomes = nomesDaNotificacao(titulo, conversa, msgs)
        val contato = Matcher.encontrar(cfg, nomes)
        val regra = Matcher.regra(cfg, contato, canal)
        val nossoPopup = regra.popup && (contato != null || regra.modo != Modo.SILENCIO)

        // 1º some com a original (antes de qualquer outra coisa, para não duplicar)
        val apagarOriginal = (nossoPopup && cfg.substituirOriginal) || (contato == null && cfg.apagarDosOutros)
        if (apagarOriginal) {
            cancelNotification(sbn.key)
            agendarLimpeza()
        }

        // É mensagem nova ou só a mesma notificação sendo atualizada / repostada?
        // A conversa é identificada pelo nome (o WhatsApp às vezes troca a chave da notificação).
        val conversaId = pkg + "|" + Matcher.normalizar(conversa ?: titulo)
        val ultimaHora = msgs.maxOfOrNull { it.hora } ?: n.`when`
        val anterior = vistos[conversaId]
        val novas = if (msgs.isNotEmpty()) msgs.filter { it.hora > (anterior ?: 0L) } else emptyList()
        val ehNova = anterior == null || ultimaHora > anterior
        vistos[conversaId] = maxOf(ultimaHora, anterior ?: 0L)
        chaveParaConversa[sbn.key] = conversaId
        if (vistos.size > 500) vistos.keys.take(200).forEach { vistos.remove(it) }
        if (!ehNova) return

        // anti-duplicado: a mesma conversa não toca duas vezes em menos de 1,5 s
        val agora = System.currentTimeMillis()
        if (agora - (ultimoAlerta[conversaId] ?: 0L) < 1500) return
        ultimoAlerta[conversaId] = agora

        if (regra.modo != Modo.SILENCIO) Player.mensagem(this, regra)
        if (nossoPopup) mostrarPopup(conversaId, n, titulo, conversa, novas, msgs, textoSimples, ehWhats)
    }

    private fun nomesDaNotificacao(titulo: String, conversa: String?, msgs: List<Msg>): Set<String> {
        val nomes = mutableSetOf<String>()
        nomes += titulo
        conversa?.let { nomes += it }
        msgs.takeLast(3).forEach { m -> m.remetente?.let { nomes += it } }
        // "Grupo: Fulano" ou "Fulano @ Grupo"
        Regex("^(.+?):\\s(.+)$").find(titulo)?.let { nomes += it.groupValues[1]; nomes += it.groupValues[2] }
        Regex("^(.+?) @ (.+)$").find(titulo)?.let { nomes += it.groupValues[1]; nomes += it.groupValues[2] }
        return nomes
    }

    // ---- limpeza de duplicadas ----
    private val handler = Handler(Looper.getMainLooper())
    private val limpar = Runnable { limparDuplicadas() }

    private fun agendarLimpeza() {
        handler.removeCallbacks(limpar)
        handler.postDelayed(limpar, 400)
        handler.postDelayed({ limparDuplicadas() }, 2000)
    }

    /**
     * O WhatsApp às vezes reposta a notificação logo depois que a tiramos, ou deixa o
     * "resumo" do grupo de notificações na barra. Aqui varremos a barra e tiramos o que sobrou.
     */
    private fun limparDuplicadas() {
        val cfg = Repo.atual(this)
        if (!cfg.ativo) return
        val ativas = runCatching { activeNotifications }.getOrNull() ?: return
        val restantes = mutableListOf<StatusBarNotification>()
        for (sbn in ativas) {
            val pkg = sbn.packageName
            if (pkg !in WHATSAPP && pkg !in SMS) continue
            val n = sbn.notification
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) continue
            if (n.flags and Notification.FLAG_ONGOING_EVENT != 0 || n.category == Notification.CATEGORY_CALL) {
                restantes += sbn; continue
            }
            val ex = n.extras ?: Bundle()
            val titulo = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            val conversa = ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
            val contato = Matcher.encontrar(cfg, nomesDaNotificacao(titulo, conversa, mensagens(ex)))
            val canal = if (pkg in WHATSAPP) Canal.MENSAGEM_WHATSAPP else Canal.SMS
            val regra = Matcher.regra(cfg, contato, canal)
            val nossoPopup = regra.popup && (contato != null || regra.modo != Modo.SILENCIO)
            if ((nossoPopup && cfg.substituirOriginal) || (contato == null && cfg.apagarDosOutros)) {
                cancelNotification(sbn.key)
            } else {
                restantes += sbn
            }
        }
        // resumo do WhatsApp sem nenhuma conversa embaixo: tira também
        for (sbn in ativas) {
            if (sbn.packageName !in WHATSAPP && sbn.packageName !in SMS) continue
            if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0) continue
            val temFilho = restantes.any { it.packageName == sbn.packageName && it.groupKey == sbn.groupKey }
            if (!temFilho) cancelNotification(sbn.key)
        }
    }

    private fun mostrarPopup(
        conversaId: String, n: Notification, titulo: String, conversa: String?,
        novas: List<Msg>, msgs: List<Msg>, textoSimples: String, ehWhats: Boolean,
    ) {
        val lista = novas.ifEmpty { msgs.takeLast(1) }
        val grupo = conversa != null
        val texto = if (lista.isEmpty()) textoSimples else lista.takeLast(4).joinToString("\n") { m ->
            if (grupo && m.remetente != null) "${m.remetente}: ${m.texto}" else m.texto
        }
        val icone = runCatching { n.getLargeIcon() }.getOrNull()
        Notifier.popup(
            this, conversaId.hashCode(), conversa ?: titulo, texto,
            n.contentIntent, n.actions, icone, if (ehWhats) "WhatsApp" else "SMS",
            temporario = !Repo.atual(this).substituirOriginal,
        )
    }

    private fun tratarChamada(sbn: StatusBarNotification, n: Notification, ex: Bundle, emLigacao: Boolean) {
        if (emLigacao) {
            // atendeu: para de tocar
            Player.pararChamada(sbn.key)
            Notifier.cancelar(this, 7001)
            return
        }
        val cfg = Repo.atual(this)
        val titulo = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val contato = Matcher.encontrar(cfg, listOf(titulo))
        val regra = Matcher.regra(cfg, contato, Canal.LIGACAO_WHATSAPP)
        if (regra.modo == Modo.SILENCIO) return
        Player.chamada(this, sbn.key, regra)
        Notifier.chamada(this, 7001, contato?.nome ?: titulo, "WhatsApp")
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap?, reason: Int) {
        try {
            val pkg = sbn.packageName
            if (pkg !in WHATSAPP && pkg !in SMS) return
            if (pkg in WHATSAPP) {
                Player.pararChamada(sbn.key)
                if (sbn.notification.category == Notification.CATEGORY_CALL) Notifier.cancelar(this, 7001)
            }
            // O app tirou a notificação (conversa lida): tira o nosso pop-up também.
            if (reason != REASON_LISTENER_CANCEL) {
                chaveParaConversa.remove(sbn.key)?.let { conv ->
                    Notifier.cancelar(this, conv.hashCode())
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "erro na remoção", e)
        }
    }

    private data class Msg(val texto: String, val hora: Long, val remetente: String?)

    @Suppress("DEPRECATION")
    private fun mensagens(ex: Bundle): List<Msg> {
        val arr: Array<Parcelable>? = runCatching { ex.getParcelableArray(Notification.EXTRA_MESSAGES) }.getOrNull()
        if (arr.isNullOrEmpty()) return emptyList()
        return arr.mapNotNull { p ->
            val b = p as? Bundle ?: return@mapNotNull null
            val texto = b.getCharSequence("text")?.toString() ?: return@mapNotNull null
            val hora = b.getLong("time", 0L)
            val pessoa = if (android.os.Build.VERSION.SDK_INT >= 28) {
                runCatching { b.getParcelable<android.app.Person>("sender_person")?.name?.toString() }.getOrNull()
            } else null
            val remetente = pessoa ?: b.getCharSequence("sender")?.toString()
            Msg(texto, hora, remetente)
        }
    }
}
