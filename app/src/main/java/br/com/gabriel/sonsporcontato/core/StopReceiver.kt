package br.com.gabriel.sonsporcontato.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Botão "Parar som" da notificação de chamada. */
class StopReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Player.pararChamada(null)
        Notifier.cancelar(ctx, 7001)
        Notifier.cancelar(ctx, 7002)
    }
}
