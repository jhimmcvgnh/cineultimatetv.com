# Cine Ultimate TV

Aplicativo exclusivo para **Android TV / Google TV / TV Box**, unificando o motor nativo Android TV (Jetpack Compose TV, ExoPlayer + libmpv, controle remoto D-Pad, banners Leanback) com toda a arquitetura, identidade visual Dark-Blue Obsidian, autenticação, perfis com PIN, teste grátis de 20 dias com trava por dispositivo, banco de dados **Supabase** e pagamentos **Mercado Pago PIX** do projeto **Cine Ultimate**.

## Estrutura Unificada

- **`app/`**: Aplicativo nativo Android TV (`applicationId = com.cineultimate.tv`)
  - **Design & Tema**: Paleta **Cine Ultimate Dark-Blue Obsidian** (`#06080E`, `#0C111D`, `#131B2E`, `#2563EB`), ícones, wordmarks, splash e banners Leanback (`320x180` e `1920x1080`) para TV.
  - **Paywall & Autenticação na TV (`CineTvAuthScreen`)**:
    - Fundo animado com shader AGSL de fumaça azul-obsidiana (`CineSmokeBackground`) + cartão glassmorphism com feixes de luz.
    - **Pagamento PIX via QR Code no Celular**: gera QR Code na tela da TV para o checkout oficial (`https://cine-ultimate-app.vercel.app?session=...`) e libera a TV automaticamente via polling em tempo real (`/api/pix/session-status`).
    - **PIX Direto na TV**: permite gerar o QR Code PIX Mercado Pago diretamente na tela da TV (`/api/pix/create` + polling `/api/pix/status`).
    - **Teste Grátis de 20 Dias (1 por TV)**: trava anti-burla por fingerprint de hardware (`ANDROID_ID` + modelo/placa) sincronizada com o Supabase e bloqueio de pagamento no mesmo Gmail após expiração.
    - **Login com conta existente**: totalmente compatível com contas e perfis criados no Cine Ultimate Mobile.
  - **Perfis Multiusuário + PIN de 4 Dígitos**: até 6 perfis sincronizados na nuvem em `auth.users.user_metadata.cine_profiles` com hash SHA-256 compatível entre celular e TV.
  - **Addons Brasileiros Pré-Configurados**: catálogo `pt-BR`, FrostStream, FenixFlix (dublado/legendado) e Torrentio (Português).
- **`backend/`**: Backend serverless (Vercel + Mercado Pago PIX + Supabase) e schema SQL (`backend/supabase-schema.sql`), completamente desconectado dos repositórios antigos.

## Repositório e Atualizações Automáticas

Este projeto está conectado ao repositório exclusivo da versão TV:
`https://github.com/jhimmcvgnh/cineultimatetv.com.git`

O auto-updater embutido no app já aponta por padrão para `jhimmcvgnh/cineultimatetv.com` (com fallback em `${CINE_BACKEND_URL}/api/app/latest?platform=tv`). Para liberar uma nova atualização nas TVs, incremente `versionCode`/`versionName` em `app/build.gradle.kts`, gere o APK Release assinado com a mesma keystore e publique uma Release no GitHub com o `.apk` anexado.

## Compilar APK Android TV

```bash
cd cine-ultimate-tv
.\gradlew.bat :app:assembleFullDebug
```

O APK gerado estará em `app/build/outputs/apk/full/debug/`.

## Direitos Autorais e Autoria

**Cine Ultimate TV**  
Copyright © 2026 **jimdev**. Todos os direitos reservados.  
Consulte o arquivo [COPYRIGHT](COPYRIGHT) para atribuições e licenças de bibliotecas de terceiros incluídas.
