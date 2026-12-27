# UrbanMind Pulse · 0.1.0

Player local Android, em português brasileiro, com interface nativa escura, verde-lima e violeta. Sem anúncios, conta, acesso à internet ou música incluída.

## Instalação do APK de teste
1. Transfira o APK para o dispositivo Android 8.0 (API 26) ou superior.
2. Abra o arquivo e, se o Android solicitar, permita temporariamente instalar aplicativos dessa fonte específica. Volte à tela e confirme.
3. Toque em **+ Pasta** e escolha um diretório de músicas pelo seletor do Android. O aplicativo indexa subpastas, título, álbum, artista e duração quando disponíveis.
4. Abra uma música na Biblioteca; use Agora para navegar e Equalizador para ajustar o áudio.

O Android pode impedir acesso à raiz do armazenamento e a algumas pastas do sistema. Escolha uma pasta de música específica. O aplicativo não envia seus arquivos para a internet. A disponibilidade de codecs e equalizador depende do aparelho. Não inclui reprodução online, letras, playlists personalizadas ou integração com serviços de streaming.

## Compilar
Abra a pasta no Android Studio, com JDK 17, Android SDK 35 e Build Tools 35 instalados. O projeto Gradle usa AGP 8.7.3 e Gradle 8.9. Também é possível executar `gradle :app:assembleDebug` com esses pré-requisitos. O APK ficará em `app/build/outputs/apk/debug/app-debug.apk`. O workflow GitHub Actions incluído compila o APK de teste.

O aplicativo utiliza Java e SDK Android nativo (MediaPlayer, MediaSession, Equalizer, Storage Access Framework). Não há dependências de bibliotecas de terceiros no runtime.

## Checklist de teste em dispositivo
- Abrir aplicativo e conceder acesso somente à pasta escolhida.
- Indexar MP3, FLAC, WAV e M4A de teste; confirmar pesquisa e agrupamento.
- Reproduzir, pausar, parar, avançar, voltar, buscar posição.
- Alternar aleatório, repetir tudo e repetir faixa.
- Bloquear tela e usar controles de notificação.
- Retirar fone de ouvido: a reprodução deve pausar.
- Alternar presets e mexer nas bandas do equalizador quando suportadas.
- Fechar e abrir o app: confirmar biblioteca preservada.
- Verificar interrupção por outro app, arquivos removidos e arquivos inválidos.

Versão experimental; não é uma publicação na Play Store. O APK de teste usa uma chave de depuração. Uma versão pública deverá ter assinatura de lançamento persistente e testes em múltiplos aparelhos.

## Download
A versão de teste está disponível em [GitHub Releases](https://github.com/rhccarmo21/urbanmind-pulse/releases).
APK experimental, compatível com Android 8.0 ou superior. A assinatura foi validada; os testes de execução em dispositivo físico ainda estão pendentes.

## English
UrbanMind Pulse is a lightweight native offline Android music player by UrbanMind AI Labs. It scans user-selected folders, groups tracks by artist, album and folder, offers search, shuffle and repeat, and includes playback controls, background playback and an Android audio equalizer. Codec and equalizer support depend on the device. No internet permission, advertising, account or bundled music. This is an experimental build.
