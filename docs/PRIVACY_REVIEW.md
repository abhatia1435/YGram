# YGram privacy review

Local Activity acknowledgements, timed-photo jobs, sticker reuse and the beta backup configuration require device checks.

## Release safeguards

- Admin mode starts with the minimum role. Full grants require an additional confirmation. Basic groups only have a single administrator role.
- A participating account can run one guarded batch at a time with up to 25 moderation targets. Reports of server waits hold further guarded actions. Restriction errors without a duration pause those tools locally for at least 24 hours. This does not determine Telegram account status.
- Exports stop at 500 history pages or 2 GiB of media. Protected content stays excluded. Activity dismissal clears loaded local entries. Timed deletion still depends on server acknowledgement and may fail.
- The branded manifest disables Android backup. Test device transfer separately. See the [pending checklist](TESTING.md).

## Scope

Updated December 18, 2026. This is a source and data-flow review of YGram additions. It cannot establish future account standing or certify every dependency.

**Most important decisions**

1. Treat exports, clipboard copies and inter-app sticker transfers as disclosures. Export ZIPs are readable outside the app and can survive logout. Never include them in bug reports.
2. Admin grants and bulk unbans change server state. Review destinations and permissions before confirming. Use disposable groups for QA. An interrupted batch can leave some changes applied.
3. Keep read, presence, typing, expiry and official sponsored messages intact. An experimental switch cannot override the [API terms](https://core.telegram.org/api/terms). Do not implement ghost mode. Keep chat ingestion by AI on hold under the [content terms](https://telegram.org/tos/content-licensing).
4. Prefer the minimum bot role outside tests. The earlier full-rights default was retired for the Alpha 1 candidate.

## Data handling

| Feature | Data and boundaries | Remaining verification |
| --- | --- | --- |
| Saved and Starred | Saved uses Telegram cloud history. Stars keep local references and categories. The timestamp marker reads the account's existing preference keys. | Switch accounts and log out on a test account. Verify the marker clears after removal or revoked access. |
| Activity | Reads recent cache entries while visible. No separate event database or server backfill. Excludes encrypted, restricted, timed, paid and spoiler previews. Opening an original uses normal Telegram chat behavior. | Verify an unopened activity does not mark a message read. Test revoked access, deletion and account switch. Cached data can be stale while offline. |
| Account transition | Temporary in-memory frame, bounded to 4 MiB. Secure windows, passcode and reduced-motion guards. Settings adds a contrast fade. | Test interruption, background and secure-window fallback. |
| Quick forwarding | User selects recipients and sends using Telegram's share sheet. Hide sender changes attribution, not the contents or identifying text in a message. | Verify restrictions, albums, polls and sender overrides on a private fixture. |
| WhatsApp packs | User initiates sharing with the chosen app. The provider grants access to pack metadata and sticker assets. Pack or publisher names can identify the user. | Check provider permissions, cancellation and retained files on both apps. |
| GIF stickers and packs | Sending a converted sticker sends content to the chosen chat. Adding it to an owned pack is separate. If there is no regular pack, Create makes a shareable server-side set. Its link includes a timestamp, no handle or account ID. Stale documents can require one original-message fetch. | Test no-pack, full-pack, duplicate, expired reference and revoked-message paths. Never add private imagery to a shareable set without permission. |
| Cutout | Editor output saved to shared storage can be accessible to other apps. | Check exported copies and cleanup after failure. |
| Group and channel photo timer | Local best-effort deletion request after sending. There is no guaranteed server schedule or one-view control. Offline, stopped and permission-loss cases can leave the photo visible. | Confirm on a second device. Use ordinary private view-once when appropriate. |
| Bulk bot and Removed Users actions | Foreground Telegram requests with explicit confirmation. Existing channel admins and banned participants are skipped by the bot picker. Reviewed rights are checked again. Stop affects remaining operations. | No live grants or unbans during engineering checks. Confirm rejection, partial completion, permission changes, server limits and cancellation in disposable chats. |
| Startup timing | Debug log tag YGramBoot records phase names and elapsed milliseconds. It contains no account IDs, message content or tokens. | Keep device logs private. Limit collection to the timing tag and remove diagnostic probes after the performance investigation. |

## Other features

Reviewed December 17, 2026. Scope covers YGram’s additions through Alpha 9, their settings, data paths and the Android debug build. This is a source review. Device behavior, server enforcement, account standing and production distribution remain unverified.

## Boundaries

Telegram requires clients to preserve core behavior, including message expiry, read status, presence, typing and official sponsored messages. Clients must identify their use of Telegram, use their own API ID and avoid official branding. See [Telegram API terms](https://core.telegram.org/api/terms). The [service terms](https://telegram.org/tos) and [content terms](https://telegram.org/tos/content-licensing) also apply. Experimental switches do not exempt a feature from these rules.

| Feature | Data and behavior | Review outcome and remaining check |
| --- | --- | --- |
| Identity, launcher and intro | Separate application ID, Y logo, independent client disclosure and owner-supplied private build inputs | Verify the owner controls the API registration. Keep the Telegram API disclosure prominent in onboarding and any future store listing. Keep credentials and signing files outside source control. |
| Profile switch, hint, navigation and section retention | Uses Telegram account switching and carries the section. Bottom bar choices are device-wide. Saved opens the selected account's own dialog. | Retest a cancelled drag, multiple quick switches, Back and opening the composer. Check that the other account's draft, avatar and unread state never appear. |
| Glass, themes, settings search, icons, sticker size, timestamps, progress, seconds and Hide Stories | Local presentation preferences. The hide switch changes the strip. Spoiler blur and story view receipts must remain intact. | Check contrast and accessibility. Verify protected media and the unread state with live Stories. |
| Startup, playback, voice autoplay, greeting taps and channel pull | Local lifecycle, display and playback controls. Empty slots may initialize on login. | Check background delivery to signed-in accounts, adding another account, playback controls and ordinary message reads. Never suppress Telegram presence or receipts. |
| Profile phone, IDs and call confirmation | Number masking is local. Revealing, copying and making a call are separate actions. IDs and numbers copied to the OS clipboard may outlive the screen. | Verify both phone menus and automatic masking after leaving. Never assume masking changes Telegram's server privacy settings. Use a consenting contact and cancel a call. |
| Voice review and Saved Messages | The user can discard a voice draft. Saving forwards an eligible message to the user's cloud account. | Check explicit send once, cancellation and that the account is unchanged. Distinguish cloud saves from local stars. |
| Starred Messages, categories and five pins | Per-account private preferences hold references, timestamps, category strings and pin keys. A visible page can retain up to 20 resolved previews in screen memory. Opening an original uses ordinary chat navigation. | Fetches use Telegram methods. Recheck restrictions and clear invalid previews on refresh, deletion, edits and known access changes. The account preferences clear on logout. Metadata can remain until unstar or logout. Check offline access and revocation on a disposable account. |
| Message menu, selection, photo copy, editor and preview expansion | Explicit clipboard transfers can expose content to other apps. A held preview can request media. Check eligibility in the viewer and at copy completion. | Private chat tools and preview expansion have controls in Chat Settings → Experimental. Check tools off from inside and outside chats, protected channels, secret chats, expiring and paid messages. Do not bypass saving restrictions. |
| Chat export | User-triggered single-chat history and media. Checks source restrictions, owner, cancellation and account changes. The foreground notification uses progress. ZIP files in Downloads or a selected provider are unencrypted. Names can identify a chat. | Highest exposure in this batch. Keep private exports behind Private chat tools. Test only with permission. Check revocation, stop on server limits, cleanup after cancellation, and process death. Never attach archives to reports. Exported files remain after logout. |

## Before distribution

- The exporter pages through normal history or replies. It does not implement Telegram's dedicated [Takeout API](https://core.telegram.org/api/takeout). Review that path before expanding export scale. Do not automate collection, scrape public channels or retry through server limits.
- The debug APK is for trusted devices. The inherited BackupAgent registers saved login token preferences. Check backup and device transfer behavior before distribution. Keep APKs local and revoke unfamiliar USB debugging authorizations.
- The owner should review the private tools default for wider distribution. Alpha 9 preserves the existing preference and default. The switch cannot authorize copying content that Telegram restricts.
- Exclude ghost mode and bypasses for Premium, expiry or protected material. Keep AI processing out until a separate consent and licensing review. Require explicit review for bulk operations and stop on server limits. Keep unattended actions excluded.
- No new analytics or external AI calls were added. This review does not certify the upstream client, every SDK or Telegram's enforcement decisions. There is no guarantee against account restrictions.
