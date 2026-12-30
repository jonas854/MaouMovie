# Testes em Android TV / TV física — MaouMovie 1.1.0

> Documento de desenvolvimento/QA: não é necessário para usar o app. Serve
> para validar builds em TV física e coletar logs de diagnóstico (somente em
> builds debug).

Guia rápido de validação pré-teste em TV física e de diagnóstico por `adb`.
Os logs de diagnóstico são **somente de builds debug** (`BuildConfig.DEBUG`);
em release eles não são emitidos e são removidos pelo R8.

## 1. Preparar e instalar

```bash
# Build debug (ajuste JAVA_HOME/ANDROID_HOME conforme o ambiente)
./gradlew --no-daemon assembleDebug

# Conectar a TV/box por ADB (rede ou cabo) e instalar
adb connect <IP_DA_TV>:5555
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Conferir versão instalada
adb shell dumpsys package com.jonas.maomovie | grep -E "versionName|versionCode"
# Esperado: versionName=1.1.0 / versionCode=3
```

## 2. Logs de debug via `adb logcat`

As tags têm o prefixo estável `MaouMovie`:

```bash
adb logcat -c
adb logcat -v time MaouMovieApp:V MaouMovieTv:V MaouMoviePlayer:V \
  MaouMovieSource:V MaouMovieUpdate:V MaouMovieBackup:V MaouMovieCursor:V *:S
```

Ou, de forma mais ampla:

```bash
adb logcat -v time | grep -E "MaouMovie(App|Tv|Player|Source|Update|Backup|Cache|Cursor)"
```

Eventos úteis para correlacionar com o que aparece na tela:

| Evento | Significado |
|---|---|
| `app_start version=... isTv=... cursor=...` | Inicialização e flags persistidas |
| `tv_detect uiModeTv=... leanback=... touch=... -> isTv=...` | Por que o app se considera TV |
| `home_load movies=... series=...` / `home_load_failed` | Carga da Home |
| `home_initial_focus requested=true` | Foco inicial D-pad no botão Assistir |
| `tab_select tab=...` | Troca de aba |
| `play_request source=... ep=...` / `stream_options source=... options=...` | Resolução de episódio/fontes |
| `option_choose source=... kind=... external=... host=...` | Fonte/qualidade escolhida |
| `prepare ep=... kind=... hls=... host=...` | Player interno preparando mídia |
| `subtitle_attach ... mime=... host=...` / `subtitle_blocked` | Legenda externa anexada/bloqueada |
| `subtitle_overlay lines=...` / `subtitle_style fallback...` | Overlay de legenda ativo/fallback |
| `lifecycle_pause event=... pos=...` | Pausa ao perder foco/segundo plano |
| `close_return_to_app` | Retorno do player para o app |
| `blocked_media host=...` / `error code=...` | URL bloqueada pela política ou erro do player |
| `check_ok` / `download_ok` / `install_session_committed` | Atualização verificada/baixada/instalada |
| `parse_ok` / `parse_rejected` | Importação de backup |
| `tap x=... y=...` | Clique injetado pelo cursor virtual |

Observações:
- URLs completas, tokens e dados pessoais não são registrados; os logs usam
  apenas o host (`host=...`).
- Flags persistidas ficam em `SharedPreferences` `maomovie_prefs`
  (`disclaimer_accepted`, `virtual_cursor_enabled`, `theme_mode`,
  `auto_play_next_episode`); atualizações em `loroi_updates`.

## 3. Checklist rápido de regressão (TV física)

### Navegação D-pad e foco
- [ ] No primeiro uso, o modal de **Aviso legal** aparece, o botão "Entendi"
      recebe foco e só some após confirmar; reiniciar o app não reexibe o modal.
- [ ] Em Configurações → "Ver aviso completo" o texto é legível e fechável.
- [ ] Na Home, o foco inicial vai para o botão **Assistir** do destaque; o
      contorno de foco (`focusRing`) é visível em cards, abas, botões e chips.
- [ ] D-pad percorre abas inferiores, pôsteres (rolagem horizontal), busca,
      resultados, episódios, seletor de fonte/qualidade, Configurações, Backups
      e continuar assistindo sem "sumir" o foco nem prender o controle.
- [ ] Voltar (`BACK`) fecha diálogos/player/seletor na ordem correta e preserva
      o estado da tela de baixo (busca/detalhe).
- [ ] Overscan: barras superior/inferior e laterais não cortam texto/botões em
      TVs 720p/1080p (padding extra de 20dp/10dp aplicado fora do player).

### Cursor virtual
- [ ] Em Configurações, o switch **Cursor virtual (TV)** aparece só em TV e
      persiste após reiniciar o app.
- [ ] Com cursor **ligado**: setas movem o ponteiro, OK injeta toque no item
      sob o ponteiro; segurar OK não dispara múltiplos cliques em sequência
      descontrolada; o ponteiro não sai da tela.
- [ ] Com cursor **ligado**, o ponteiro não bloqueia rolagem por toque (quando
      houver touch) e não há loop de eventos/toques repetidos.
