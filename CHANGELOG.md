# Changelog

## 1.1.3 — 2027-01-01

- **Fluidez e estados de tela**: Home, Busca e player ganharam skeletons com
  pulso leve (`rememberInfiniteTransition` + `graphicsLayer`), estados de
  carregamento/vazio/erro mais claros e erro de rede amigável.
- **Listas e foco**: chaves estáveis (`sourceId|effectiveUrl`) em resultados,
  episódios, favoritos, histórico e fontes; foco inicial previsível na Home e
  `focusRing` visível em cards, chips, botões e controles do player; barra
  inferior com semântica de abas (`Role.Tab`) e altura mínima de 80dp por item
  para resistir ao `font_scale`.
- **Menos trabalho na thread principal**: leitura de cache/backups e cálculo de
  `cacheBytes` movidos para `Dispatchers.IO`; buscas e carregamento de episódios
  cancelam jobs antigos para evitar respostas fora de ordem.
- **Player e capas**: chip de "próximo episódio" calculado por `derivedStateOf`,
  `subtitleView` só reatribuído quando muda e guarda contra reattache do mesmo
  player; `CoverImage` não exibe mais o placeholder `"?"` durante o carregamento.
- **Cursor virtual removido**: removidos o toggle de Configurações, o overlay
  `TvCursor.kt`, a persistência `virtual_cursor_enabled` (com limpeza da chave
  legada) e a documentação associada. `focusRing` e a navegação padrão por
  toque/D-pad/TV continuam intactos.
- **Preservados**: `AbyssSource.kt` (`abyss://`), fallback Pobreflix → StartFlix,
  parser `rf-data` do RedeFlix e cache `v3` sem salvar `webpage`.
- **Validado no aparelho real** (SM-A256E via ADB): Home, Busca, Detalhes,
  seletor de fontes, reprodução no player interno, retorno de telas e
  Configurações sem `FATAL EXCEPTION`.

## 1.1.2 — 2026-12-31

- **Pobreflix / RedeFlix (rf-data)**: o player atual passou a embutir os
  dados em `<script id="rf-data">` (React); o parser agora lê `ticket`,
  `resolve` e `fast` desse JSON, mantendo o formato legado como fallback.
  Assim títulos como *O Poder da Graça* voltam a resolver o MP4 direto no
  espelho `redeflixapi.autos` em vez de cair em `webpage`.
- **Cache de streams v3**: a versão da chave foi incrementada para invalidar
  opções `webpage` antigas salvas por 24 h, e resultados exclusivamente
  `webpage` deixaram de ser gravados no cache.
- **Validado no aparelho real** (SM-A256E via ADB): *O Poder da Graça*
  resolveu `Player Dublado • file • Pobreflix` em
  `cdn.trserieslinha2.lat` e reproduziu no ExoPlayer interno com áudio,
  vídeo e progresso (`0:49 / 1:41:38`).

## 1.1.1 — 2026-12-31

- **Home**: erros de rede deixaram de ser engolidos em silêncio (agora logam
  `MaouMovieApp`/`MaouMovieSource` e mostram causa real); espelho `.sbs` do
  Pobreflix preferido para economizar o redirect, e timeout das fontes
  aumentado (9 s → 25 s) — a página inicial volta a carregar mesmo com
  mirror/CDN lento.
- **Busca vazia**: query em branco agora exibe o catálogo inicial
  (filmes + séries recentes, 72 itens) em vez de voltar vazia.
- **StartFlix / SmartFlix**: a allowlist da fonte inclui o painel atual
  `painel-aso.sbs` (os iframes dos títulos foram migrados para
  `www.painel-aso.sbs/embed/<id>` e eram descartados, quebrando a página do
  título — ex.: *Supernatural*); players iframe hospedados (Abyss) passam a
  ser resolvidos como mídia direta (ver abaixo), o áudio do `play()`
  (`dubbed`/`subbed`) entra no rótulo e a busca tem fallback de seletor para
  o tema WordPress atual.
- **Fluxo externo de `webpage`**: opções `mediaKind="webpage"` abrem direto
  no navegador em vez de irem ao ExoPlayer interno (que não reproduz embed
  JS); arquivos diretos/HLS e Byse/filemoon seguem no player embutido.
- **Barra inferior no LG**: altura da barra 58dp → 80dp (padrão Material 3)
  com rótulos `softWrap=false`/`TextAlign.Center` — em aparelhos com
  `font_scale=1.2` (ex.: LM_Q630) o texto não é mais cortado embaixo.
- **Identidade visual própria do MaouMovie**: novo ícone do launcher (tira
  de filme + play, adaptive foreground/monochrome e versão legada,
  substituindo o grimório reaproveitado do Maou), novo banner Android TV
  em PNG por densidade (320×180 → 960×540) com fallback vector e
  `android:banner` também na activity `LEANBACK_LAUNCHER`, e ícone no
  topo do `README.md` (`docs/assets/maoumovie-icon.png`).
- **Abyss / player embutido**: novo `AbyssSource.kt` resolve os players
  Abyss (`abyss`/`playembedapi`/`hydrax`), descriptografa cabeçalho e chunks
  do MP4 e entrega o stream direto ao ExoPlayer via esquema interno
  `abyss://` (`AbyssDataSource`), com suporte a range/seek e cache de partes.
  `PanelPlayers.resolve` só usa `webpage` como último recurso quando não há
  mídia direta; `CacheStore` preserva opções `abyss://` e o
  `EmbeddedPlayerScreen` abre esses streams como MP4 progressivo interno.
