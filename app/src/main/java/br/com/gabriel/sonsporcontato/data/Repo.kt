package br.com.gabriel.sonsporcontato.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/** Guarda a configuração no próprio celular. */
object Repo {
    private const val PREFS = "config"
    private const val KEY = "config_json"

    private val _config = MutableStateFlow(Config())
    val config: StateFlow<Config> = _config
    private var carregado = false
    private lateinit var appCtx: Context

    fun init(ctx: Context) {
        if (carregado) return
        appCtx = ctx.applicationContext
        val txt = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        _config.value = txt?.let { runCatching { Config.fromJson(JSONObject(it)) }.getOrNull() } ?: Config()
        carregado = true
    }

    fun atual(ctx: Context): Config {
        init(ctx)
        return _config.value
    }

    fun atualizar(f: (Config) -> Config) {
        val novo = f(_config.value)
        _config.value = novo
        appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, novo.toJson().toString()).apply()
    }

    fun salvarContato(c: Contato) = atualizar { cfg ->
        val lista = cfg.contatos.toMutableList()
        val i = lista.indexOfFirst { it.id == c.id }
        if (i >= 0) lista[i] = c else lista.add(c)
        cfg.copy(contatos = lista.sortedBy { it.nome.lowercase() })
    }

    fun removerContato(id: String) = atualizar { cfg -> cfg.copy(contatos = cfg.contatos.filterNot { it.id == id }) }

    fun salvarPadrao(canal: Canal, r: Regra) = atualizar { cfg -> cfg.copy(padroes = cfg.padroes + (canal to r)) }
}
