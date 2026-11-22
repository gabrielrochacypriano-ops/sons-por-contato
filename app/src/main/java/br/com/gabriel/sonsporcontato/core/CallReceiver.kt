package br.com.gabriel.sonsporcontato.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import br.com.gabriel.sonsporcontato.data.Canal
import br.com.gabriel.sonsporcontato.data.Modo
import br.com.gabriel.sonsporcontato.data.Repo

/** Ligações normais do telefone: descobre quem liga e toca o som/vibração daquele contato. */
class CallReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val estado = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
        when (estado) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                @Suppress("DEPRECATION")
                val numero = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER) ?: return
                val cfg = Repo.atual(ctx)
                if (!cfg.ativo) return
                val nomeAgenda = Matcher.nomeNaAgenda(ctx, numero)
                val contato = Matcher.encontrar(cfg, listOfNotNull(nomeAgenda), listOf(numero))
                val regra = Matcher.regra(cfg, contato, Canal.LIGACAO_TELEFONE)
                if (regra.modo == Modo.SILENCIO) return
                Player.chamada(ctx.applicationContext, "tel", regra)
                Notifier.chamada(ctx, 7002, contato?.nome ?: nomeAgenda ?: numero, "Ligação")
            }
            TelephonyManager.EXTRA_STATE_OFFHOOK, TelephonyManager.EXTRA_STATE_IDLE -> {
                Player.pararChamada("tel")
                Notifier.cancelar(ctx, 7002)
            }
        }
    }
}
