#!/usr/bin/env python3
"""Lightweight CI guardrails for Finora (RNF-10 / CA-10).

Checks:
1. No sensitive files tracked in git (.env, credentials, private keys).
2. No leaked secrets or sensitive VITE_* variables in tracked files.
3. Backend: no JPA/Hibernate in pom.xml and pure domain without Spring/Jakarta/SQL imports.
4. Frontend: no explicit `any`, `dangerouslySetInnerHTML`, `innerHTML`, `@ts-ignore`,
   `@ts-nocheck`, or `localStorage` in production source files.
"""

from __future__ import annotations

from dataclasses import dataclass
from pathlib import Path
import re
import subprocess
import sys

SENSITIVE_BASENAMES = frozenset({"credentials.json", "token.json"})
SENSITIVE_EXTENSIONS = frozenset({".pem", ".key", ".p12", ".jks"})
SKIP_SECRET_SCAN_BASENAMES = frozenset({"package-lock.json"})

SECRET_PATTERNS: tuple[tuple[str, re.Pattern[str]], ...] = (
    ("private-key", re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----")),
    ("aws-access-key", re.compile(r"\bAKIA[0-9A-Z]{16}\b")),
    ("github-token", re.compile(r"\b(?:ghp_[A-Za-z0-9]{36}|github_pat_[A-Za-z0-9_]{22,})\b")),
    ("google-api-key", re.compile(r"\bAIza[0-9A-Za-z_-]{35}\b")),
    ("slack-token", re.compile(r"\bxox[baprs]-[0-9A-Za-z-]{10,}\b")),
    (
        "sensitive-vite-env",
        re.compile(r"\bVITE_[A-Z0-9_]*(?:SECRET|TOKEN|PASSWORD|PRIVATE_KEY|API_KEY)\b"),
    ),
)

FORBIDDEN_BACKEND_POM_TOKENS = (
    "spring-boot-starter-data-jpa",
    "org.hibernate",
    "jakarta.persistence",
    "javax.persistence",
)

FORBIDDEN_DOMAIN_IMPORT = re.compile(
    r"^\s*import\s+(?:org\.springframework\.|jakarta\.|java\.sql\.|javax\.sql\.)"
)

FRONTEND_COMMENT_DIRECTIVES: tuple[tuple[str, re.Pattern[str]], ...] = (
    ("ts-ignore", re.compile(r"(?://|/\*)\s*@ts-ignore\b")),
    ("ts-nocheck", re.compile(r"(?://|/\*)\s*@ts-nocheck\b")),
)

FRONTEND_CODE_PATTERNS: tuple[tuple[str, re.Pattern[str]], ...] = (
    ("dangerouslySetInnerHTML", re.compile(r"\bdangerouslySetInnerHTML\b")),
    ("innerHTML", re.compile(r"\.\s*innerHTML\b")),
    ("no-explicit-any", re.compile(r"(?::\s*any\b|\bas\s+any\b|<any>)")),
)

FRONTEND_LOCAL_STORAGE = re.compile(r"\blocalStorage\b")
XML_COMMENT_PATTERN = re.compile(r"<!--.*?-->", re.DOTALL)
TS_TOKEN_PATTERN = re.compile(
    r"""
    '(?:\\.|[^'\\])*'
    | "(?:\\.|[^"\\])*"
    | `(?:\\.|[^`\\])*`
    | //[^\r\n]*
    | /\*.*?\*/
    """,
    re.DOTALL | re.VERBOSE,
)


@dataclass(frozen=True)
class Violation:
    rule: str
    path: str
    detail: str


def list_tracked_files(repo_root: Path) -> list[str]:
    result = subprocess.run(
        ["git", "ls-files"],
        cwd=repo_root,
        capture_output=True,
        text=True,
        check=True,
    )
    return [line.strip().replace("\\", "/") for line in result.stdout.splitlines() if line.strip()]


def read_text_safely(file_path: Path) -> str | None:
    try:
        raw = file_path.read_bytes()
    except OSError:
        return None
    if b"\x00" in raw:
        return None
    return raw.decode("utf-8", errors="ignore")


def check_tracked_sensitive_files(tracked_files: list[str]) -> list[Violation]:
    violations: list[Violation] = []
    for rel_path in tracked_files:
        name = Path(rel_path).name
        suffix = Path(rel_path).suffix.lower()
        is_env = (name == ".env" or name.startswith(".env.")) and name != ".env.example"
        if is_env or name in SENSITIVE_BASENAMES or suffix in SENSITIVE_EXTENSIONS:
            violations.append(
                Violation("sensitive-file-tracked", rel_path, "Sensitive file must not be tracked in git.")
            )
    return violations


def check_leaked_secrets(repo_root: Path, tracked_files: list[str]) -> list[Violation]:
    violations: list[Violation] = []
    for rel_path in tracked_files:
        if Path(rel_path).name in SKIP_SECRET_SCAN_BASENAMES:
            continue
        content = read_text_safely(repo_root / rel_path)
        if content is None:
            continue
        for rule_name, pattern in SECRET_PATTERNS:
            if pattern.search(content):
                violations.append(
                    Violation(rule_name, rel_path, f"Matched restricted secret pattern '{rule_name}'.")
                )
    return violations


def check_backend_pom(repo_root: Path) -> list[Violation]:
    pom_path = repo_root / "backend" / "pom.xml"
    content = read_text_safely(pom_path)
    if content is None:
        return []
    stripped = XML_COMMENT_PATTERN.sub("", content)
    # Remove enforcer bannedDependencies block so banning JPA does not self-trigger.
    stripped = re.sub(
        r"<bannedDependencies>.*?</bannedDependencies>", "", stripped, flags=re.DOTALL
    )
    violations: list[Violation] = []
    for token in FORBIDDEN_BACKEND_POM_TOKENS:
        if token in stripped:
            violations.append(
                Violation("forbidden-jpa-dependency", "backend/pom.xml", f"Forbidden dependency token: {token}")
            )
    return violations


def check_backend_domain_purity(repo_root: Path) -> list[Violation]:
    domain_dir = repo_root / "backend" / "src" / "main" / "java" / "com" / "finora" / "domain"
    if not domain_dir.exists():
        return []
    violations: list[Violation] = []
    for java_file in sorted(domain_dir.rglob("*.java")):
        content = read_text_safely(java_file)
        if content is None:
            continue
        rel_path = java_file.relative_to(repo_root).as_posix()
        for line_no, line in enumerate(content.splitlines(), start=1):
            if FORBIDDEN_DOMAIN_IMPORT.search(line):
                violations.append(
                    Violation("domain-purity", f"{rel_path}:{line_no}", f"Forbidden import: {line.strip()}")
                )
    return violations


def strip_ts_comments(content: str) -> str:
    """Remove // and /* */ comments while preserving string and template literals."""

    def replace_token(match: re.Match[str]) -> str:
        token = match.group(0)
        if token.startswith("//") or token.startswith("/*"):
            return ""
        return token

    return TS_TOKEN_PATTERN.sub(replace_token, content)


def is_frontend_test_file(rel_path: str) -> bool:
    return (
        rel_path.endswith(".test.ts")
        or rel_path.endswith(".test.tsx")
        or rel_path.startswith("frontend/src/test/")
    )


def check_frontend_guardrails(repo_root: Path) -> list[Violation]:
    src_dir = repo_root / "frontend" / "src"
    if not src_dir.exists():
        return []
    violations: list[Violation] = []
    ts_files = sorted([*src_dir.rglob("*.ts"), *src_dir.rglob("*.tsx")])
    for ts_file in ts_files:
        content = read_text_safely(ts_file)
        if content is None:
            continue
        rel_path = ts_file.relative_to(repo_root).as_posix()
        for rule_name, pattern in FRONTEND_COMMENT_DIRECTIVES:
            if pattern.search(content):
                violations.append(
                    Violation(rule_name, rel_path, f"Forbidden TypeScript directive '{rule_name}' detected.")
                )
        code_only = strip_ts_comments(content)
        for rule_name, pattern in FRONTEND_CODE_PATTERNS:
            if pattern.search(code_only):
                violations.append(
                    Violation(rule_name, rel_path, f"Forbidden frontend pattern '{rule_name}' detected.")
                )
        if not is_frontend_test_file(rel_path) and FRONTEND_LOCAL_STORAGE.search(code_only):
            violations.append(
                Violation("no-local-storage", rel_path, "localStorage is forbidden in production frontend code.")
            )
    return violations


def run_all_checks(repo_root: Path, tracked_files: list[str] | None = None) -> list[Violation]:
    files = tracked_files if tracked_files is not None else list_tracked_files(repo_root)
    violations: list[Violation] = []
    violations.extend(check_tracked_sensitive_files(files))
    violations.extend(check_leaked_secrets(repo_root, files))
    violations.extend(check_backend_pom(repo_root))
    violations.extend(check_backend_domain_purity(repo_root))
    violations.extend(check_frontend_guardrails(repo_root))
    return violations


def main() -> int:
    repo_root = Path(__file__).resolve().parent.parent
    violations = run_all_checks(repo_root)
    if violations:
        print(f"CI guardrails FAILED with {len(violations)} violation(s):", file=sys.stderr)
        for violation in violations:
            print(f"  [{violation.rule}] {violation.path}: {violation.detail}", file=sys.stderr)
        return 1
    print("CI guardrails PASSED (0 violations).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
