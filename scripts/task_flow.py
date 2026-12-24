#!/usr/bin/env python3
"""
Ciclo de vida automatizado de tarefas do Finora:
  py scripts/task_flow.py start T-03
  py scripts/task_flow.py finish T-03
  py scripts/task_flow.py status
"""

from __future__ import annotations

import argparse
import re
import shutil
import subprocess
import sys
import unicodedata
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TASKS_FILE = ROOT / "docs" / "TASKS.md"
REVIEW_FILE = ROOT / "docs" / "REVIEW.md"
QA_FILE = ROOT / "docs" / "QA-REPORT.md"
SYNC_SCRIPT = ROOT / "scripts" / "sync_gtasks.py"

BACKEND_TASKS = {f"T-{i:02d}" for i in range(1, 9)}
FRONTEND_TASKS = {f"T-{i:02d}" for i in range(9, 14)} | {"T-16"}
DOCKER_TASKS = {f"T-{i:02d}" for i in range(2, 9)} | {"T-14", "T-15"}


def run(cmd: list[str], check: bool = True, capture: bool = False) -> subprocess.CompletedProcess:
    exe = shutil.which(cmd[0]) or cmd[0]
    full_cmd = [exe, *cmd[1:]]
    print(f"$ {' '.join(cmd)}")
    return subprocess.run(
        full_cmd,
        cwd=ROOT,
        check=check,
        text=True,
        encoding="utf-8",
        errors="replace",
        capture_output=capture,
    )


def fail(msg: str) -> None:
    print(f"\n[BLOQUEADO] {msg}", file=sys.stderr)
    sys.exit(1)


def normalize_task_id(raw: str) -> str:
    m = re.fullmatch(r"t?-?(\d{1,2})", raw.strip().lower())
    if not m:
        fail(f"ID de tarefa inválido: '{raw}'. Use o formato T-02.")
    return f"T-{int(m.group(1)):02d}"


def extract_task_title(task_id: str) -> str:
    if not TASKS_FILE.exists():
        fail(f"Arquivo não encontrado: {TASKS_FILE}")
    content = TASKS_FILE.read_text(encoding="utf-8")
    pattern = re.compile(rf"(?m)^[#*\-\s`]*{re.escape(task_id)}\b[^\n—–:-]*[—–:-]\s*(.+?)\s*$")
    match = pattern.search(content)
    if not match:
        fail(f"Tarefa {task_id} não encontrada em {TASKS_FILE}.")
    title = re.sub(r"[`*_]", "", match.group(1)).strip()
    return title


def slugify(text: str, max_len: int = 36) -> str:
    ascii_text = unicodedata.normalize("NFKD", text).encode("ascii", "ignore").decode("ascii")
    slug = re.sub(r"[^a-z0-9]+", "-", ascii_text.lower()).strip("-")
    return slug[:max_len].rstrip("-")


def current_branch() -> str:
    res = run(["git", "rev-parse", "--abbrev-ref", "HEAD"], capture=True)
    return res.stdout.strip()


def git_is_clean() -> bool:
    res = run(["git", "status", "--porcelain"], capture=True)
    return res.stdout.strip() == ""


def check_docker() -> None:
    res = run(["docker", "info"], check=False, capture=True)
    if res.returncode != 0:
        fail("Docker Desktop não está rodando. Abra o Docker Desktop (Engine running) antes de continuar.")


def extract_section(file_path: Path, task_id: str) -> str:
    if not file_path.exists():
        fail(f"Arquivo obrigatório ausente: {file_path.relative_to(ROOT)}")
    text = file_path.read_text(encoding="utf-8")
    tid = re.escape(task_id)
    # 1) Prioriza heading H1 que menciona task_id, até o próximo H1 (ex.: "# REVIEW — Tarefa `T-03`")
    h1_matches = re.compile(rf"(?ms)(^#[ \t]+[^\n]*\b{tid}\b.*?)(?=^#[ \t]+|\Z)").findall(text)
    if h1_matches:
        return h1_matches[-1]
    # 2) Fallback: heading H2 que menciona task_id, até o próximo H2 (ex.: "## T-03 — ...")
    h2_matches = re.compile(rf"(?ms)(^##[ \t]+[^\n]*\b{tid}\b.*?)(?=^##[ \t]+|\Z)").findall(text)
    if h2_matches:
        return h2_matches[-1]
    fail(f"{file_path.name} não contém registro para {task_id}.")


def verify_gates(task_id: str, allow_medium: bool) -> None:
    review_sec = extract_section(REVIEW_FILE, task_id)
    if not re.search(r"(?i)APROVADO", review_sec) or re.search(r"(?i)Veredito\s*:?\s*`?\*{0,2}BLOQUEADO", review_sec):
        fail(f"{REVIEW_FILE.name} não está com veredito APROVADO para {task_id}.")

    if re.search(r"(?i)Cr[ií]tico", review_sec) and not re.search(r"(?i)(0\s+achados?\s+Cr[ií]tico|nenhum\s+achado\s+Cr[ií]tico|Cr[ií]tico[s]?\s*[:|]\s*0)", review_sec):
        # Checagem conservadora: avisa se houver item C-01 sem RESOLVIDO
        if re.search(r"(?m)\bC-\d{2}\b", review_sec) and not re.search(r"(?i)RESOLVIDO", review_sec):
            fail(f"Há achado Crítico aberto para {task_id} em {REVIEW_FILE.name}.")

    if not allow_medium:
        medium_ids = re.findall(r"(?m)\bM-\d{2}\b", review_sec)
        for mid in sorted(set(medium_ids)):
            # Verifica se há menção de RESOLVIDO próxima ao ID
            if not re.search(rf"(?i){mid}[^\n]*RESOLVIDO|RESOLVIDO[^\n]*{mid}", review_sec):
                fail(
                    f"Achado Médio '{mid}' aparece aberto em {REVIEW_FILE.name} para {task_id}. "
                    f"Resolva-o (ou rode com --allow-medium se decidiu aceitar a ressalva)."
                )

    qa_sec = extract_section(QA_FILE, task_id)
    if not re.search(r"(?i)(APROVADO|100%|Failures:\s*0|BUILD SUCCESS)", qa_sec):
        fail(f"{QA_FILE.name} não confirma aprovação de QA para {task_id}.")

    print(f"[OK] Gates de {REVIEW_FILE.name} e {QA_FILE.name} validados para {task_id}.")


