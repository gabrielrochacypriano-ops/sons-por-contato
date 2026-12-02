package br.com.gabriel.sonsporcontato.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** De onde vem o aviso. */
enum class Canal(val titulo: String, val curto: String, val ehChamada: Boolean) {
    LIGACAO_TELEFONE("Ligação do telefone", "Ligação", true),
    LIGACAO_WHATSAPP("Ligação do WhatsApp", "Lig. Whats", true),
    MENSAGEM_WHATSAPP("Mensagem do WhatsApp", "Msg. Whats", false),
    SMS("SMS / Mensagens", "SMS", false);
}

/** O que acontece quando chega. */
enum class Modo(val titulo: String, val temSom: Boolean, val temVibracao: Boolean) {
    SILENCIO("Silêncio", false, false),
    VIBRAR("Vibrar", false, true),
    SOM("Som", true, false),
    SOM_E_VIBRAR("Som + vibrar", true, true);
}

data class Regra(
    val modo: Modo = Modo.SILENCIO,
    val som: String? = null,
    val vibracao: String = "dupla",
    /** Mostrar aviso (pop-up) na tela. Para ligações não se aplica. */
    val popup: Boolean = true,
    /** Volume do som deste contato, 0 a 100 (%). */
    val volume: Int = 80,
    /** Força da vibração, 10 a 100 (%). */
    val forca: Int = 100,
) {
    fun toJson() = JSONObject().apply {
        put("modo", modo.name)
        put("som", som ?: JSONObject.NULL)
        put("vibracao", vibracao)
        put("popup", popup)
        put("volume", volume)
        put("forca", forca)
    }

    companion object {
        fun fromJson(o: JSONObject) = Regra(
            modo = runCatching { Modo.valueOf(o.optString("modo")) }.getOrDefault(Modo.SILENCIO),
            som = if (o.isNull("som")) null else o.optString("som"),
            vibracao = o.optString("vibracao", "dupla"),
            popup = o.optBoolean("popup", true),
            volume = o.optInt("volume", 80).coerceIn(0, 100),
            forca = o.optInt("forca", 100).coerceIn(10, 100),
        )

        fun padraoPara(canal: Canal, modo: Modo = Modo.SILENCIO) = Regra(
            modo = modo,
            som = if (canal.ehChamada) Sons.PADRAO_CHAMADA else Sons.PADRAO_MENSAGEM,
            vibracao = if (canal.ehChamada) "chamada" else "dupla",
            popup = !canal.ehChamada,
        )
    }
}

data class Contato(
    val id: String = UUID.randomUUID().toString(),
    val nome: String,
    /** Outros nomes que podem aparecer no WhatsApp (ex.: "Amor", nome do grupo). */
    val apelidos: List<String> = emptyList(),
    val telefones: List<String> = emptyList(),
    /** Canal ausente = segue o padrão de "Todos os outros". */
    val regras: Map<Canal, Regra> = emptyMap(),
    val ehGrupo: Boolean = false,
) {
    fun toJson() = JSONObject().apply {
        put("id", id)
        put("nome", nome)
        put("apelidos", JSONArray(apelidos))
        put("telefones", JSONArray(telefones))
        put("grupo", ehGrupo)
        put("regras", JSONObject().apply { regras.forEach { (c, r) -> put(c.name, r.toJson()) } })
    }

    companion object {
        fun fromJson(o: JSONObject): Contato {
            val rj = o.optJSONObject("regras") ?: JSONObject()
            val regras = mutableMapOf<Canal, Regra>()
            Canal.entries.forEach { c -> rj.optJSONObject(c.name)?.let { regras[c] = Regra.fromJson(it) } }
            return Contato(
                id = o.optString("id", UUID.randomUUID().toString()),
                nome = o.optString("nome"),
                apelidos = o.optJSONArray("apelidos").strings(),
                telefones = o.optJSONArray("telefones").strings(),
                regras = regras,
                ehGrupo = o.optBoolean("grupo", false),
            )
        }
    }
}

data class SomPersonalizado(val nome: String, val uri: String) {
    fun toJson() = JSONObject().put("nome", nome).put("uri", uri)

    companion object {
        fun fromJson(o: JSONObject) = SomPersonalizado(o.optString("nome"), o.optString("uri"))
    }
}

data class Config(
    val ativo: Boolean = true,
    /** Toca os sons escolhidos mesmo com o celular no silencioso / não perturbe. */
    val tocarNoSilencioso: Boolean = true,
    /** Apagar da barra as notificações silenciosas de quem não está na lista. */
    val apagarDosOutros: Boolean = false,
    /** Para contatos da lista com pop-up: troca a notificação do WhatsApp pela nossa. */
    val substituirOriginal: Boolean = false,
    val padroes: Map<Canal, Regra> = Canal.entries.associateWith { Regra.padraoPara(it) },
    val contatos: List<Contato> = emptyList(),
    val sonsPersonalizados: List<SomPersonalizado> = emptyList(),
    val tutorialVisto: Boolean = false,
    /** Bloquear (sem tocar, sem aparecer) ligações de números que não estão na agenda. */
    val recusarForaDaAgenda: Boolean = true,
) {
    fun padrao(c: Canal) = padroes[c] ?: Regra.padraoPara(c)

    fun toJson() = JSONObject().apply {
        put("ativo", ativo)
        put("tocarNoSilencioso", tocarNoSilencioso)
        put("apagarDosOutros", apagarDosOutros)
        put("substituirOriginal2", substituirOriginal)
        put("tutorialVisto", tutorialVisto)
        put("bloquearForaDaAgenda", recusarForaDaAgenda)
        put("padroes", JSONObject().apply { padroes.forEach { (c, r) -> put(c.name, r.toJson()) } })
        put("contatos", JSONArray().apply { contatos.forEach { put(it.toJson()) } })
        put("sons", JSONArray().apply { sonsPersonalizados.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(o: JSONObject): Config {
            val pj = o.optJSONObject("padroes") ?: JSONObject()
            val padroes = Canal.entries.associateWith { c ->
                pj.optJSONObject(c.name)?.let { Regra.fromJson(it) } ?: Regra.padraoPara(c)
            }
            val cj = o.optJSONArray("contatos") ?: JSONArray()
            val sj = o.optJSONArray("sons") ?: JSONArray()
            return Config(
                ativo = o.optBoolean("ativo", true),
                tocarNoSilencioso = o.optBoolean("tocarNoSilencioso", true),
                apagarDosOutros = o.optBoolean("apagarDosOutros", false),
                substituirOriginal = o.optBoolean("substituirOriginal2", false),
                tutorialVisto = o.optBoolean("tutorialVisto", false),
                recusarForaDaAgenda = o.optBoolean("bloquearForaDaAgenda", true),
                padroes = padroes,
                contatos = (0 until cj.length()).mapNotNull { cj.optJSONObject(it)?.let(Contato::fromJson) },
                sonsPersonalizados = (0 until sj.length()).mapNotNull { sj.optJSONObject(it)?.let(SomPersonalizado::fromJson) },
            )
        }
    }
}

private fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
