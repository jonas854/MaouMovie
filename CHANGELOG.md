# Changelog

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
