package br.com.gabriel.sonsporcontato.core

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.CallScreeningService.CallResponse
import android.util.Log
import br.com.gabriel.sonsporcontato.data.Repo

/**
 * Filtro de ligações do Android. Silencia o toque do sistema em cada ligação
 * (o som certo de cada contato é tocado pelo próprio app) e, se você quiser,
 * recusa números que não estão na agenda.
 */
class Triagem : CallScreeningService() {
    override fun onScreenCall(details: Call.Details) {
        val resp = CallResponse.Builder()
        try {
            val entrada = Build.VERSION.SDK_INT < 29 || details.callDirection == Call.Details.DIRECTION_INCOMING
            val cfg = Repo.atual(this)
            if (entrada && cfg.ativo) {
                val numero = details.handle?.schemeSpecificPart.orEmpty()
                val nomeAgenda = if (numero.isNotBlank()) Matcher.nomeNaAgenda(this, numero) else null
                val contato = Matcher.encontrar(cfg, listOfNotNull(nomeAgenda), listOf(numero).filter { it.isNotBlank() })
                if (contato == null && nomeAgenda == null && cfg.recusarForaDaAgenda) {
                    // bloqueio total: não toca, não aparece na tela e não gera aviso de chamada perdida
                    // (fica só no registro de chamadas, para você poder conferir se quiser)
                    resp.setDisallowCall(true).setRejectCall(true).setSkipCallLog(false).setSkipNotification(true)
                } else if (Build.VERSION.SDK_INT >= 29) {
                    resp.setSilenceCall(true)
                    // Ninguém da lista e número fora da agenda: o CallReceiver toca o padrão (se não for silêncio).
                }
            }
        } catch (e: Exception) {
            Log.e("Triagem", "erro", e)
        }
        respondToCall(details, resp.build())
    }
}
