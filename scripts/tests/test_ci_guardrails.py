"""Unit tests for scripts/ci_guardrails.py."""

from __future__ import annotations

from pathlib import Path
import sys
import tempfile
import unittest

SCRIPTS_DIR = Path(__file__).resolve().parent.parent
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import ci_guardrails as guardrails  # noqa: E402


class CiGuardrailsTest(unittest.TestCase):
    def test_clean_repository_passes_with_zero_violations(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self._write(root / ".env.example", "POSTGRES_DB=finora\n")
            self._write(
                root / "backend/pom.xml",
                "<project><dependencies><dependency>spring-boot-starter-jdbc</dependency></dependencies></project>",
            )
            self._write(
                root / "backend/src/main/java/com/finora/domain/finance/Money.java",
                "package com.finora.domain.finance;\nimport java.math.BigDecimal;\npublic record Money(BigDecimal amount) {}\n",
            )
            self._write(
                root / "frontend/src/shared/api/httpClient.ts",
                "const baseUrl = import.meta.env.VITE_API_BASE_URL;\nexport const getUrl = (): string => baseUrl ?? '';\n",
            )
            self._write(
                root / "frontend/src/features/auth/LoginPage.test.tsx",
                "localStorage.clear();\nexpect(localStorage.length).toBe(0);\n",
            )

            tracked = [
                ".env.example",
                "backend/pom.xml",
                "backend/src/main/java/com/finora/domain/finance/Money.java",
                "frontend/src/shared/api/httpClient.ts",
                "frontend/src/features/auth/LoginPage.test.tsx",
            ]
            violations = guardrails.run_all_checks(root, tracked)
            self.assertEqual(violations, [])

    def test_blocks_tracked_sensitive_files(self) -> None:
        violations = guardrails.check_tracked_sensitive_files(
            [".env", ".env.local", ".env.example", "credentials.json", "certs/server.pem", "README.md"]
        )
        flagged_paths = {v.path for v in violations}
        self.assertEqual(flagged_paths, {".env", ".env.local", "credentials.json", "certs/server.pem"})

    def test_blocks_leaked_secrets_and_sensitive_vite_vars(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            pem_header = "-----BEGIN RSA " + "PRIVATE KEY-----\nfake"
            aws_sample = "AKIA" + "IOSFODNN7EXAMPLE"
            vite_secret = "VITE_JWT_" + "SECRET"
            self._write(root / "backend/config.txt", pem_header)
            self._write(
                root / "frontend/src/config.ts",
                f"const k = '{aws_sample}';\nconst s = import.meta.env.{vite_secret};\n",
            )

            violations = guardrails.check_leaked_secrets(
                root, ["backend/config.txt", "frontend/src/config.ts"]
            )
            rules = {v.rule for v in violations}
            self.assertIn("private-key", rules)
            self.assertIn("aws-access-key", rules)
            self.assertIn("sensitive-vite-env", rules)

    def test_blocks_leaked_secrets_in_docs_and_scripts_tests(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            gh_sample = "ghp_" + ("A1b2C3d4E5f6" * 3)
            aws_sample = "AKIA" + "IOSFODNN7EXAMPLE"
            self._write(root / "docs/notes.md", f"Accidental token: {gh_sample}\n")
            self._write(root / "scripts/tests/fixture.py", f"KEY = '{aws_sample}'\n")

            violations = guardrails.check_leaked_secrets(
                root, ["docs/notes.md", "scripts/tests/fixture.py"]
            )
            flagged = {(v.path, v.rule) for v in violations}
            self.assertEqual(
                flagged,
                {
                    ("docs/notes.md", "github-token"),
                    ("scripts/tests/fixture.py", "aws-access-key"),
                },
            )

    def test_blocks_jpa_in_pom_but_allows_banned_dependencies_rule(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self._write(
                root / "backend/pom.xml",
                """<project>
                    <build><plugins><plugin><configuration><rules>
                        <bannedDependencies>
                            <excludes><exclude>org.springframework.boot:spring-boot-starter-data-jpa</exclude></excludes>
                        </bannedDependencies>
                    </rules></configuration></plugin></plugins></build>
                </project>""",
            )
            self.assertEqual(guardrails.check_backend_pom(root), [])

            self._write(
                root / "backend/pom.xml",
                "<project><dependencies><dependency><artifactId>spring-boot-starter-data-jpa</artifactId></dependency></dependencies></project>",
            )
            violations = guardrails.check_backend_pom(root)
            self.assertEqual(len(violations), 1)
            self.assertEqual(violations[0].rule, "forbidden-jpa-dependency")

    def test_blocks_spring_import_in_domain_package(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self._write(
                root / "backend/src/main/java/com/finora/domain/auth/BadUser.java",
                "package com.finora.domain.auth;\nimport org.springframework.stereotype.Component;\npublic class BadUser {}\n",
            )
            violations = guardrails.check_backend_domain_purity(root)
            self.assertEqual(len(violations), 1)
            self.assertEqual(violations[0].rule, "domain-purity")

    def test_blocks_forbidden_frontend_patterns(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self._write(
                root / "frontend/src/features/demo/BadComponent.tsx",
                """// @ts-ignore
                /* @ts-nocheck */
                export function Bad(input: any, el: HTMLElement) {
                  localStorage.setItem('token', 'x');
                  el.innerHTML = input;
                  return <div dangerouslySetInnerHTML={{ __html: input }} />;
                }""",
            )
            violations = guardrails.check_frontend_guardrails(root)
            rules = {v.rule for v in violations}
            self.assertEqual(
                rules,
                {
                    "ts-ignore",
                    "ts-nocheck",
                    "no-explicit-any",
                    "no-local-storage",
                    "innerHTML",
                    "dangerouslySetInnerHTML",
                },
            )

    def test_ignores_forbidden_code_words_inside_ts_comments_while_blocking_directives(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self._write(
                root / "frontend/src/features/demo/SafeComponent.tsx",
                """// Never use dangerouslySetInnerHTML, el.innerHTML, localStorage, or value: any.
                /* Security note: avoid as any and dangerouslySetInnerHTML in JSX. */
                export function Safe(): string {
                  const docsUrl = "https://finora.app/security"; // not a comment inside string
                  return docsUrl;
                }""",
            )
            self.assertEqual(guardrails.check_frontend_guardrails(root), [])

            self._write(
                root / "frontend/src/features/demo/DirectiveComponent.tsx",
                """// @ts-ignore
                export const value = 1;""",
            )
            violations = guardrails.check_frontend_guardrails(root)
            self.assertEqual([v.rule for v in violations], ["ts-ignore"])

    def test_tracked_sensitive_files_covers_empty_nested_extensions_and_case_boundaries(self) -> None:
        self.assertEqual(guardrails.check_tracked_sensitive_files([]), [])

        tracked = [
            "token.json",
            "nested/token.json",
            "subdir/.env",
            "subdir/.env.production",
            "subdir/.env.example",
            ".envrc",
            "certs/app.key",
            "certs/store.p12",
            "certs/trust.jks",
            "certs/UPPER.PEM",
            "certs/UPPER.KEY",
            "notes.txt",
        ]
        violations = guardrails.check_tracked_sensitive_files(tracked)
        flagged_paths = {v.path for v in violations}
        self.assertEqual(
            flagged_paths,
            {
                "token.json",
                "nested/token.json",
                "subdir/.env",
                "subdir/.env.production",
                "certs/app.key",
                "certs/store.p12",
                "certs/trust.jks",
                "certs/UPPER.PEM",
                "certs/UPPER.KEY",
            },
        )
        self.assertTrue(all(v.rule == "sensitive-file-tracked" for v in violations))

    def test_secret_scan_covers_all_patterns_boundaries_lockfile_skip_and_binary_or_missing(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            fine_grained_gh = "github_pat_" + ("a1B2c3D4e5F6g7H8i9J0k1" + "LM")
            google_key = "AIza" + ("0123456789abcdefghijKLMNOPQRSTuvwxy")
            slack_tok = "xoxb-" + "1234567890-abcdef"
            generic_pem = "-----BEGIN " + "PRIVATE KEY-----\nfake"
            vite_vars = " ".join(
                [
                    "VITE_API_" + "KEY",
                    "VITE_DB_" + "PASSWORD",
                    "VITE_AUTH_" + "TOKEN",
                    "VITE_APP_" + "PRIVATE_KEY",
                ]
            )
            short_aws = "AKIA" + "IOSFODNN7EXAMPL"  # 15 chars after AKIA (below 16)
            short_ghp = "ghp_" + ("A1b2C3d" * 5)  # 35 chars after ghp_ (below 36)

            self._write(root / "a.txt", f"{fine_grained_gh}\n{google_key}\n{slack_tok}\n{generic_pem}\n")
            self._write(root / "b.ts", f"const env = '{vite_vars}';\n")
            self._write(root / "safe.ts", f"const a = '{short_aws}'; const g = '{short_ghp}'; const u = 'VITE_API_BASE_URL';\n")
            self._write(root / "frontend/package-lock.json", f"{google_key}\n{slack_tok}\n")
            binary_path = root / "assets/logo.bin"
            binary_path.parent.mkdir(parents=True, exist_ok=True)
            binary_path.write_bytes(b"\x00\x01" + google_key.encode("ascii"))

            violations = guardrails.check_leaked_secrets(
                root,
                [
                    "a.txt",
                    "b.ts",
                    "safe.ts",
                    "frontend/package-lock.json",
                    "assets/logo.bin",
                    "deleted/missing.txt",
                ],
            )
            flagged = {(v.path, v.rule) for v in violations}
            self.assertEqual(
                flagged,
                {
                    ("a.txt", "github-token"),
                    ("a.txt", "google-api-key"),
                    ("a.txt", "slack-token"),
                    ("a.txt", "private-key"),
                    ("b.ts", "sensitive-vite-env"),
                },
            )

    def test_backend_pom_covers_missing_file_xml_comments_and_all_forbidden_tokens(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self.assertEqual(guardrails.check_backend_pom(root), [])

            self._write(
                root / "backend/pom.xml",
                """<project>
                    <!-- Do not add spring-boot-starter-data-jpa, org.hibernate, jakarta.persistence, javax.persistence -->
                    <dependencies><dependency>spring-boot-starter-jdbc</dependency></dependencies>
                </project>""",
            )
            self.assertEqual(guardrails.check_backend_pom(root), [])

            self._write(
                root / "backend/pom.xml",
                """<project><dependencies>
                    <dependency><groupId>org.hibernate</groupId></dependency>
                    <dependency><groupId>jakarta.persistence</groupId></dependency>
                    <dependency><groupId>javax.persistence</groupId></dependency>
                </dependencies></project>""",
            )
            violations = guardrails.check_backend_pom(root)
            self.assertEqual(len(violations), 3)
            self.assertTrue(all(v.rule == "forbidden-jpa-dependency" for v in violations))

    def test_backend_domain_purity_covers_all_forbidden_prefixes_and_ignores_infra(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self.assertEqual(guardrails.check_backend_domain_purity(root), [])

            self._write(
                root / "backend/src/main/java/com/finora/infrastructure/persistence/Repo.java",
                "package com.finora.infrastructure.persistence;\nimport org.springframework.stereotype.Repository;\nimport java.sql.Connection;\npublic class Repo {}\n",
            )
            self._write(
                root / "backend/src/main/java/com/finora/domain/finance/Impure.java",
                "\n".join(
                    [
                        "package com.finora.domain.finance;",
                        "import jakarta.validation.Valid;",
                        "import java.sql.Connection;",
                        "import javax.sql.DataSource;",
                        "public class Impure {}",
                    ]
                )
                + "\n",
            )

            violations = guardrails.check_backend_domain_purity(root)
            self.assertEqual(
                [(v.rule, v.path) for v in violations],
                [
                    ("domain-purity", "backend/src/main/java/com/finora/domain/finance/Impure.java:2"),
                    ("domain-purity", "backend/src/main/java/com/finora/domain/finance/Impure.java:3"),
                    ("domain-purity", "backend/src/main/java/com/finora/domain/finance/Impure.java:4"),
                ],
            )

    def test_frontend_guardrails_covers_any_variants_block_directives_test_files_and_safe_names(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self.assertEqual(guardrails.check_frontend_guardrails(root), [])

            self._write(
                root / "frontend/src/features/safe/SafeNames.ts",
                """export interface Company { company: string; anything: unknown; }
                export const many = (el: HTMLElement): string => el.outerHTML;""",
            )
            self._write(
                root / "frontend/src/test/setup.ts",
                "localStorage.clear();\n",
            )
            self._write(
                root / "frontend/src/features/bad/BadVariants.tsx",
                """/* @ts-ignore */
                /* @ts-nocheck */
                export function Bad(x: unknown, el: HTMLElement) {
                  const a = x as any;
                  const b = <any>x;
                  el . innerHTML = String(a) + String(b);
                }""",
            )
            self._write(
                root / "frontend/src/features/bad/BadTest.test.ts",
                "localStorage.clear();\nexport const leaked = ({} as any);\n",
            )

            violations = guardrails.check_frontend_guardrails(root)
            flagged = {(v.path, v.rule) for v in violations}
            self.assertEqual(
                flagged,
                {
                    ("frontend/src/features/bad/BadVariants.tsx", "ts-ignore"),
                    ("frontend/src/features/bad/BadVariants.tsx", "ts-nocheck"),
                    ("frontend/src/features/bad/BadVariants.tsx", "no-explicit-any"),
                    ("frontend/src/features/bad/BadVariants.tsx", "innerHTML"),
                    ("frontend/src/features/bad/BadTest.test.ts", "no-explicit-any"),
                },
            )

    def test_strip_ts_comments_preserves_strings_templates_and_escapes(self) -> None:
        source = (
            "const a = 'it\\'s // not a comment';\n"
            "const b = `template /* not a comment */ and // still string`;\n"
            "/* multiline\n"
            "   dangerouslySetInnerHTML\n"
            "*/\n"
            "const c = 1; // localStorage\n"
        )
        stripped = guardrails.strip_ts_comments(source)
        self.assertIn("'it\\'s // not a comment'", stripped)
        self.assertIn("`template /* not a comment */ and // still string`", stripped)
        self.assertNotIn("dangerouslySetInnerHTML", stripped)
        self.assertNotIn("localStorage", stripped)

    def test_run_all_checks_aggregates_violations_across_all_categories(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            aws_sample = "AKIA" + "IOSFODNN7EXAMPLE"
            self._write(root / ".env", "POSTGRES_PASSWORD=local\n")
            self._write(root / "notes.txt", f"key={aws_sample}\n")
            self._write(
                root / "backend/pom.xml",
                "<project><dependencies><dependency>org.hibernate</dependency></dependencies></project>",
            )
            self._write(
                root / "backend/src/main/java/com/finora/domain/auth/Bad.java",
                "import org.springframework.stereotype.Service;\n",
            )
            self._write(
                root / "frontend/src/app/bad.ts",
                "localStorage.setItem('a', 'b');\n",
            )

            violations = guardrails.run_all_checks(
                root,
                [
                    ".env",
                    "notes.txt",
                    "backend/pom.xml",
                    "backend/src/main/java/com/finora/domain/auth/Bad.java",
                    "frontend/src/app/bad.ts",
                ],
            )
            rules = {v.rule for v in violations}
            self.assertEqual(
                rules,
                {
                    "sensitive-file-tracked",
                    "aws-access-key",
                    "forbidden-jpa-dependency",
                    "domain-purity",
                    "no-local-storage",
                },
            )

    @staticmethod
    def _write(path: Path, content: str) -> None:
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")


if __name__ == "__main__":
    unittest.main()
