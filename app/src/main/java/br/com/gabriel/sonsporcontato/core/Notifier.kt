package br.com.gabriel.sonsporcontato.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import br.com.gabriel.sonsporcontato.MainActivity
import br.com.gabriel.sonsporcontato.R

/**
 * Nossas notificações são sempre "mudas": o som e a vibração quem toca é o [Player],
 * assim cada contato pode ter o seu.
 */
object Notifier {
    const val CANAL_POPUP = "popup"
    const val CANAL_CHAMADA = "chamada"

    fun criarCanais(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val popup = NotificationChannel(CANAL_POPUP, "Avisos dos contatos escolhidos", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Pop-up das mensagens dos contatos que você escolheu. O som é definido no app."
            setSound(null, null)
            enableVibration(false)
            vibrationPattern = longArrayOf(0)
            setShowBadge(true)
        }
        val chamada = NotificationChannel(CANAL_CHAMADA, "Chamadas dos contatos escolhidos", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Aviso enquanto toca uma ligação de contato escolhido."
            setSound(null, null)
            enableVibration(false)
            vibrationPattern = longArrayOf(0)
        }
        nm.createNotificationChannel(popup)
        nm.createNotificationChannel(chamada)
    }

    /** Mostra o pop-up de uma mensagem, abrindo a conversa original ao tocar. */
    fun popup(
        ctx: Context,
        id: Int,
        titulo: String,
        texto: String,
        abrir: PendingIntent?,
        acoes: Array<Notification.Action>?,
        icone: Icon?,
        app: String,
        /** Some sozinho depois de alguns segundos (a notificação do próprio app continua na barra). */
        temporario: Boolean,
    ) {
        criarCanais(ctx)
        val b = Notification.Builder(ctx, CANAL_POPUP)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(Notification.BigTextStyle().bigText(texto))
            .setSubText(app)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setContentIntent(abrir ?: abrirApp(ctx))
            .setOnlyAlertOnce(false)
        if (temporario) b.setTimeoutAfter(8_000)
        icone?.let { b.setLargeIcon(it) }
        acoes?.forEach { runCatching { b.addAction(it) } }
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_DEFERRED)
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(id, b.build()) }
    }

    fun chamada(ctx: Context, id: Int, nome: String, app: String) {
        criarCanais(ctx)
        val parar = PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, StopReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(ctx, CANAL_CHAMADA)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("$nome está ligando")
            .setContentText(app)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Parar som", parar).build())
            .setDeleteIntent(parar)
            .build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(id, n) }
    }

    fun cancelar(ctx: Context, id: Int) {
        runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(id) }
    }

    private fun abrirApp(ctx: Context) = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )
}
