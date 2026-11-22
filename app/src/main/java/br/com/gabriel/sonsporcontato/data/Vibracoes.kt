package br.com.gabriel.sonsporcontato.data

data class Vibracao(
    val id: String,
    val nome: String,
    /** pausa, vibra, pausa, vibra... (ms) */
    val tempos: LongArray,
    /** força de 1 a 255 para cada trecho (0 nas pausas) */
    val forcas: IntArray? = null,
)

object Vibracoes {
    val todas = listOf(
        Vibracao("curta", "Curtinha", longArrayOf(0, 120)),
        Vibracao("dupla", "Dupla", longArrayOf(0, 150, 120, 150)),
        Vibracao("tripla", "Tripla", longArrayOf(0, 120, 100, 120, 100, 120)),
        Vibracao("longa", "Longa", longArrayOf(0, 700)),
        Vibracao("batimento", "Coração", longArrayOf(0, 90, 110, 200, 500, 90, 110, 200)),
        Vibracao(
            "onda", "Onda",
            longArrayOf(0, 120, 30, 120, 30, 120, 30, 120, 30, 120),
            intArrayOf(0, 50, 0, 110, 0, 170, 0, 230, 0, 255),
        ),
        Vibracao("sos", "SOS", longArrayOf(0, 100, 100, 100, 100, 100, 250, 350, 100, 350, 100, 350, 250, 100, 100, 100, 100, 100)),
        Vibracao("rapida", "Metralhadora", longArrayOf(0, 50, 50, 50, 50, 50, 50, 50, 50, 50, 50, 50)),
        Vibracao("toctoc", "Toc toc", longArrayOf(0, 60, 150, 60)),
        Vibracao(
            "suave", "Suave",
            longArrayOf(0, 300),
            intArrayOf(0, 60),
        ),
        Vibracao("forte", "Bem forte", longArrayOf(0, 400, 150, 400), intArrayOf(0, 255, 0, 255)),
        Vibracao("chamada", "Chamada (repete)", longArrayOf(0, 800, 600)),
        Vibracao("chamada_pulsos", "Chamada em pulsos", longArrayOf(0, 200, 150, 200, 150, 200, 800)),
    )

    fun porId(id: String?) = todas.firstOrNull { it.id == id } ?: todas[1]
}