- [ ] Com cursor **desligado**: nenhuma tecla é consumida pelo overlay e o
      D-pad volta a navegar/rolar normalmente.
- [ ] O cursor não aparece nem intercepta D-pad durante a reprodução.

### Troca de fonte e reprodução
- [ ] Buscar e abrir um título em cada fonte disponível (Pobreflix, StartFlix,
      TopCine) e alternar entre Dublado/Legendado quando houver.
- [ ] No seletor "Fonte e qualidade", trocar entre opções (arquivos diretos,
      HLS, hosts Byse/filemoon/RedeFlix) e confirmar que o player inicia ou
      mostra erro amigável sem travar o app.
- [ ] Forçar "Atualizar fontes" com e sem cache; conferir que a última opção
      usada é lembrada por título e qualidade.
- [ ] Player externo (VLC etc.) abre via `ACTION_VIEW` quando escolhido.
- [ ] Em Configurações, "Limpar cache" não apaga favoritos/progresso.

### Legendas
- [ ] Episódio com legenda externa `.srt`/`.vtt`/`.ass`/`.ttml`: legenda
      aparece em branco suave (`#F4F4F6`) com contorno preto, sem fundo/caixa,
      centralizada e com padding acima da barra de controles quando visível.
- [ ] Faixa embutida/bitmap (PGS/DVD/ASS complexo) usa o fallback nativo com
      o mesmo estilo quando não há Cues de texto.
- [ ] Trocar de episódio/qualidade limpa a legenda antiga (sem "fantasma").
- [ ] `adb logcat` mostra `subtitle_attach` (ou `subtitle_blocked` se a URL for
      rejeitada) e nenhuma legenda de host não-HTTPS é carregada.

### Perda de foco / segundo plano
- [ ] Durante reprodução, pressionar Home ou abrir outro app: o player pausa
      imediatamente (`lifecycle_pause`) e o progresso é salvo no ponto exato.
- [ ] Ao voltar para o app, o player continua **pausado** (não retoma sozinho)
      e o botão de play retoma do ponto salvo.
- [ ] Tela bloqueada/desligada e retorno se comportam da mesma forma.
- [ ] Sair do player (`close_return_to_app`) volta para a mesma aba/detalhe,
      com Home/busca preservadas.

### Atualizações e backup
- [ ] "Buscar atualização" consulta `jonas854/MaouMovie` no GitHub; release
      sem `.apk` ou sem `digest` SHA-256 mostra o motivo e não baixa nada.
- [ ] Com release válida (asset `.apk` + `digest: sha256:...`), o download
      interno verifica hash, pacote e assinatura antes de abrir o instalador.
- [ ] Exportar/importar backup JSON (favoritos + continuar assistindo) preserva
      os dados; arquivo inválido/grande (>5 MB) ou com URL de fonte estranha é
      rejeitado com mensagem amigável.

## 4. Pontos de maior risco para observar na TV física

1. **Player interno Media3 e redirecionamentos**: `DefaultHttpDataSource` está
   com `allowCrossProtocolRedirects(false)` e a mídia passa pela política
   HTTPS/host público. Se alguma CDN de fonte redirecionar para HTTP, outro
   esquema ou host privado, a reprodução falha (esperado: erro amigável e
   opção de player externo). Correlacione `prepare`/`blocked_media`/`error`.
2. **Players embutidos/WebViews e fluxos de terceiros**: hosts que dependem de
   página com verificação humana, cookies/JavaScript ou WebView (ex.: fluxos
   RedeFlix/Pobreflix e embeds Byse) podem exigir abrir no navegador/player
   externo. Não há WebView dedicada no app; validar se o fallback externo é
   aceitável em cada fonte.
3. **Legendas externas**: nem toda legenda é servida em HTTPS público ou com
   MIME reconhecido pela extensão; `.srt` sem cabeçalho, ASS embutido e faixas
   bitmap podem cair no fallback nativo ou não renderizar. Conferir os logs
   `subtitle_attach`/`subtitle_style`.
4. **Cursor virtual vs. foco nativo**: o cursor injeta eventos de toque no
   `decorView`; em telas Compose muito específicas (bottom sheets, diálogos,
   listas com scroll) validar que o toque atinge o item correto e que desligar
   o cursor restaura 100% da navegação D-pad.
5. **Deteção de TV**: boxes/TVs sem `leanback` declarado ou com touchscreen
   emulada podem não ser detectados como TV; conferir `tv_detect` no logcat.
6. **Instalação de atualização**: `PackageInstaller` exige permissão
   `REQUEST_INSTALL_PACKAGES` e confirmação do usuário; em algumas ROMs de TV
   o instalador pode não abrir ou exigir "fontes desconhecidas" manualmente.
7. **Rede/cleartext**: o app bloqueia HTTP (`usesCleartextTraffic=false` e
   `UrlPolicy`). Qualquer fonte que só responda em HTTP falhará por design.