- **Pobreflix**: quando o player legado RedeFlixApi falha, a fonte busca o
  mesmo título (filme ou série/temporada/episódio) no painel do StartFlix e
  resolve os players de lá; o fallback é tentado antes dos espelhos mortos do
  RedeFlix, mantendo `webpage` apenas se nada direto responder.
- **Títulos errados no fallback/busca**: o fallback Pobreflix → StartFlix só
  aceita título normalizado equivalente e do mesmo tipo (filme/série), em vez
  de usar o primeiro resultado da busca do WordPress — *A Era do Gelo 2* não
  cai mais em *O Degelo*. A busca do StartFlix também descarta resultados sem
  relação com o título pesquisado (ex.: *A Força da Graça* não lista títulos
  aleatórios), e a chave do cache de streams foi versionada para invalidar
  opções erradas já salvas.
- **Validado no aparelho real** (LM_Q630 via ADB): Home (36 filmes + 36
  séries), busca vazia (72 itens), busca *Supernatural* → StartFlix com
  episódios/painel e abertura do player web, sem crashes nem bloqueios no
  `adb logcat`. Também validados Pobreflix (*Ajuste de Contas (2026)* e
  *Lucky Strike (2026)*) e StartFlix (*Lucky Strike (2026)*) com opções
  diretas `file` e reprodução interna com áudio, progresso e retomada por
  seek.

## 1.1.0 — 2026-12-30

> **Atenção — nova assinatura de release:** a v1.1.0 é assinada com uma
> chave nova. Quem tem a v1.0.1 instalada precisa **desinstalar a versão
> antiga antes de instalar a v1.1.0** (o Android não permite atualizar por
> cima de um APK com assinatura diferente). Seus dados locais serão apagados
> ao desinstalar; exporte um backup antes, se quiser restaurá-los depois.

- **Aviso legal**: modal obrigatório no primeiro uso (persistido) e tela
  "Aviso legal" nas Configurações; texto em `DISCLAIMER.md`.
- **Android TV / controle remoto**: detecção TV/leanback/tela grande sem touch,
  foco inicial no destaque, contorno de foco visível em cards/abas/botões,
  padding anti-overscan e cursor virtual opcional (D-pad move, OK clica;
  toggle em Configurações persistido em `virtual_cursor_enabled`).
- **Legendas e player (portado do Maou)**: suporte a legenda externa
  (`subtitleUrl` SRT/VTT/ASS/TTML), overlay Compose branco suave com contorno
  preto, fallback nativo estilizado, pausa automática ao perder foco/segundo
  plano sem auto-retomada e validação HTTPS da mídia/legenda.
- **Segurança/rede**: `UrlPolicy` com HTTPS obrigatório, allowlist por fonte,
  bloqueio de loopback/IPs privados, redirecionamentos validados salto a salto
  e leituras com limite de bytes; `network_security_config` sem cleartext,
  `allowBackup=false` e remoção do `FileProvider`.
- **Atualizações**: verificação via GitHub Releases com cache validado,
  download interno em `filesDir` com verificação SHA-256 do asset, conferência
  de pacote/assinatura e instalação via `PackageInstaller` (sem `DownloadManager`).
- **Backups/cache**: validação de fontes/URLs, sanitização de variantes
  (`pb:`/`sf:`/`tc:`), limites de tamanho (5 MB) e rejeição amigável de
  arquivos inválidos.
- **Tema claro e textos**: cores fixas escuras substituídas por cores
  semânticas do `MaterialTheme`; textos remanescentes de anime ajustados para
  filmes/séries; título "MaouMovie".
- **Diagnóstico**: logs `MaouMovie*` somente em debug (TV, fonte, player,
  legendas, ciclo de vida, update, backup) e roteiro/checklist de regressão em
  TV física em `TV_TESTING.md`.

## 1.0.1 — 2026-12-27

- Correção da Home: espaçamento entre as capas/títulos das fileiras
  (filmes e séries recentes) — antes os cards ficavam colados, sem folga
  entre um título e outro.

## 1.0.0 — 2026-12-27

- Primeiro lançamento do MaouMovie, fork do Maou adaptado para filmes e séries.
- Fontes herdadas do referência desativadas no Maou de anime:
  - **Pobreflix**: busca `/api/busca`, recentes, temporadas/episódios; player
    RedeFlixApi com fallback para abertura no navegador e suporte ao tema
    com JSON embutido/servidores diretos.
  - **StartFlix**: busca e painel por TMDB/IMDb; resolução de players diretos
    e Byse/filemoon (AES-256-GCM).
  - **TopCine**: catálogo e player por episódio resolvido via painel.
- Home com destaque e listas de filmes/séries recentes.
- Mantidos do Maou: player embutido Media3, seletor de fonte/qualidade,
  favoritos, continuar assistindo, backup/restore local e temas.
- Testado no aparelho `RQCX50879SD` (SM-A256E): home, busca, detalhe e
  reprodução no VLC via fluxo Pobreflix.
