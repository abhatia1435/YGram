# Security

Report vulnerabilities privately to the maintainer through GitHub private vulnerability reporting when available. If unavailable, request a private contact route without posting exploit details or sensitive data in a public issue.

- Keep Telegram API values, Firebase client files, signing material, passwords, bot tokens, sessions and private messages outside version control. Use the ignored paths described in [BUILD.md](docs/BUILD.md). Never provide credentials in chat or issue reports.
- Client configuration can be extracted from APKs. Keep authenticated development artifacts private. Avoid verbose logs, build scans or uploading caches from functional builds. If material leaks, stop distribution, revoke or rotate affected credentials where possible, and notify the maintainer privately.
- Public validation uses placeholder inputs and read-only repository access. No untrusted source may run with owner credentials. Avoid pull_request_target for builds. Review actions and pin them by commit.
- Reserve TELEGRAM_API_ID, TELEGRAM_API_HASH and FIREBASE_GOOGLE_SERVICES_JSON for a future owner-reviewed trusted build. Only configure them after a protected workflow is approved. Never log the JSON, create service-account keys or grant backend access for this client.
- Preserve message privacy, Telegram interoperability and protected content. No new telemetry, analytics, crash reporting, paid services or third-party AI processing of user content.
