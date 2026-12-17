#!/usr/bin/env python3
"""Append one compact JSON line per verification run to a stable audit trail.

Usage: verify-audit.py <tier> <status> <duration_seconds> <detail>
Tier: FAST | INTEGRATION | RELEASE. Status: PASS | FAIL | SKIP | PARTIAL.

The audit trail is version-independent: every run records the application
version read from app/build.gradle.kts, the Git commit, timestamp, suite/tier,
status, duration and source/tool fingerprints as data. Override the destination
with GOULD_AUDIT_FILE for an investigation if needed.
"""
import datetime
import hashlib
import json
import os
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DEFAULT_AUDIT = "docs/verification/verification-audit.jsonl"


def stable_requested() -> bool:
    """Detect the stable flag from env injection or local gradle.properties."""
    for key in ("GOLDBERG_STABLE", "ORG_GRADLE_PROJECT_goldbergStable", "GOULD_STABLE"):
        if os.environ.get(key, "").strip().lower() == "true":
            return True
    props = ROOT / "gradle.properties"
    if props.is_file():
        if re.search(r"(?m)^\s*goldbergStable\s*=\s*true\s*$", props.read_text(encoding="utf-8")):
            return True
    return False


def app_version() -> tuple[str, int | None]:
    """Read versionCode and the configured (dev/stable) versionName from one source."""
    text = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    code_match = re.search(r"\bversionCode\s*=\s*(\d+)", text)
    name_match = re.search(
        r'versionName\s*=\s*if\s*\([^\n]*goldbergStable[^\n]*\)\s*"([^"]+)"\s*else\s*"([^"]+)"',
        text,
    )
    if name_match:
        name = name_match.group(1) if stable_requested() else name_match.group(2)
    else:
        simple = re.search(r'versionName\s*=\s*"([^"]+)"', text)
        name = simple.group(1) if simple else "unknown"
    return name, int(code_match.group(1)) if code_match else None


def fingerprint(pathspecs):
    paths = sorted(set(subprocess.check_output(
        ["git", "ls-files", "--cached", "--others", "--exclude-standard", "--", *pathspecs],
        cwd=ROOT, text=True).splitlines()))
    digest = hashlib.sha256()
    count = 0
    for name in paths:
        path = ROOT / name
        if path.is_file():
            digest.update(name.encode() + b"\0" + hashlib.sha256(path.read_bytes()).digest())
            count += 1
    return digest.hexdigest(), count


def main() -> int:
    if len(sys.argv) != 5:
        print(__doc__, file=sys.stderr)
        return 2
    tier, status, duration, detail = sys.argv[1:5]
    if tier not in {"FAST", "INTEGRATION", "RELEASE"}:
        print(f"Unknown tier: {tier}", file=sys.stderr)
        return 2
    if status not in {"PASS", "FAIL", "SKIP", "PARTIAL"}:
        print(f"Unknown status: {status}", file=sys.stderr)
        return 2
    audit = Path(os.environ.get("GOULD_AUDIT_FILE", DEFAULT_AUDIT))
    if not audit.is_absolute():
        audit = ROOT / audit
    sha = subprocess.check_output(["git", "rev-parse", "--short", "HEAD"], cwd=ROOT, text=True).strip()
    dirty = bool(subprocess.check_output(["git", "status", "--porcelain"], cwd=ROOT, text=True).strip())
    source_sha, source_files = fingerprint([
        "app/src/main", "app/src/androidTest", "app/schemas", "app/build.gradle.kts",
        "app/proguard-rules.pro", "activity-domain", "build.gradle.kts",
        "settings.gradle.kts", "gradle.properties", "gradle", "gradlew", "gradlew.bat",
    ])
    tools_sha, _ = fingerprint([
        "scripts/verify-*.sh", "scripts/verify-audit.py", "scripts/check_static.sh",
        "scripts/check_*.py", "scripts/audit_*_catalogue.py", "scripts/test_*.py",
        "scripts/gradle-lock.sh", "scripts/build-optimized-local.sh",
    ])
    version_name, version_code = app_version()
    entry = {
        "time": datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds"),
        "tier": tier,
        "status": status,
        "seconds": int(duration),
        "app_version": version_name,
        "version_code": version_code,
        "commit": sha + ("-dirty" if dirty else ""),
        "detail": detail,
        "source_sha256": source_sha,
        "source_files": source_files,
        "verification_tools_sha256": tools_sha,
    }
    audit.parent.mkdir(parents=True, exist_ok=True)
    with audit.open("a", encoding="utf-8") as handle:
        handle.write(json.dumps(entry, ensure_ascii=True) + "\n")
    print(f"audit: {audit.relative_to(ROOT)} <- {entry['time']} {tier} {status} {duration}s "
          f"@ v{version_name} ({version_code}) {entry['commit']}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
