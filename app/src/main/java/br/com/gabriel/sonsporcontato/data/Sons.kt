package br.com.gabriel.sonsporcontato.data

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri

enum class Origem { APP, CELULAR, MEUS }

data class Som(val id: String, val nome: String, val origem: Origem, val grupo: String)

/**
 * Catálogo de sons. O id é:
 *  - "raw:<nome>" para os sons que vêm no app
 *  - uma URI (content://...) para sons do celular ou personalizados
 */
object Sons {
    const val PADRAO_MENSAGEM = "raw:n_sininho"
    const val PADRAO_CHAMADA = "raw:r_classico"

    private val doApp = listOf(
        "n_sininho" to "Sininho", "n_gota" to "Gota", "n_pop" to "Pop", "n_bolhas" to "Bolhas",
        "n_cristal" to "Cristal", "n_marimba" to "Marimba", "n_harpa" to "Harpa", "n_moeda" to "Moeda (retrô)",
        "n_pulo_8bit" to "Pulo 8-bit", "n_duplo_bip" to "Bip duplo", "n_campainha" to "Campainha",
        "n_sino_de_vento" to "Sino de vento", "n_xilofone" to "Xilofone", "n_assobio" to "Assobio",
        "n_digital" to "Digital", "n_alerta_suave" to "Alerta suave", "n_toc_toc" to "Toc toc",
        "n_piano_subindo" to "Piano subindo", "n_brilho" to "Brilho", "n_zen" to "Zen (tigela)",
        "n_laser" to "Laser", "n_radar" to "Radar", "n_acorde_feliz" to "Acorde feliz",
        "n_ding_dong" to "Ding-dong", "n_recado" to "Recado", "n_uau" to "Uau",
    ).map { (raw, nome) -> Som("raw:$raw", nome, Origem.APP, "Notificação") } + listOf(
        "r_classico" to "Clássico", "r_telefone_antigo" to "Telefone antigo", "r_marimba_alegre" to "Marimba alegre",
        "r_digital_retro" to "Digital retrô", "r_sinos" to "Sinos", "r_arpejo" to "Arpejo",
        "r_despertador" to "Despertador", "r_pulsar" to "Pulsar", "r_elegante" to "Elegante",
        "r_galope" to "Galope", "r_brilhante" to "Brilhante", "r_suave" to "Suave",
    ).map { (raw, nome) -> Som("raw:$raw", nome, Origem.APP, "Toque de chamada") }

    fun doApp(): List<Som> = doApp

    private var cacheCelular: List<Som>? = null

    /** Todos os toques, notificações e alarmes instalados no celular. */
    fun doCelular(ctx: Context): List<Som> {
        cacheCelular?.let { return it }
        val lista = mutableListOf<Som>()
        val tipos = listOf(
            RingtoneManager.TYPE_RINGTONE to "Toque de chamada",
            RingtoneManager.TYPE_NOTIFICATION to "Notificação",
            RingtoneManager.TYPE_ALARM to "Alarme",
        )
        for ((tipo, grupo) in tipos) {
            runCatching {
                val rm = RingtoneManager(ctx)
                rm.setType(tipo)
                val cur = rm.cursor
                while (cur.moveToNext()) {
                    val titulo = cur.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
                    val uri = rm.getRingtoneUri(cur.position)?.toString() ?: continue
                    if (lista.none { it.id == uri }) lista.add(Som(uri, titulo, Origem.CELULAR, grupo))
                }
            }
        }
        cacheCelular = lista
        return lista
    }

    fun meus(cfg: Config): List<Som> = cfg.sonsPersonalizados.map { Som(it.uri, it.nome, Origem.MEUS, "Meus sons") }

    fun uri(ctx: Context, id: String?): Uri? {
        if (id.isNullOrBlank()) return null
        if (id.startsWith("raw:")) {
            val nome = id.removePrefix("raw:")
            val res = ctx.resources.getIdentifier(nome, "raw", ctx.packageName)
            if (res == 0) return null
            return Uri.parse("android.resource://${ctx.packageName}/$res")
        }
        return Uri.parse(id)
    }

    fun nome(ctx: Context, id: String?, cfg: Config): String {
        if (id.isNullOrBlank()) return "Nenhum"
        doApp.firstOrNull { it.id == id }?.let { return it.nome }
        cfg.sonsPersonalizados.firstOrNull { it.uri == id }?.let { return it.nome }
        doCelular(ctx).firstOrNull { it.id == id }?.let { return it.nome }
        return runCatching { RingtoneManager.getRingtone(ctx, Uri.parse(id))?.getTitle(ctx) }.getOrNull() ?: "Som"
    }
}
