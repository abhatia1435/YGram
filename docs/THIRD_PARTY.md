# Credits and component provenance

YGram builds on [Telegram for Android](https://github.com/TelegramMessenger/Telegram-Android). Preserve [the upstream license](../LICENSE), copyright headers, applicable GPL terms, third-party notices and corresponding source availability when distributing builds. The baseline and exact dependency pins are in [UPSTREAM.md](UPSTREAM.md).

Thanks to Fahad Ali Javed and [XGram](https://github.com/fahadalijaved/XGram) for the original inspiration and engineering ideas around agent guidance, incremental validation, upstream review and artifact verification. YGram uses the official Telegram Android architecture. Phase 0 imports no XGram implementation.

Alpha 10.1 adapted four [XGram](https://github.com/fahadalijaved/XGram) WhatsApp sticker export classes in [ui/ygram/wa](../TMessagesProj/src/main/java/org/telegram/ui/ygram/wa). XgramWaAnimatedWebp, XgramWaStickerImages, XgramWaStickerProvider and XgramWaStickerStore retain their GPL-3.0-or-later notices. Preserve these notices and review changes when syncing.

Alpha.6 follows Fahad Ali Javed’s XGram [Profile gesture](https://github.com/fahadalijaved/XGram/commit/1a2b07f2118874beee7de664c07e706cbf435108), [section retention](https://github.com/fahadalijaved/XGram/commit/b8b92aa9182178ec0f5c016b72e6f2d5419d32d3) and [chat export flow](https://github.com/fahadalijaved/XGram/blob/main/app/src/main/java/com/fahadali/xgram/export/XgramExport.java). YGram implements these using Telegram Android’s own tab, account, history and download APIs and a local streaming archive writer. No TDLib or additional service is required.

Alpha.5 uses Telegram Android's existing settings cells, call confirmation dialog and locale formatters. Product references include [XGram](https://github.com/fahadalijaved/XGram), [Nekogram](https://github.com/Nekogram/Nekogram), [Telegram X](https://github.com/TGX-Android/Telegram-X) and [exteraGram](https://github.com/exteraSquad/exteraGram). The six device preferences use YGram implementations.

| Inherited component | Origin and licensing reference |
| --- | --- |
| Media3 | [Telegram's included fork](https://github.com/Arseny271/media), Apache 2.0 and module notices |
| WebRTC | [Pinned fork](https://github.com/ali-fareed/webrtc), BSD-style license and third-party notices |
| FFmpeg | [FFmpeg](https://github.com/FFmpeg/FFmpeg), configuration-dependent LGPL/GPL terms |
| SQLite | [SQLite](https://github.com/sqlite/sqlite), public domain dedication |
| Other native and Java dependencies | [.gitmodules](../.gitmodules), Gradle declarations and component-local LICENSE/COPYING/NOTICE files |

Before distribution audit the actual bundled binaries, build flags, notices, artwork and source obligations. Before importing another fork's code record the source revision, changed files, license compatibility and credit here. Preserve [Telegram API terms](https://core.telegram.org/api/terms) and the unofficial-client disclosure.

## Interface styles

- [Google Sans Flex](../TMessagesProj/src/main/assets/fonts/GoogleSansFlex-OFL.txt) is distributed under the SIL Open Font License. See [trademark information](../TMessagesProj/src/main/assets/fonts/GoogleSansFlex-TRADEMARKS.md).
- Material controls reference [Material Components for Android](https://github.com/material-components/material-components-android).