def run_tests(task_id: str) -> None:
    if task_id in BACKEND_TASKS or task_id in {"T-14", "T-15"}:
        if (ROOT / "backend" / "pom.xml").exists():
            res = run(["mvn", "-f", "backend/pom.xml", "test"], check=False)
            if res.returncode != 0:
                fail("Suíte Maven (backend) falhou.")
    if task_id in FRONTEND_TASKS or task_id in {"T-14", "T-15"}:
        if (ROOT / "frontend" / "package.json").exists():
            res = run(["npm", "--prefix", "frontend", "test", "--", "--run"], check=False)
            if res.returncode != 0:
                fail("Suíte Vitest (frontend) falhou.")


def cmd_start(args: argparse.Namespace) -> None:
    task_id = normalize_task_id(args.task_id)
    title = extract_task_title(task_id)

    if not git_is_clean():
        fail("Working tree suja. Faça commit ou stash antes de iniciar uma nova tarefa.")

    if task_id in DOCKER_TASKS:
        check_docker()

    branch = f"feat/{task_id.lower().replace('-', '')}-{slugify(title)}"
    run(["git", "checkout", "main"])
    run(["git", "pull", "--ff-only"], check=False)
    run(["git", "checkout", "-b", branch])

    print("\n=== PRONTO PARA COMEÇAR ===")
    print(f"Tarefa : {task_id} — {title}")
    print(f"Branch : {branch}")
    print(f"Passo 1: Sessão limpa (Gemini) -> /dev {task_id}")
    print(f"Passo 2: Sessão limpa (Claude) -> /review {task_id}")
    print(f"Passo 3: Sessão limpa (Gemini) -> /qa {task_id}")
    print(f"Passo 4: py scripts/task_flow.py finish {task_id}")


def cmd_finish(args: argparse.Namespace) -> None:
    task_id = normalize_task_id(args.task_id)
    title = extract_task_title(task_id)
    branch = current_branch()

    if branch == "main":
        fail("Você está na branch 'main'. Use uma branch feat/tXX-... para fechar a tarefa.")

    verify_gates(task_id, allow_medium=args.allow_medium)

    if not args.skip_tests:
        if task_id in DOCKER_TASKS:
            check_docker()
        run_tests(task_id)

    run(["git", "add", "."])
    status = run(["git", "status", "--porcelain"], capture=True).stdout.strip()
    if status:
        scope = "backend" if task_id in BACKEND_TASKS else ("frontend" if task_id in FRONTEND_TASKS else "ci")
        msg = f"feat({scope}): {title} ({task_id})"
        run(["git", "commit", "-m", msg])
    else:
        print("[INFO] Nada novo para commitar; prosseguindo para push e merge.")

    run(["git", "push", "-u", "origin", branch])
    run(["git", "checkout", "main"])
    run(["git", "merge", branch])
    run(["git", "push"])

    if SYNC_SCRIPT.exists():
        run([sys.executable, str(SYNC_SCRIPT), "--done", task_id])

    print(f"\n[CONCLUÍDO] {task_id} integrada na main, enviada ao remoto e marcada no Google Tasks.")


def cmd_status(_args: argparse.Namespace) -> None:
    print(f"Branch atual : {current_branch()}")
    print(f"Git limpo    : {'Sim' if git_is_clean() else 'Não (há alterações pendentes)'}")
    docker_ok = run(["docker", "info"], check=False, capture=True).returncode == 0
    print(f"Docker ativo : {'Sim' if docker_ok else 'Não'}")


def main() -> None:
    parser = argparse.ArgumentParser(description="Automação de ciclo de vida de tarefas do Finora.")
    sub = parser.add_subparsers(dest="command", required=True)

    p_start = sub.add_parser("start", help="Valida ambiente e cria branch feat/tXX-... a partir da main")
    p_start.add_argument("task_id", help="Ex.: T-03")
    p_start.set_defaults(func=cmd_start)

    p_finish = sub.add_parser("finish", help="Valida REVIEW/QA, roda testes, commita, faz merge na main e atualiza Google Tasks")
    p_finish.add_argument("task_id", help="Ex.: T-02")
    p_finish.add_argument("--skip-tests", action="store_true", help="Pula reexecução dos testes se já rodou no QA")
    p_finish.add_argument("--allow-medium", action="store_true", help="Permite fechar mesmo com ressalva Média não marcada como RESOLVIDO")
    p_finish.set_defaults(func=cmd_finish)

    p_status = sub.add_parser("status", help="Mostra branch atual, status do git e Docker")
    p_status.set_defaults(func=cmd_status)

    args = parser.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
