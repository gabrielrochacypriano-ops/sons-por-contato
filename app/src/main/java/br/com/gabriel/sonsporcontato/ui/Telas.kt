@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package br.com.gabriel.sonsporcontato.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import br.com.gabriel.sonsporcontato.core.NotificationWatcher
import br.com.gabriel.sonsporcontato.core.SystemRing
import br.com.gabriel.sonsporcontato.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed class Tela {
    data object Inicio : Tela()
    data class EditarContato(val id: String) : Tela()
    data object EscolherContato : Tela()
    data object Padroes : Tela()
    data object Configurar : Tela()
}

/** Incrementado no onResume para reler permissões. */
val voltouAoApp = mutableIntStateOf(0)

@Composable
fun AppRaiz() {
    var pilha by remember { mutableStateOf(listOf<Tela>(Tela.Inicio)) }
    val ir: (Tela) -> Unit = { pilha = pilha + it }
    val voltar: () -> Unit = { if (pilha.size > 1) pilha = pilha.dropLast(1) }
    val cfg by Repo.config.collectAsState()

    when (val t = pilha.last()) {
        Tela.Inicio -> TelaInicio(cfg, ir)
        is Tela.EditarContato -> TelaContato(t.id, cfg, voltar)
        Tela.EscolherContato -> TelaEscolherContato(cfg, voltar) { id ->
            pilha = pilha.dropLast(1) + Tela.EditarContato(id)
        }
        Tela.Padroes -> TelaPadroes(cfg, voltar)
        Tela.Configurar -> TelaConfigurar(cfg, voltar)
    }
    if (pilha.size > 1) BackHandler(onBack = voltar)
}

@Composable
private fun Barra(titulo: String, voltar: (() -> Unit)? = null, acoes: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(titulo, fontWeight = FontWeight.SemiBold) },
        navigationIcon = {
            if (voltar != null) IconButton(onClick = voltar) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") }
        },
        actions = acoes,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

// ---------------------------------------------------------------- Início

