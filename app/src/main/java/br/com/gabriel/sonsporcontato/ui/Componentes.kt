@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.gabriel.sonsporcontato.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.gabriel.sonsporcontato.core.Player
import br.com.gabriel.sonsporcontato.data.*

fun Canal.icone(): ImageVector = when (this) {
    Canal.LIGACAO_TELEFONE -> Icons.Filled.Call
    Canal.LIGACAO_WHATSAPP -> Icons.Filled.PhoneInTalk
    Canal.MENSAGEM_WHATSAPP -> Icons.AutoMirrored.Filled.Chat
    Canal.SMS -> Icons.Filled.Sms
}

fun Modo.icone(): ImageVector = when (this) {
    Modo.SILENCIO -> Icons.Filled.NotificationsOff
    Modo.VIBRAR -> Icons.Filled.Vibration
    Modo.SOM -> Icons.AutoMirrored.Filled.VolumeUp
    Modo.SOM_E_VIBRAR -> Icons.Filled.NotificationsActive
}

fun resumo(ctx: Context, r: Regra, cfg: Config, canal: Canal): String {
    val partes = mutableListOf(r.modo.titulo)
    if (r.modo.temSom) partes += Sons.nome(ctx, r.som, cfg)
    if (r.modo.temVibracao) partes += Vibracoes.porId(r.vibracao).nome
    if (!canal.ehChamada && r.popup && r.modo != Modo.SILENCIO) partes += "pop-up"
    if (!canal.ehChamada && r.popup && r.modo == Modo.SILENCIO) partes += "pop-up sem som"
    return partes.joinToString(" · ")
}

@Composable
fun Cartao(modifier: Modifier = Modifier, conteudo: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(16.dp), content = conteudo)
    }
}

@Composable
fun Titulo(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto,
        modifier = modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
fun Avatar(nome: String, grupo: Boolean = false, tamanho: Int = 44) {
    val cores = listOf(Color(0xFF6C4BF4), Color(0xFF22A06B), Color(0xFFE8833A), Color(0xFFDB4C77), Color(0xFF2F80ED), Color(0xFF9B51E0))
    val cor = cores[(nome.hashCode() and 0x7fffffff) % cores.size]
    Box(
        Modifier.size(tamanho.dp).clip(CircleShape).background(cor.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        if (grupo) Icon(Icons.Filled.Groups, null, tint = cor)
        else Text(nome.trim().take(1).uppercase(), color = cor, fontWeight = FontWeight.Bold, fontSize = (tamanho / 2.4).sp)
    }
}

/** Quatro botões grandes: Silêncio / Vibrar / Som / Som + vibrar */
@Composable
fun SeletorModo(modo: Modo, aoMudar: (Modo) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Modo.entries.forEach { m ->
            val sel = m == modo
            val cor = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .background(if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .border(
                        width = if (sel) 2.dp else 0.dp,
                        color = if (sel) MaterialTheme.colorScheme.primary else Color.Transparent,
                        shape = MaterialTheme.shapes.small,
                    )
                    .clickable { aoMudar(m) }
                    .padding(vertical = 10.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(m.icone(), null, tint = cor, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(4.dp))
                Text(
                    m.titulo, fontSize = 11.sp, color = cor, textAlign = TextAlign.Center,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, maxLines = 2, lineHeight = 13.sp,
                )
            }
        }
    }
}

@Composable
fun LinhaEscolha(icone: ImageVector, titulo: String, valor: String, aoClicar: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = aoClicar)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icone, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(titulo, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            valor, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 170.dp),
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun LinhaSwitch(titulo: String, subtitulo: String? = null, valor: Boolean, aoMudar: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { aoMudar(!valor) }.padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.bodyMedium)
            subtitulo?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = valor, onCheckedChange = aoMudar)
    }
}

