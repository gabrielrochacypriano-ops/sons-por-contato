package br.com.gabriel.sonsporcontato.core

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import br.com.gabriel.sonsporcontato.data.Canal
import br.com.gabriel.sonsporcontato.data.Config
import br.com.gabriel.sonsporcontato.data.Contato
import br.com.gabriel.sonsporcontato.data.Regra
import java.text.Normalizer

object Matcher {
    fun normalizar(s: String): String {
        val semAcento = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return semAcento.lowercase()
            .replace(Regex("[\\u200e\\u200f\\u202a-\\u202e]"), "")
            // "Maria (3 mensagens)" / "Maria (2 messages)"
            .replace(Regex("\\(\\d+ [^)]*\\)"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun digitos(s: String) = s.filter { it.isDigit() }

    /** Compara telefones pelo final (ignora +55, DDD opcional, 9 extra). */
    fun mesmoNumero(a: String, b: String): Boolean {
        val x = digitos(a)
        val y = digitos(b)
        if (x.length < 8 || y.length < 8) return false
        return x.takeLast(8) == y.takeLast(8)
    }

    /** Procura o contato da lista por nome(s) e/ou número(s) vistos na notificação. */
    fun encontrar(cfg: Config, nomes: Collection<String>, numeros: Collection<String> = emptyList()): Contato? {
        val ns = nomes.map(::normalizar).filter { it.isNotEmpty() }.toSet()
        // primeiro: nome exato
        cfg.contatos.firstOrNull { c ->
            (listOf(c.nome) + c.apelidos).any { normalizar(it) in ns }
        }?.let { return it }
        // número de telefone (contatos não salvos aparecem como número no WhatsApp)
        val todosNumeros = numeros + nomes.filter { digitos(it).length >= 8 }
        if (todosNumeros.isNotEmpty()) {
            cfg.contatos.firstOrNull { c -> c.telefones.any { t -> todosNumeros.any { mesmoNumero(it, t) } } }
                ?.let { return it }
        }
        return null
    }

    fun regra(cfg: Config, contato: Contato?, canal: Canal): Regra =
        contato?.regras?.get(canal) ?: cfg.padrao(canal)

    /** Nome do contato na agenda para um número (para ligações). */
    fun nomeNaAgenda(ctx: Context, numero: String): String? = runCatching {
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(numero))
        ctx.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()
}