@Composable
fun TelaInicio(cfg: Config, ir: (Tela) -> Unit) {
    val ctx = LocalContext.current
    VerificarAtualizacaoAoAbrir()
    val tick by voltouAoApp
    val faltando = remember(tick, cfg) { passosFaltando(ctx) }

    Scaffold(
        topBar = {
            Barra("Clave") {
                IconButton(onClick = { ir(Tela.Configurar) }) { Icon(Icons.Filled.Settings, "Configurar") }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { ir(Tela.EscolherContato) },
                icon = { Icon(Icons.Filled.PersonAdd, null) },
                text = { Text("Adicionar contato") },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
        ) {
            item { CartaoAtualizacao(sempre = false) }
            if (faltando > 0) item {
                Card(
                    onClick = { ir(Tela.Configurar) },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    colors = CardDefaults.cardColors(containerColor = Laranja.copy(alpha = 0.14f)),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, null, tint = Laranja)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Falta(m) $faltando passo(s) para funcionar", fontWeight = FontWeight.SemiBold)
                            Text("Toque aqui para terminar a configuração", style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                    }
                }
            }

            item {
                val ativo = cfg.ativo
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = if (ativo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (ativo) Icons.Filled.NotificationsActive else Icons.Filled.PauseCircle, null,
                            tint = if (ativo) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (ativo) "Ligado" else "Pausado",
                                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                                color = if (ativo) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                if (ativo) "Só os contatos escolhidos fazem barulho" else "O app não está tocando nada",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ativo) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = ativo,
                            onCheckedChange = { v -> Repo.atualizar { it.copy(ativo = v) } },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f),
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedBorderColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.5f),
                            ),
                        )
                    }
                }
            }

            item { Titulo("Contatos escolhidos") }
            if (cfg.contatos.isEmpty()) item {
                Cartao {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Groups, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("Nenhum contato ainda", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Adicione quem pode tocar, vibrar ou aparecer na tela. O resto segue \"Todos os outros\".",
                            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            items(cfg.contatos, key = { it.id }) { c ->
                LinhaContato(c, cfg) { ir(Tela.EditarContato(c.id)) }
                Spacer(Modifier.height(8.dp))
            }

            item { Titulo("Todos os outros") }
            item {
                Card(
                    onClick = { ir(Tela.Padroes) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Canal.entries.forEach { canal ->
                            val r = cfg.padrao(canal)
                            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(canal.icone(), null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(canal.titulo, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Icon(r.modo.icone(), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(r.modo.titulo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LinhaContato(c: Contato, cfg: Config, aoClicar: () -> Unit) {
    Card(
        onClick = aoClicar,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(c.nome, c.ehGrupo)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(c.nome, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Canal.entries.forEach { canal ->
                        val r = c.regras[canal]
                        val modo = (r ?: cfg.padrao(canal)).modo
                        val destaque = r != null && modo != Modo.SILENCIO
                        Row(
                            Modifier
                                .clip(CircleShape)
                                .background(if (destaque) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(canal.icone(), null, modifier = Modifier.size(13.dp),
                                tint = if (destaque) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(3.dp))
                            Icon(modo.icone(), null, modifier = Modifier.size(13.dp),
                                tint = if (destaque) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------- Contato

@Composable
fun TelaContato(id: String, cfg: Config, voltar: () -> Unit) {
    val c = cfg.contatos.firstOrNull { it.id == id }
    if (c == null) {
        LaunchedEffect(Unit) { voltar() }
        return
    }
    var confirmarApagar by remember { mutableStateOf(false) }
    var nome by remember(id) { mutableStateOf(c.nome) }
    var apelidos by remember(id) { mutableStateOf(c.apelidos.joinToString(", ")) }

    Scaffold(topBar = {
        Barra("Editar contato", voltar) {
            IconButton(onClick = { confirmarApagar = true }) { Icon(Icons.Filled.Delete, "Remover") }
        }
    }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                Avatar(c.nome, c.ehGrupo, 56)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = nome,
                        onValueChange = { nome = it; if (it.isNotBlank()) Repo.salvarContato(c.copy(nome = it.trim())) },
                        label = { Text(if (c.ehGrupo) "Nome do grupo (igual ao WhatsApp)" else "Nome") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (c.telefones.isNotEmpty()) {
                Text(
                    c.telefones.joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 70.dp),
                )
            }
            OutlinedTextField(
                value = apelidos,
                onValueChange = { v ->
                    apelidos = v
                    Repo.salvarContato(c.copy(apelidos = v.split(",").map { it.trim() }.filter { it.isNotEmpty() }))
                },
                label = { Text("Outros nomes (opcional)") },
                supportingText = { Text("Se no WhatsApp ele aparece com outro nome, escreva aqui. Separe por vírgula.") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )

            val canais = if (c.ehGrupo) listOf(Canal.MENSAGEM_WHATSAPP) else Canal.entries
            canais.forEach { canal ->
                Spacer(Modifier.height(12.dp))
                CartaoCanal(canal, c.regras[canal], cfg.padrao(canal), cfg) { nova ->
                    val atual = Repo.config.value.contatos.firstOrNull { it.id == id } ?: return@CartaoCanal
                    Repo.salvarContato(atual.copy(regras = if (nova == null) atual.regras - canal else atual.regras + (canal to nova)))
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }

    if (confirmarApagar) {
        AlertDialog(
            onDismissRequest = { confirmarApagar = false },
            title = { Text("Remover ${c.nome}?") },
            text = { Text("Ele volta a seguir \"Todos os outros\".") },
            confirmButton = {
                TextButton(onClick = { confirmarApagar = false; Repo.removerContato(c.id); voltar() }) { Text("Remover") }
            },
            dismissButton = { TextButton(onClick = { confirmarApagar = false }) { Text("Cancelar") } },
        )
    }
}

// ---------------------------------------------------------------- Escolher contato

private data class ContatoAgenda(val nome: String, val telefones: List<String>)

private fun lerAgenda(ctx: Context): List<ContatoAgenda> {
    val mapa = LinkedHashMap<Long, Pair<String, MutableList<String>>>()
    ctx.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        ),
        null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC",
    )?.use { cur ->
        while (cur.moveToNext()) {
            val id = cur.getLong(0)
            val nome = cur.getString(1) ?: continue
            val num = cur.getString(2) ?: continue
            val par = mapa.getOrPut(id) { nome to mutableListOf() }
            if (par.second.none { br.com.gabriel.sonsporcontato.core.Matcher.mesmoNumero(it, num) }) par.second.add(num)
        }
    }
    return mapa.values.map { ContatoAgenda(it.first, it.second) }
}

private fun novoContatoEspecial(nome: String, telefones: List<String>, grupo: Boolean): Contato {
    val regras = if (grupo) {
        mapOf(Canal.MENSAGEM_WHATSAPP to Regra.padraoPara(Canal.MENSAGEM_WHATSAPP, Modo.VIBRAR))
    } else {
        mapOf(
            Canal.LIGACAO_TELEFONE to Regra.padraoPara(Canal.LIGACAO_TELEFONE, Modo.SOM_E_VIBRAR),
            Canal.LIGACAO_WHATSAPP to Regra.padraoPara(Canal.LIGACAO_WHATSAPP, Modo.SOM_E_VIBRAR),
            Canal.MENSAGEM_WHATSAPP to Regra.padraoPara(Canal.MENSAGEM_WHATSAPP, Modo.VIBRAR),
            Canal.SMS to Regra.padraoPara(Canal.SMS, Modo.VIBRAR),
        )
    }
    return Contato(nome = nome, telefones = telefones, regras = regras, ehGrupo = grupo)
}

@Composable
fun TelaEscolherContato(cfg: Config, voltar: () -> Unit, aoEscolher: (String) -> Unit) {
    val ctx = LocalContext.current
    var temPermissao by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { temPermissao = it }
    var agenda by remember { mutableStateOf<List<ContatoAgenda>?>(null) }
    var busca by remember { mutableStateOf("") }
    var digitarNome by remember { mutableStateOf<Boolean?>(null) } // true = grupo, false = contato

    LaunchedEffect(temPermissao) {
        if (temPermissao) agenda = withContext(Dispatchers.IO) { runCatching { lerAgenda(ctx) }.getOrDefault(emptyList()) }
    }

    fun adicionar(c: Contato) {
        Repo.salvarContato(c)
        aoEscolher(c.id)
    }

    Scaffold(topBar = { Barra("Escolher contato", voltar) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            OutlinedTextField(
                value = busca, onValueChange = { busca = it },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text("Buscar na agenda") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { digitarNome = true }, label = { Text("Grupo do WhatsApp") },
                    leadingIcon = { Icon(Icons.Filled.Groups, null, Modifier.size(18.dp)) })
                AssistChip(onClick = { digitarNome = false }, label = { Text("Digitar nome") },
                    leadingIcon = { Icon(Icons.Filled.Edit, null, Modifier.size(18.dp)) })
            }
            if (!temPermissao) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Para listar sua agenda, o app precisa ver seus contatos.", textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { pedir.launch(Manifest.permission.READ_CONTACTS) }) { Text("Permitir contatos") }
                }
            } else if (agenda == null) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                val q = br.com.gabriel.sonsporcontato.core.Matcher.normalizar(busca)
                val qd = busca.filter { it.isDigit() }
                val ja = cfg.contatos.map { br.com.gabriel.sonsporcontato.core.Matcher.normalizar(it.nome) }.toSet()
                val filtrada = agenda!!.filter { a ->
                    q.isEmpty() || br.com.gabriel.sonsporcontato.core.Matcher.normalizar(a.nome).contains(q) ||
                        (qd.length >= 3 && a.telefones.any { it.filter(Char::isDigit).contains(qd) })
                }
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(filtrada) { a ->
                        val jaTem = br.com.gabriel.sonsporcontato.core.Matcher.normalizar(a.nome) in ja
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable(enabled = !jaTem) { adicionar(novoContatoEspecial(a.nome, a.telefones, false)) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(a.nome, tamanho = 40)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.nome, fontWeight = FontWeight.Medium)
                                Text(a.telefones.firstOrNull() ?: "", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (jaTem) Text("já está", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }

    digitarNome?.let { grupo ->
        var texto by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { digitarNome = null },
            title = { Text(if (grupo) "Nome do grupo" else "Nome do contato") },
            text = {
                Column {
                    Text(
                        if (grupo) "Escreva exatamente como o grupo aparece no WhatsApp."
                        else "Escreva exatamente como aparece no WhatsApp (ou o número, se não estiver salvo).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = texto, onValueChange = { texto = it }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = texto.isNotBlank(), onClick = {
                    val t = texto.trim()
                    digitarNome = null
                    val tels = if (!grupo && t.count(Char::isDigit) >= 8) listOf(t) else emptyList()
                    adicionar(novoContatoEspecial(t, tels, grupo))
                }) { Text("Adicionar") }
            },
            dismissButton = { TextButton(onClick = { digitarNome = null }) { Text("Cancelar") } },
        )
    }
}

// ---------------------------------------------------------------- Padrões

@Composable
fun TelaPadroes(cfg: Config, voltar: () -> Unit) {
    Scaffold(topBar = { Barra("Todos os outros", voltar) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(
                "Vale para todo mundo que não está na sua lista. O normal é deixar tudo em Silêncio.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Canal.entries.forEach { canal ->
                Spacer(Modifier.height(12.dp))
                CartaoCanal(canal, cfg.padrao(canal), null, cfg) { nova -> if (nova != null) Repo.salvarPadrao(canal, nova) }
            }
            Titulo("Números fora da agenda")
            Cartao {
                LinhaSwitch(
                    titulo = "Bloquear ligações de quem não está na agenda",
                    subtitulo = if (cfg.recusarForaDaAgenda) "Ligado: números fora da agenda (e números ocultos) são bloqueados. Não toca, não aparece na tela e não avisa. Fica só no registro de chamadas."
                    else "Desligado: a ligação aparece na tela, mas em silêncio",
                    valor = cfg.recusarForaDaAgenda,
                ) { v -> Repo.atualizar { it.copy(recusarForaDaAgenda = v) } }
            }
            Titulo("Barra de notificações")
            Cartao {
                LinhaSwitch(
                    titulo = "Manter as mensagens dos outros na barra",
                    subtitulo = if (cfg.apagarDosOutros) "Desligado: o app apaga as notificações de quem não está na lista"
                    else "Ligado: elas ficam na barra, sem som, para você ver depois",
                    valor = !cfg.apagarDosOutros,
                ) { manter -> Repo.atualizar { it.copy(apagarDosOutros = !manter) } }
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

// ---------------------------------------------------------------- Configurar

private fun temPerm(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

private fun semRestricaoBateria(ctx: Context) =
    (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)

fun filtroLigacoesAtivo(ctx: Context): Boolean {
    if (Build.VERSION.SDK_INT < 29) return true
    val rm = ctx.getSystemService(android.app.role.RoleManager::class.java) ?: return true
    return !rm.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING) ||
        rm.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING)
}

fun passosFaltando(ctx: Context): Int {
    var n = 0
    if (!NotificationWatcher.ativo(ctx)) n++
    if (!temPerm(ctx, Manifest.permission.READ_CONTACTS)) n++
    if (!temPerm(ctx, Manifest.permission.READ_PHONE_STATE) || !temPerm(ctx, Manifest.permission.READ_CALL_LOG)) n++
    if (Build.VERSION.SDK_INT >= 33 && !temPerm(ctx, Manifest.permission.POST_NOTIFICATIONS)) n++
    if (!semRestricaoBateria(ctx)) n++
    if (!filtroLigacoesAtivo(ctx)) n++
    return n
}

@Composable
fun TelaConfigurar(cfg: Config, voltar: () -> Unit) {
    val ctx = LocalContext.current
    val tick by voltouAoApp
    var atualiza by remember { mutableIntStateOf(0) }
    val chave = tick + atualiza

    val pedirVarias = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { atualiza++ }
    val pedirFiltro = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { atualiza++ }

    fun abrir(i: Intent) {
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    Scaffold(topBar = { Barra("Configurar", voltar) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Titulo("Permissões (uma vez só)")
            key(chave) {
                Passo(
                    1, "Ler notificações", "Essencial: é assim que o app sabe quem mandou mensagem ou está ligando no WhatsApp.",
                    NotificationWatcher.ativo(ctx), "Abrir",
                ) { abrir(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                Passo(2, "Contatos", "Para escolher pessoas da sua agenda.", temPerm(ctx, Manifest.permission.READ_CONTACTS), "Permitir") {
                    pedirVarias.launch(arrayOf(Manifest.permission.READ_CONTACTS))
                }
                Passo(
                    3, "Ligações", "Para saber quem está ligando no telefone.",
                    temPerm(ctx, Manifest.permission.READ_PHONE_STATE) && temPerm(ctx, Manifest.permission.READ_CALL_LOG), "Permitir",
                ) { pedirVarias.launch(arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG)) }
                if (Build.VERSION.SDK_INT >= 33) {
                    Passo(4, "Mostrar avisos", "Para os pop-ups dos contatos escolhidos.", temPerm(ctx, Manifest.permission.POST_NOTIFICATIONS), "Permitir") {
                        pedirVarias.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                    }
                }
                Passo(
                    5, "Funcionar sempre", "Libera o app da economia de bateria, senão o celular pode fechá-lo.",
                    semRestricaoBateria(ctx), "Liberar",
                ) {
                    abrir(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                }
                if (Build.VERSION.SDK_INT >= 29) {
                    Passo(
                        6, "Filtrar ligações",
                        "Necessário para bloquear ligações de números fora da agenda. " +
                            "No Samsung, ele entra no lugar do identificador de chamadas.",
                        filtroLigacoesAtivo(ctx), "Ativar",
                    ) {
                        val rm = ctx.getSystemService(android.app.role.RoleManager::class.java)
                        runCatching {
                            pedirFiltro.launch(rm!!.createRequestRoleIntent(android.app.role.RoleManager.ROLE_CALL_SCREENING))
                        }.onFailure { abrir(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
                    }
                }
            }

            Titulo("Deixar tudo em silêncio")
            Cartao {
                Text("WhatsApp", fontWeight = FontWeight.SemiBold)
                Text(
                    "Nas notificações do WhatsApp, deixe cada categoria (Mensagens, Grupos, Chamadas) como \"Silenciosa\". " +
                        "Não desative as notificações, senão o app não fica sabendo das mensagens.\n\n" +
                        "Dentro do WhatsApp: Configurações › Notificações › Toque \"Nenhum\" e Vibrar \"Desativado\" (em mensagens, grupos e chamadas).",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        abrir(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, "com.whatsapp"))
                    }) { Text("Notificações do Whats") }
                    OutlinedButton(onClick = {
                        ctx.packageManager.getLaunchIntentForPackage("com.whatsapp")?.let { abrir(it) }
                    }) { Text("Abrir WhatsApp") }
                }
            }
            Spacer(Modifier.height(10.dp))
            key(chave) {
                Cartao {
                    Text("Ligações do telefone", fontWeight = FontWeight.SemiBold)
                    val pode = SystemRing.podeAlterar(ctx)
                    val mudo = pode && SystemRing.estaMudo(ctx)
                    Text(
                        if (mudo) "O toque padrão do telefone está mudo. Só tocam os contatos escolhidos."
                        else "O app deixa o toque padrão do telefone mudo (para os outros) e toca o som de cada contato escolhido.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!pode) {
                            Button(onClick = { SystemRing.pedirPermissao(ctx) }) { Text("Permitir alterar toque") }
                        } else if (!mudo) {
                            Button(onClick = { SystemRing.silenciar(ctx); atualiza++ }) { Text("Silenciar toque padrão") }
                        } else {
                            OutlinedButton(onClick = { SystemRing.restaurar(ctx); atualiza++ }) { Text("Voltar toque antigo") }
                        }
                        OutlinedButton(onClick = { abrir(Intent(Settings.ACTION_SOUND_SETTINGS)) }) { Text("Som do celular") }
                    }
                    Text(
                        "Se o celular ainda vibrar para todos, desligue \"Vibrar ao tocar\" em Som do celular.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Cartao {
                Text("SMS", fontWeight = FontWeight.SemiBold)
                Text(
                    "Se quiser controlar SMS também, deixe as notificações do seu app de mensagens como \"Silenciosa\".",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    val pkg = NotificationWatcher.SMS.firstOrNull { p ->
                        runCatching { ctx.packageManager.getPackageInfo(p, 0) }.isSuccess
                    }
                    if (pkg != null) abrir(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg))
                    else abrir(Intent(Settings.ACTION_SETTINGS))
                }) { Text("Notificações do SMS") }
            }

            Titulo("Sobre o Clave")
            CartaoAtualizacao(sempre = true)
            Titulo("Opções")
            Cartao {
                LinhaSwitch(
                    "Tocar mesmo no modo silencioso",
                    "Os contatos escolhidos tocam mesmo com o celular no silencioso ou Não perturbe",
                    cfg.tocarNoSilencioso,
                ) { v -> Repo.atualizar { it.copy(tocarNoSilencioso = v) } }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                LinhaSwitch(
                    "Trocar o aviso do WhatsApp pelo do app",
                    if (cfg.substituirOriginal) "Ligado: fica só a notificação do app. Ela não some sozinha se você ler a mensagem direto no WhatsApp."
                    else "Desligado (recomendado): o pop-up do app aparece por alguns segundos e some; na barra fica a do WhatsApp, que some quando você lê.",
                    cfg.substituirOriginal,
                ) { v -> Repo.atualizar { it.copy(substituirOriginal = v) } }
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun Passo(n: Int, titulo: String, desc: String, ok: Boolean, botao: String, acao: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(32.dp).clip(CircleShape)
                    .background(if (ok) Verde.copy(alpha = 0.15f) else MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                if (ok) Icon(Icons.Filled.Check, null, tint = Verde, modifier = Modifier.size(18.dp))
                else Text("$n", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(titulo, fontWeight = FontWeight.SemiBold)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            if (ok) Text("Pronto", color = Verde, style = MaterialTheme.typography.labelLarge)
            else FilledTonalButton(onClick = acao, contentPadding = PaddingValues(horizontal = 14.dp)) { Text(botao) }
        }
    }
}
