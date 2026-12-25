# Contributing

Start with [BUILD.md](docs/BUILD.md), [TESTING.md](docs/TESTING.md) and the [code map](docs/ARCHITECTURE.md). Discuss larger changes before implementation.

Use short-lived feature, fix or maintenance branches from master. Keep commits scoped to one change. Target abhatia1435/YGram:master. Preserve upstream history, formatting, namespace and licensing. Include provenance for imported code. Keep future enhancements optional and document integration points.

Run the smallest applicable regression checks, then the affected build. Include the variant, ABI, test outcomes and pending manual checks in the PR. Redact screenshots and logs. Report security issues through [the security process](SECURITY.md).

## Public change checks

Use a GitHub no-reply address and review the complete branch before pushing. Run the following after fetching the public base.

~~~sh
python3 scripts/check-public.py origin/master HEAD
~~~

Check media and attachment metadata separately. Use anonymized examples and keep local settings, private infrastructure, device identifiers, account data and raw test evidence out of public commits, reports and releases. Automated checks only catch a subset of these.