/** Barrinha de 0–100% (volume ou força). Salva e testa quando você solta o dedo. */
@Composable
fun LinhaSlider(
    icone: ImageVector,
    titulo: String,
    valor: Int,
    minimo: Int,
    aoTestar: (Int) -> Unit,
    aoSoltar: (Int) -> Unit,
) {
    var atual by remember(valor) { mutableFloatStateOf(valor.toFloat()) }
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icone, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(titulo, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(62.dp))
        Slider(
            value = atual,
            onValueChange = { atual = it },
            onValueChangeFinished = { aoSoltar(atual.toInt()) },
            valueRange = minimo.toFloat()..100f,
            modifier = Modifier.weight(1f),
        )
        Text(
            "${atual.toInt()}%", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End,
            modifier = Modifier.width(44.dp),
        )
        IconButton(onClick = { aoTestar(atual.toInt()) }, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Filled.PlayArrow, "Testar", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * Cartão de um canal (ligação, WhatsApp...). Se [padrao] não for nulo, mostra a opção
 * "Igual a todos os outros" (regra == null).
 */
@Composable
fun CartaoCanal(
    canal: Canal,
    regra: Regra?,
    padrao: Regra?,
    cfg: Config,
    aoMudar: (Regra?) -> Unit,
) {
    val ctx = LocalContext.current
    var escolhendoSom by remember { mutableStateOf(false) }
    var escolhendoVib by remember { mutableStateOf(false) }
    val usandoPadrao = padrao != null && regra == null
    val efetiva = regra ?: padrao ?: Regra.padraoPara(canal)

    Cartao {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(canal.icone(), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(12.dp))
            Text(canal.titulo, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (!usandoPadrao) {
                IconButton(onClick = { Player.previaRegra(ctx, efetiva, canal.ehChamada) }) {
                    Icon(Icons.Filled.PlayArrow, "Testar", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        if (padrao != null) {
            Spacer(Modifier.height(6.dp))
            LinhaSwitch(
                titulo = "Igual a todos os outros",
                subtitulo = if (usandoPadrao) resumo(ctx, padrao, cfg, canal) else null,
                valor = usandoPadrao,
            ) { igual -> aoMudar(if (igual) null else padrao.copy(modo = if (padrao.modo == Modo.SILENCIO) Modo.SOM_E_VIBRAR else padrao.modo)) }
        }
        if (!usandoPadrao) {
            Spacer(Modifier.height(10.dp))
            SeletorModo(efetiva.modo) { aoMudar(efetiva.copy(modo = it)) }
            Spacer(Modifier.height(6.dp))
            if (efetiva.modo.temSom) {
                LinhaEscolha(Icons.Filled.MusicNote, "Som", Sons.nome(ctx, efetiva.som, cfg)) { escolhendoSom = true }
                LinhaSlider(
                    icone = Icons.AutoMirrored.Filled.VolumeUp, titulo = "Volume",
                    valor = efetiva.volume, minimo = 0,
                    aoTestar = { Player.previa(ctx, efetiva.som, canal.ehChamada, it) },
                ) { aoMudar(efetiva.copy(volume = it)); Player.previa(ctx, efetiva.som, canal.ehChamada, it) }
            }
            if (efetiva.modo.temVibracao) {
                LinhaEscolha(Icons.Filled.Vibration, "Vibração", Vibracoes.porId(efetiva.vibracao).nome) { escolhendoVib = true }
                LinhaSlider(
                    icone = Icons.Filled.Vibration, titulo = "Força",
                    valor = efetiva.forca, minimo = 10,
                    aoTestar = { Player.previaVibracao(ctx, efetiva.vibracao, it) },
                ) { aoMudar(efetiva.copy(forca = it)); Player.previaVibracao(ctx, efetiva.vibracao, it) }
            }
            if (!canal.ehChamada) {
                LinhaSwitch(
                    titulo = "Mostrar pop-up na tela",
                    subtitulo = "Aviso aparece no topo da tela",
                    valor = efetiva.popup,
                ) { aoMudar(efetiva.copy(popup = it)) }
            }
        }
    }

    if (escolhendoSom) {
        FolhaSom(atual = efetiva.som, chamada = canal.ehChamada, cfg = cfg, volume = efetiva.volume, aoFechar = { escolhendoSom = false; Player.pararPrevia() }) {
            aoMudar(efetiva.copy(som = it))
        }
    }
    if (escolhendoVib) {
        FolhaVibracao(atual = efetiva.vibracao, chamada = canal.ehChamada, forca = efetiva.forca, aoFechar = { escolhendoVib = false }) {
            aoMudar(efetiva.copy(vibracao = it))
        }
    }
}

@Composable
fun FolhaSom(atual: String?, chamada: Boolean, cfg: Config, volume: Int = 80, aoFechar: () -> Unit, aoEscolher: (String) -> Unit) {
    val ctx = LocalContext.current
    val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var aba by remember { mutableIntStateOf(0) }
    var selecionado by remember { mutableStateOf(atual) }
    val doCelular = remember { Sons.doCelular(ctx) }

    val escolherArquivo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val nome = nomeArquivo(ctx, uri)
            Repo.atualizar { c ->
                if (c.sonsPersonalizados.any { it.uri == uri.toString() }) c
                else c.copy(sonsPersonalizados = c.sonsPersonalizados + SomPersonalizado(nome, uri.toString()))
            }
            selecionado = uri.toString()
            aoEscolher(uri.toString())
            Player.previa(ctx, uri.toString(), chamada, volume)
        }
    }

    ModalBottomSheet(onDismissRequest = aoFechar, sheetState = estado) {
        Column(Modifier.fillMaxHeight(0.85f)) {
            Text(
                if (chamada) "Som da chamada" else "Som da mensagem",
                style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp),
            )
            Text(
                "Toque para ouvir e escolher",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
            TabRow(selectedTabIndex = aba, containerColor = Color.Transparent, modifier = Modifier.padding(top = 8.dp)) {
                listOf("Do app", "Do celular", "Meus sons").forEachIndexed { i, t ->
                    Tab(selected = aba == i, onClick = { aba = i }, text = { Text(t) })
                }
            }
            val lista: List<Som> = when (aba) {
                0 -> {
                    val (toques, notif) = Sons.doApp().partition { it.grupo == "Toque de chamada" }
                    if (chamada) toques + notif else notif + toques
                }
                1 -> {
                    val ordem = if (chamada) listOf("Toque de chamada", "Notificação", "Alarme") else listOf("Notificação", "Toque de chamada", "Alarme")
                    doCelular.sortedBy { ordem.indexOf(it.grupo) }
                }
                else -> Sons.meus(cfg)
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (aba == 2) {
                    item {
                        OutlinedButton(
                            onClick = { escolherArquivo.launch(arrayOf("audio/*")) },
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        ) {
                            Icon(Icons.Filled.Add, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Adicionar som do celular (MP3, OGG...)")
                        }
                    }
                    if (lista.isEmpty()) item {
                        Text(
                            "Você ainda não adicionou nenhum som seu.",
                            modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                var grupoAnterior: String? = null
                lista.forEach { som ->
                    if (aba != 2 && som.grupo != grupoAnterior) {
                        val g = som.grupo
                        item(key = "g_$g") {
                            Text(
                                g, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp),
                            )
                        }
                        grupoAnterior = g
                    }
                    item(key = som.id) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selecionado = som.id
                                    aoEscolher(som.id)
                                    Player.previa(ctx, som.id, chamada, volume)
                                }
                                .padding(horizontal = 12.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selecionado == som.id, onClick = {
                                selecionado = som.id
                                aoEscolher(som.id)
                                Player.previa(ctx, som.id, chamada, volume)
                            })
                            Text(som.nome, modifier = Modifier.weight(1f))
                            if (som.origem == Origem.MEUS) {
                                IconButton(onClick = {
                                    Repo.atualizar { c -> c.copy(sonsPersonalizados = c.sonsPersonalizados.filterNot { it.uri == som.id }) }
                                }) { Icon(Icons.Filled.Delete, "Remover", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FolhaVibracao(atual: String, chamada: Boolean, forca: Int = 100, aoFechar: () -> Unit, aoEscolher: (String) -> Unit) {
    val ctx = LocalContext.current
    var selecionado by remember { mutableStateOf(atual) }
    ModalBottomSheet(onDismissRequest = aoFechar) {
        Text("Tipo de vibração", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp))
        Text(
            if (chamada) "Na ligação, a vibração se repete até parar de tocar" else "Toque para sentir e escolher",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 32.dp, top = 8.dp)) {
            items(Vibracoes.todas, key = { it.id }) { v ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        selecionado = v.id
                        aoEscolher(v.id)
                        Player.previaVibracao(ctx, v.id, forca)
                    }.padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selecionado == v.id, onClick = {
                        selecionado = v.id
                        aoEscolher(v.id)
                        Player.previaVibracao(ctx, v.id, forca)
                    })
                    Text(v.nome, modifier = Modifier.weight(1f))
                    DesenhoVibracao(v)
                    Spacer(Modifier.width(12.dp))
                }
            }
        }
    }
}

/** Desenho pequeno do ritmo da vibração. */
@Composable
fun DesenhoVibracao(v: Vibracao) {
    val total = v.tempos.sum().coerceAtLeast(1)
    Row(Modifier.width(90.dp).height(14.dp), verticalAlignment = Alignment.CenterVertically) {
        v.tempos.forEachIndexed { i, ms ->
            val w = (90f * ms / total).coerceAtLeast(if (ms > 0) 1.5f else 0f)
            val forca = v.forcas?.getOrNull(i)?.let { it / 255f } ?: 1f
            Box(
                Modifier
                    .width(w.dp)
                    .fillMaxHeight(if (i % 2 == 1) (0.35f + 0.65f * forca) else 0.08f)
                    .background(
                        if (i % 2 == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        MaterialTheme.shapes.extraSmall,
                    ),
            )
        }
    }
}

fun nomeArquivo(ctx: Context, uri: Uri): String {
    val nome = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: "Meu som"
    return nome.substringBeforeLast('.')
}
