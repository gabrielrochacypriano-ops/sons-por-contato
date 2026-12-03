package br.com.gabriel.sonsporcontato.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.gabriel.sonsporcontato.core.Atualizador
import kotlinx.coroutines.launch

sealed class EstadoAtualizacao {
    data object Nada : EstadoAtualizacao()
    data object Verificando : EstadoAtualizacao()
    data object EmDia : EstadoAtualizacao()
    data class Disponivel(val v: Atualizador.Versao, val aviso: String? = null) : EstadoAtualizacao()
    data class Baixando(val v: Atualizador.Versao, val progresso: Float) : EstadoAtualizacao()
    data class Erro(val msg: String, val v: Atualizador.Versao? = null) : EstadoAtualizacao()
}

val estadoAtualizacao = mutableStateOf<EstadoAtualizacao>(EstadoAtualizacao.Nada)

/** Verifica em segundo plano (no máximo a cada 6 h). */
@Composable
fun VerificarAtualizacaoAoAbrir() {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        if (estadoAtualizacao.value != EstadoAtualizacao.Nada || !Atualizador.deveVerificarSozinho(ctx)) return@LaunchedEffect
        runCatching { Atualizador.verificar(ctx) }.onSuccess { v ->
            if (v != null) estadoAtualizacao.value = EstadoAtualizacao.Disponivel(v)
        }
    }
}

/** Cartão "Nova versão disponível" com o botão Atualizar. [sempre] = mostra também "em dia"/"procurar". */
@Composable
fun CartaoAtualizacao(sempre: Boolean) {
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    val estado by estadoAtualizacao

    fun procurar() {
        estadoAtualizacao.value = EstadoAtualizacao.Verificando
        escopo.launch {
            estadoAtualizacao.value = runCatching { Atualizador.verificar(ctx) }.fold(
                onSuccess = { v -> if (v == null) EstadoAtualizacao.EmDia else EstadoAtualizacao.Disponivel(v) },
                onFailure = { EstadoAtualizacao.Erro("Não consegui consultar. Confira a internet e tente de novo.") },
            )
        }
    }

    fun atualizar(v: Atualizador.Versao) {
        if (!Atualizador.podeInstalar(ctx)) {
            Atualizador.pedirPermissaoInstalar(ctx)
            estadoAtualizacao.value = EstadoAtualizacao.Disponivel(
                v, "Ative \"Permitir desta fonte\" para o Clave, volte aqui e toque em Atualizar de novo.",
            )
            return
        }
        estadoAtualizacao.value = EstadoAtualizacao.Baixando(v, 0f)
        escopo.launch {
            runCatching {
                Atualizador.baixarEInstalar(ctx, v) { p -> estadoAtualizacao.value = EstadoAtualizacao.Baixando(v, p) }
            }.onSuccess {
                estadoAtualizacao.value = EstadoAtualizacao.Disponivel(
                    v, "Confirme a instalação na tela do Android. Se ela não abriu, toque em Atualizar de novo.",
                )
            }.onFailure {
                estadoAtualizacao.value = EstadoAtualizacao.Erro("O download falhou. Tente de novo.", v)
            }
        }
    }

    val mostrar = sempre || estado is EstadoAtualizacao.Disponivel || estado is EstadoAtualizacao.Baixando ||
        (estado is EstadoAtualizacao.Erro && (estado as EstadoAtualizacao.Erro).v != null)
    if (!mostrar) return

    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.SystemUpdate, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    val titulo = when (val e = estado) {
                        is EstadoAtualizacao.Disponivel -> "Nova versão ${e.v.nome} disponível"
                        is EstadoAtualizacao.Baixando -> "Baixando a versão ${e.v.nome}…"
                        EstadoAtualizacao.Verificando -> "Procurando atualização…"
                        EstadoAtualizacao.EmDia -> "Você está na versão mais nova"
                        else -> "Versão ${Atualizador.nomeVersaoAtual(ctx)}"
                    }
                    Text(titulo, fontWeight = FontWeight.SemiBold)
                    val sub = when (val e = estado) {
                        is EstadoAtualizacao.Disponivel -> e.aviso ?: e.v.novidades.ifBlank { null }
                        is EstadoAtualizacao.Erro -> e.msg
                        EstadoAtualizacao.EmDia, EstadoAtualizacao.Nada -> "Versão instalada: ${Atualizador.nomeVersaoAtual(ctx)}"
                        else -> null
                    }
                    sub?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            when (val e = estado) {
                is EstadoAtualizacao.Baixando -> {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(progress = { e.progresso }, modifier = Modifier.fillMaxWidth())
                }
                is EstadoAtualizacao.Disponivel -> {
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { atualizar(e.v) }, modifier = Modifier.fillMaxWidth()) { Text("Atualizar") }
                }
                is EstadoAtualizacao.Erro -> {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { e.v?.let { atualizar(it) } ?: procurar() },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Tentar de novo") }
                }
                EstadoAtualizacao.Verificando -> {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                else -> {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = { procurar() }, modifier = Modifier.fillMaxWidth()) { Text("Procurar atualização") }
                }
            }
        }
    }
}
