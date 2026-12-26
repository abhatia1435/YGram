# What YGram adds to the Telegram Android base

This list describes YGram’s changes relative to its pinned upstream revision. It is not a comparison against every current Telegram client.

| Area | YGram changes |
| --- | --- |
| Interface | Choose Material 3 Expressive or the classic Telegram interface. Both follow your Telegram palette. Shaped archive avatars use matching foreground and background outlines. |
| Settings | Settings → YGram Settings (under Chat Settings in 0.1.0) collects the same controls available in context, including Message menu and its reorder page. Support offers release notes, privacy limitations, a public issue link and an opt-in diagnostic preview. |
| Navigation | Profile account swipes with section retention, separate Profile circle, selectable default/Saved/Starred/Activity shortcut, filled icons and restart confirmation. |
| Chats | Optional solid tab tags, sticker size and fading times, message seconds, download progress, hidden Stories and playback preferences. |
| Messages | Configurable message menu, voice review, save shortcut, photo copy and edit, selection tools, quick multi-forwarding and a hide-sender default. |
| Library | Native Saved view in the bottom bar with a pencil. Local Starred references, categories, five pins, source navigation and a timestamp marker. |
| Experimental | Activity, Starred and timed photos are opt-in. Dismissing activity clears local indicators only. Timed photos can be toggled without restarting. Tab changes require confirmation and a restart. |
| Activity | Recent cached mentions, replies and reactions. Filter by type, chat or unread status. No separate history service. |
| Branding | Layered Y, solid and frosted versions, custom Nox sky, monochrome notifications and themed icons. |
| Identity and privacy | Local number masking, copyable IDs, confirmation before calls, searchable controls and optional flat styling. |
| Media | WhatsApp sticker transfer, GIF-to-sticker sending, owned pack editing, cutout and best-effort photo deletion in groups and channels. |
| Export | Filtered ZIP with HTML, JSON and eligible media. Date, sender and text controls, background progress and cancellation. |
| Moderation | Removed Users shortcut and selection, one bot across multiple eligible chats with role review. |

## What changes after 0.1.0

Open **Settings → YGram Settings**. You can still reach the same page through Chat Settings.

| Where | What to try |
| --- | --- |
| Interface style | Pick Material 3 Expressive for solid navigation, shaped tabs, title accents and larger switches. A restart applies the change. |
| Chats title | Use Telegram, YGram or a custom title. The launcher name stays the same. |
| Appearance | Adjust GIF size separately from stickers. Disable Extra haptics for stock feedback. |
| Attachments | Hide the camera tile to start with the photo grid. In supported chats the bottom strip keeps a camera shortcut. |
| Chat menu | Find Export chat just above More in eligible conversations. Open More for date navigation. Hold the floating history arrow for the date picker. |
| Messages | Hold a link image to inspect it. Set outgoing double taps to Reply. |
| Sharing | Pin Quick Forward destinations or select Android sharing suggestions separately. Android chooses which suggestions to show. |
| Library | Jump to Starred from its confirmation. Pull to refresh Activity and include more cached chats. Activity starts off. |
| Export | Search for senders as you type. Select eligible chats to export in sequence. Review each unencrypted archive before sharing it. |
| Group management | Select eligible members for removal or search destinations when adding a bot. Review every destination and the requested rights before confirming. |

[Changelog by version](../CHANGELOG.md) · [Code map](FEATURE_MAP.md) · [Privacy limits](PRIVACY_REVIEW.md)
