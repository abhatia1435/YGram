"""Scan release changes without printing private content. Python 3.9+."""
import re
import subprocess
import sys


def git(*args):
    return subprocess.check_output(["git", *args])


denied = re.compile(
    r"(?i)(?:^|/)(?:\.env(?:\..*)?|local\.properties|ygram\.properties|"
    r"google-services\.json|service-account[^/]*\.json|.*\.(?:dpapi|jks|keystore|p12|session|apk|aab|log|pem|key))$"
)
private = re.compile(
    rb"(?i)(?:[a-z]:[\\/]+users[\\/]+[a-z0-9_.-]+|/(?:home|Users)/[a-z0-9_.-]+/|"
    rb"t\.me/(?:c/\d+|\+[a-z0-9_-]{8,})|[\w.+-]+@(?:gmail|outlook|hotmail|yahoo)\.com|"
    rb"\b\d{7,}:[a-z0-9_-]{30,}|gh[pors]_[a-z0-9]{30,}|github_pat_[a-z0-9_]{30,}|"
    rb"-----BEGIN [A-Z ]*PRIVATE KEY-----|AIza[a-z0-9_-]{35}|"
    rb"(?:api_hash|bot_token|signing_password)\s*[:=]\s*['\"]?[a-z0-9_-]{16,})"
)


def check(before, after):
    changes = git("diff", "--name-only", "-z", "--no-renames", "--diff-filter=AMT", before, after)
    bad = 0
    for raw in changes.split(b"\0"):
        if not raw:
            continue
        name = raw.decode("utf-8")
        if denied.search(name):
            bad += 1
            continue
        patch = git("diff", "--no-ext-diff", "--no-textconv", "--no-renames", "-U0",
                    before, after, "--", ":(literal)" + name)
        if any(line.startswith(b"+") and private.search(line) for line in patch.splitlines()):
            bad += 1
    if bad:
        sys.exit(f"Privacy review required for {bad} files. Check the diff locally.")


if __name__ == "__main__":
    base, tip = sys.argv[1:]
    for commit in git("rev-list", base + ".." + tip).splitlines():
        rev = commit.decode()
        if private.search(git("show", "-s", "--format=%ae%n%ce%n%B", rev)):
            sys.exit("Check commit email and message. Use a GitHub no-reply address.")
        check(rev + "^1", rev)
    print("Public change checks passed. Review media and release notes separately.")

