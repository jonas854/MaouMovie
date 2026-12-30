<p align="center"><img src="docs/assets/maoumovie-icon.png" alt="MaouMovie" width="120" height="120"></p>

# MaouMovie

App Android para acompanhar e reproduzir **filmes e séries** em um player
embutido, com catálogo de fontes públicas de terceiros (**Pobreflix**,
**StartFlix** e **TopCine**), favoritos, histórico de reprodução e backup local.

O app não hospeda nem distribui conteúdo; consulte o
[aviso legal](DISCLAIMER.md).

## Novidades da v1.1.0

- **Android TV e controle remoto**: detecção de TV/leanback, foco D-pad com
  contorno visível, padding anti-overscan e **cursor virtual** opcional
  (ative/desative em Configurações).
- **Legendas externas**: suporte a SRT, VTT, ASS e TTML com estilização
  legível, pausa automática ao perder foco/segundo plano e validação de URLs.
- **Segurança e privacidade**: HTTPS obrigatório, allowlist de hosts por
  fonte, bloqueio de IPs privados/loopback, validação de redirecionamentos,
  `allowBackup=false`, backups/caches sanitizados e atualização interna com
  verificação SHA-256 e assinatura do pacote.
- **Aviso legal** exibido no primeiro uso e acessível em Configurações.

## Download e instalação

1. Baixe o APK da [última release](https://github.com/jonas854/MaouMovie/releases/latest)
   (assets `MaouMovie-<versão>.apk` e `MaouMovie-<versão>.apk.sha256`).
2. Permita a instalação de fontes desconhecidas para o navegador/gerenciador
   de arquivos, se o Android solicitar, e instale o APK.
3. Opcional: confira o checksum com
   `sha256sum MaouMovie-<versão>.apk` antes de instalar.

> **Atualização da v1.0.1 para a v1.1.0:** a v1.1.0 usa uma **nova assinatura
> de release**. Desinstale a v1.0.1 antes de instalar a v1.1.0 — o Android não
> permite atualizar por cima de um APK com assinatura diferente. Exporte um
> backup em Configurações antes de desinstalar, se quiser restaurar os dados
> depois.

## Recursos

- Home com destaque e listas de filmes/séries recentes.
- Busca nas fontes Pobreflix, StartFlix e TopCine, com aviso por fonte em caso
  de falha.
- Detalhe com temporadas/áudios, episódios, favoritos e continuar assistindo.
- Player embutido (Media3/ExoPlayer) com seletor de fonte/qualidade, opção de
  abrir em player externo e legendas externas.
- Backup/restore local em JSON, tema claro/escuro e verificação de
  atualizações pelo GitHub Releases deste repositório.
- Aviso legal no primeiro uso e documentação em [DISCLAIMER.md](DISCLAIMER.md).
- Suporte a Android TV/controle remoto e cursor virtual opcional; roteiro de
  validação em [TV_TESTING.md](TV_TESTING.md).

## Compilação

Requisitos: JDK 17+ e Android SDK (compileSdk 35). O projeto usa o Gradle
Wrapper ou uma instalação compatível do Gradle (8.9+).

```bash
# Build de desenvolvimento
./gradlew --no-daemon assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk

# Build de release sem assinatura (fallback local)
./gradlew --no-daemon assembleRelease
# APK: app/build/outputs/apk/release/app-release-unsigned.apk
```

Para gerar um release **assinado** localmente, informe as variáveis de
ambiente (nunca versione o keystore nem as senhas):

```bash
export KEYSTORE_PATH=/caminho/para/maomovie-release.jks
export KEYSTORE_PASSWORD='...'
export KEY_ALIAS=maomovie
export KEY_PASSWORD='...'
./gradlew --no-daemon assembleRelease
```

Sem essas variáveis, o build de release gera um APK unsigned e não deve ser
publicado.

> **Assinatura:** o APK oficial de release (`MaouMovie-<versão>.apk`, nas
> GitHub Releases) é compilado e assinado pelo GitHub Actions. Builds debug
> locais (`assembleDebug`) usam a keystore de debug padrão do Android SDK,
> separada da assinatura de release.

## Release (GitHub Actions)

O workflow [`.github/workflows/release.yml`](.github/workflows/release.yml) é
disparado pelo push de uma tag `vX.Y.Z` (ou manualmente por
`workflow_dispatch`). Ele:

1. decodifica o keystore do secret `KEYSTORE_BASE64` em arquivo temporário no
   runner;
2. compila o release assinado com `KEYSTORE_PASSWORD`, `KEY_ALIAS` e
   `KEY_PASSWORD`;
3. valida a assinatura com `apksigner`;
4. gera `MaouMovie-<versão>.apk` e `MaouMovie-<versão>.apk.sha256`;
5. publica a GitHub Release com as notas extraídas do `CHANGELOG.md`.

```bash
git tag -a vX.Y.Z -m "MaouMovie X.Y.Z"
git push origin vX.Y.Z
```

Os secrets ficam somente no GitHub Actions; nenhum keystore ou senha é
versionado. O `.gitignore` bloqueia `*.jks`, `*.keystore`, `*.b64`,
`keystore.properties`, `.keystore_tmp/`, `*.apk`, caches e arquivos locais.

## Estrutura

```
app/src/main/java/com/jonas/maomovie/
├── MainActivity.kt          # telas principais (buscar, detalhe, favoritos, mais)
├── HomeScreen.kt            # home de filmes/séries recentes
├── EmbeddedPlayerScreen.kt  # player Media3 embutido e legendas
├── TvSupport.kt / TvCursor.kt
├── UrlPolicy.kt / UpdateChecker.kt
├── CacheStore.kt / MaouDatabase.kt / Store.kt
└── source/
    ├── MovieSources.kt      # Pobreflix, StartFlix, TopCine (+ Byse)
    ├── Sources.kt           # dispatcher das fontes
    └── StreamModels.kt
```

As fontes são consultadas em tempo de execução nos sites públicos; se um
espelho mudar de domínio, atualize a constante `base`/`mirrors` em
`source/MovieSources.kt` e a allowlist correspondente em `UrlPolicy.kt`.

Logs de diagnóstico existem somente em builds debug (`adb logcat`, tags
`MaouMovie*`); veja comandos e checklist em [TV_TESTING.md](TV_TESTING.md).

## Documentação

- [CHANGELOG.md](CHANGELOG.md) — histórico de versões.
- [DISCLAIMER.md](DISCLAIMER.md) — aviso legal e remoção de referências.
- [TV_TESTING.md](TV_TESTING.md) — roteiro de QA para Android TV e logs debug.

## Licença

Uso pessoal/não comercial. Este app não hospeda nem distribui conteúdo:
apenas resolve, em tempo de execução, links de fontes públicas de terceiros.
Todo o conteúdo pertence aos seus respectivos detentores. Leia também o
[DISCLAIMER.md](DISCLAIMER.md).
