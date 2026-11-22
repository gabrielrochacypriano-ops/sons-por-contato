# Sons por Contato (nome provisório)

App Android que deixa o WhatsApp, o SMS e as ligações sempre em silêncio e faz tocar, vibrar ou mostrar pop-up **só para os contatos que você escolher**, cada um com seu som e sua vibração.

## Instalar
Abra no celular a página **Releases** deste repositório, baixe o `SonsPorContato.apk` mais recente e instale (permita "instalar apps desconhecidos" quando o Android pedir). As próximas versões instalam por cima, sem perder a configuração.

## Como funciona
- WhatsApp e app de SMS: notificações ligadas, mas **silenciosas**. O app lê cada notificação e decide o que fazer conforme o contato.
- Ligações do telefone: o toque padrão fica mudo; o app toca o som do contato escolhido.
- Ligações do WhatsApp: toque do WhatsApp em "Nenhum"; o app toca o som do contato escolhido.

## Sons
- 38 sons originais gerados para o app (`tools/gen_sounds.py`).
- Todos os toques do celular.
- Sons personalizados (MP3, OGG etc.) escolhidos no celular.
