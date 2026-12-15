# Credits and component provenance

YGram builds on [Telegram for Android](https://github.com/TelegramMessenger/Telegram-Android). Preserve [the upstream license](../LICENSE), copyright headers, applicable GPL terms, third-party notices and corresponding source availability when distributing builds. The baseline and exact dependency pins are in [UPSTREAM.md](UPSTREAM.md).

Thanks to Fahad Ali Javed and [XGram](https://github.com/fahadalijaved/XGram) for the original inspiration and engineering ideas around agent guidance, incremental validation, upstream review and artifact verification. YGram uses the official Telegram Android architecture. Phase 0 imports no XGram implementation.

| Inherited component | Origin and licensing reference |
| --- | --- |
| Media3 | [Telegram's included fork](https://github.com/Arseny271/media), Apache 2.0 and module notices |
| WebRTC | [Pinned fork](https://github.com/ali-fareed/webrtc), BSD-style license and third-party notices |
| FFmpeg | [FFmpeg](https://github.com/FFmpeg/FFmpeg), configuration-dependent LGPL/GPL terms |
| SQLite | [SQLite](https://github.com/sqlite/sqlite), public domain dedication |
| Other native and Java dependencies | [.gitmodules](../.gitmodules), Gradle declarations and component-local LICENSE/COPYING/NOTICE files |

Before distribution audit the actual bundled binaries, build flags, notices, artwork and source obligations. Before importing another fork's code record the source revision, changed files, license compatibility and credit here. Preserve [Telegram API terms](https://core.telegram.org/api/terms) and the unofficial-client disclosure.
