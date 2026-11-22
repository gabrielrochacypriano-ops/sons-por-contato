package br.com.gabriel.sonsporcontato.core

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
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
        /** Notificações que nós substituímos: chave original -> id do nosso pop-up. */
        private val substituidas = HashMap<String, Int>()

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
            if (cfg.apagarDosOutros && ehWhats) cancelNotification(sbn.key)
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

        // É mensagem nova ou só atualização?
        val ultimaHora = msgs.maxOfOrNull { it.hora } ?: n.`when`
        val anterior = vistos[sbn.key]
        val novas = if (msgs.isNotEmpty()) msgs.filter { it.hora > (anterior ?: 0L) } else emptyList()
        val ehNova = anterior == null || ultimaHora > anterior
        vistos[sbn.key] = maxOf(ultimaHora, anterior ?: 0L)
        if (vistos.size > 500) vistos.keys.take(200).forEach { vistos.remove(it) }

        val nomes = mutableSetOf<String>()
        nomes += titulo
        conversa?.let { nomes += it }
        (if (novas.isNotEmpty()) novas else msgs.takeLast(1)).forEach { m -> m.remetente?.let { nomes += it } }
        // "Grupo: Fulano" ou "Fulano @ Grupo"
        Regex("^(.+?):\\s(.+)$").find(titulo)?.let { nomes += it.groupValues[1]; nomes += it.groupValues[2] }
        Regex("^(.+?) @ (.+)$").find(titulo)?.let { nomes += it.groupValues[1]; nomes += it.groupValues[2] }

        val contato = Matcher.encontrar(cfg, nomes)
        val regra = Matcher.regra(cfg, contato, canal)

        if (contato == null) {
            if (ehNova && regra.modo != Modo.SILENCIO) Player.mensagem(this, regra)
            if (ehNova && regra.popup && regra.modo != Modo.SILENCIO) {
                mostrarPopup(sbn, n, titulo, conversa, novas, msgs, textoSimples, ehWhats)
            }
            if (cfg.apagarDosOutros) cancelNotification(sbn.key)
            return
        }

        // contato escolhido
        if (ehNova) {
            if (regra.modo != Modo.SILENCIO) Player.mensagem(this, regra)
            if (regra.popup) mostrarPopup(sbn, n, titulo, conversa, novas, msgs, textoSimples, ehWhats)
        }
        if (regra.popup && cfg.substituirOriginal) {
            substituidas[sbn.key] = sbn.key.hashCode()
            cancelNotification(sbn.key)
        }
    }

    private fun mostrarPopup(
        sbn: StatusBarNotification, n: Notification, titulo: String, conversa: String?,
        novas: List<Msg>, msgs: List<Msg>, textoSimples: String, ehWhats: Boolean,
    ) {
        val lista = novas.ifEmpty { msgs.takeLast(1) }
        val grupo = conversa != null
        val texto = if (lista.isEmpty()) textoSimples else lista.takeLast(4).joinToString("\n") { m ->
            if (grupo && m.remetente != null) "${m.remetente}: ${m.texto}" else m.texto
        }
        val icone = runCatching { n.getLargeIcon() }.getOrNull()
        Notifier.popup(
            this, sbn.key.hashCode(), conversa ?: titulo, texto,
            n.contentIntent, n.actions, icone, if (ehWhats) "WhatsApp" else "SMS",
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
                substituidas.remove(sbn.key)
                Notifier.cancelar(this, sbn.key.hashCode())
                vistos.remove(sbn.key)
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
