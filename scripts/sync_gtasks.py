#!/usr/bin/env python3
"""Sincroniza Fases (Macro) e Tarefas T-01..T-16 (Micro) de docs/TASKS.md com o Google Tasks."""

from __future__ import annotations

import argparse
import json
import re
import sys
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

SCOPES = ["https://www.googleapis.com/auth/tasks"]
DEFAULT_LIST_NAME = "Finora — MVP"
DEFAULT_TASKS_FILE = Path("docs/TASKS.md")
DEFAULT_CREDENTIALS_FILE = Path("credentials.json")
DEFAULT_TOKEN_FILE = Path("token.json")
DEFAULT_STATE_FILE = Path(".gtasks-sync.json")

SECTION_4_RE = re.compile(r"^##\s+4\.\s+")
NEXT_H2_RE = re.compile(r"^##\s+\d+\.\s+")
PHASE_RE = re.compile(r"^###\s+(.+?)\s*$")
TASK_RE = re.compile(r"^####\s+`?(T-\d+)`?\s+[—–-]\s+(.+?)\s*$")
PRIORITY_TDD_RE = re.compile(
    r"^\-\s+\*\*Prioridade:\*\*\s+`([^`]+)`\s*\|\s*\*\*Modo de TDD:\*\*\s+`([^`]+)`"
)
REQUIREMENTS_RE = re.compile(r"^\-\s+\*\*Requisitos:\*\*\s+(.+?)\s*$")
DOD_RE = re.compile(r"^\-\s+\*\*DoD:\*\*\s+(.+?)\s*$")


@dataclass
class TaskItem:
    task_id: str
    title: str
    moscow: str = ""
    tdd_mode: str = ""
    requirements: str = ""
    dod: str = ""

    @property
    def gtask_title(self) -> str:
        return f"{self.task_id} — {self.title}"

    @property
    def gtask_notes(self) -> str:
        lines = [
            f"Prioridade MoSCoW: {self.moscow or 'N/A'}",
            f"Modo TDD: {self.tdd_mode or 'N/A'}",
            f"Requisitos: {self.requirements or 'N/A'}",
            f"DoD: {self.dod or 'N/A'}",
        ]
        return "\n".join(lines)


@dataclass
class Phase:
    title: str
    tasks: list[TaskItem] = field(default_factory=list)


def clean_markdown(text: str) -> str:
    """Remove formatação markdown simples para texto limpo no Google Tasks."""
    cleaned = text.replace("`", "").replace("**", "").strip()
    cleaned = re.sub(r"\*([^*]+)\*", r"\1", cleaned)
    return cleaned.rstrip(".")


def parse_tasks_markdown(path: Path) -> list[Phase]:
    """Extrai Fases (Macro) e Tarefas T-XX (Micro) da Seção 4 de docs/TASKS.md."""
    if not path.exists():
        raise FileNotFoundError(f"Arquivo não encontrado: {path}")

    content = path.read_text(encoding="utf-8")
    phases: list[Phase] = []
    in_section_4 = False
    current_phase: Phase | None = None
    current_task: TaskItem | None = None

    for raw_line in content.splitlines():
        line = raw_line.strip()

        if not in_section_4:
            if SECTION_4_RE.match(line):
                in_section_4 = True
            continue

        if NEXT_H2_RE.match(line):
            break

        phase_match = PHASE_RE.match(line)
        if phase_match:
            current_phase = Phase(title=clean_markdown(phase_match.group(1)))
            phases.append(current_phase)
            current_task = None
            continue

        task_match = TASK_RE.match(line)
        if task_match and current_phase is not None:
            current_task = TaskItem(
                task_id=task_match.group(1).upper(),
                title=clean_markdown(task_match.group(2)),
            )
            current_phase.tasks.append(current_task)
            continue

        if current_task is None:
            continue

        prio_match = PRIORITY_TDD_RE.match(line)
        if prio_match:
            current_task.moscow = prio_match.group(1).strip()
            current_task.tdd_mode = prio_match.group(2).strip()
            continue

        req_match = REQUIREMENTS_RE.match(line)
        if req_match:
            current_task.requirements = clean_markdown(req_match.group(1))
            continue

        dod_match = DOD_RE.match(line)
        if dod_match:
            current_task.dod = clean_markdown(dod_match.group(1))
            continue

    return [p for p in phases if p.tasks]


def load_state(state_path: Path) -> dict[str, Any]:
    if not state_path.exists():
        return {"tasklist_id": None, "phases": {}, "tasks": {}}
    return json.loads(state_path.read_text(encoding="utf-8"))


def save_state(state_path: Path, state: dict[str, Any]) -> None:
    state_path.write_text(
        json.dumps(state, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )


def get_tasks_service(credentials_path: Path, token_path: Path) -> Any:
    """Autentica via OAuth Desktop e retorna o cliente da Google Tasks API v1."""
    try:
        from google.auth.transport.requests import Request
        from google.oauth2.credentials import Credentials
        from google_auth_oauthlib.flow import InstalledAppFlow
        from googleapiclient.discovery import build
    except ImportError as exc:
        raise RuntimeError(
            "Dependências ausentes. Instale com: pip install -r scripts/requirements-gtasks.txt"
        ) from exc

    creds: Credentials | None = None
    if token_path.exists():
        creds = Credentials.from_authorized_user_file(str(token_path), SCOPES)

    if not creds or not creds.valid:
        if creds and creds.expired and creds.refresh_token:
            creds.refresh(Request())
        else:
            if not credentials_path.exists():
                raise FileNotFoundError(
                    f"Arquivo '{credentials_path}' não encontrado. "
                    "Baixe as credenciais OAuth Desktop no Google Cloud Console "
                    "e salve na raiz do repositório."
                )
            flow = InstalledAppFlow.from_client_secrets_file(str(credentials_path), SCOPES)
            creds = flow.run_local_server(port=0)

        token_path.write_text(creds.to_json(), encoding="utf-8")

    return build("tasks", "v1", credentials=creds)


def ensure_tasklist(service: Any, list_name: str, state: dict[str, Any]) -> str:
    """Reutiliza ou cria a lista no Google Tasks."""
    from googleapiclient.errors import HttpError

    stored_id = state.get("tasklist_id")
    if stored_id:
        try:
            service.tasklists().get(tasklist=stored_id).execute()
            return str(stored_id)
        except HttpError as err:
            if err.resp.status != 404:
                raise

    page_token: str | None = None
    while True:
        response = service.tasklists().list(maxResults=100, pageToken=page_token).execute()
        for item in response.get("items", []):
            if item.get("title") == list_name:
                state["tasklist_id"] = item["id"]
                return str(item["id"])
        page_token = response.get("nextPageToken")
        if not page_token:
            break

    created = service.tasklists().insert(body={"title": list_name}).execute()
    state["tasklist_id"] = created["id"]
    print(f"[+] Lista criada: {list_name}")
    return str(created["id"])


def upsert_task(
    service: Any,
    tasklist_id: str,
    existing_id: str | None,
    title: str,
    notes: str | None = None,
    parent_id: str | None = None,
    previous_id: str | None = None,
) -> tuple[str, str]:
    """Atualiza tarefa existente ou cria nova de forma idempotente."""
    from googleapiclient.errors import HttpError

    body: dict[str, Any] = {"title": title}
    if notes is not None:
        body["notes"] = notes

    if existing_id:
        try:
            updated = (
                service.tasks()
                .patch(tasklist=tasklist_id, task=existing_id, body=body)
                .execute()
            )
            return str(updated["id"]), "updated"
        except HttpError as err:
            if err.resp.status != 404:
                raise

    insert_kwargs: dict[str, Any] = {"tasklist": tasklist_id, "body": body}
    if parent_id:
        insert_kwargs["parent"] = parent_id
    if previous_id:
        insert_kwargs["previous"] = previous_id

    created = service.tasks().insert(**insert_kwargs).execute()
    return str(created["id"]), "created"


def sync_tasks(
    service: Any,
    phases: list[Phase],
    list_name: str,
    state_path: Path,
) -> None:
    """Sincroniza Fases (pai) e Tarefas T-XX (subtarefas) de forma idempotente."""
    state = load_state(state_path)
    state.setdefault("phases", {})
    state.setdefault("tasks", {})

    tasklist_id = ensure_tasklist(service, list_name, state)
    created_count = 0
    updated_count = 0
    prev_phase_id: str | None = None

    for phase in phases:
        phase_id, action = upsert_task(
            service=service,
            tasklist_id=tasklist_id,
            existing_id=state["phases"].get(phase.title),
            title=phase.title,
            previous_id=prev_phase_id,
        )
        state["phases"][phase.title] = phase_id
        prev_phase_id = phase_id
        if action == "created":
            created_count += 1
        else:
            updated_count += 1

        prev_task_id: str | None = None
        for task in phase.tasks:
            gtask_id, task_action = upsert_task(
                service=service,
                tasklist_id=tasklist_id,
                existing_id=state["tasks"].get(task.task_id),
                title=task.gtask_title,
                notes=task.gtask_notes,
                parent_id=phase_id,
                previous_id=prev_task_id,
            )
            state["tasks"][task.task_id] = gtask_id
            prev_task_id = gtask_id
            if task_action == "created":
                created_count += 1
            else:
                updated_count += 1

    save_state(state_path, state)
    print(
        f"[OK] Sincronização concluída em '{list_name}': "
        f"{created_count} criadas, {updated_count} atualizadas. "
        f"Mapa salvo em {state_path}."
    )


def mark_tasks_done(
    service: Any,
    task_ids: list[str],
    state_path: Path,
) -> None:
    """Marca uma ou mais tarefas T-XX como concluídas no Google Tasks."""
    state = load_state(state_path)
    tasklist_id = state.get("tasklist_id")
    tasks_map: dict[str, str] = state.get("tasks", {})

    if not tasklist_id or not tasks_map:
        raise RuntimeError(
            f"Mapa '{state_path}' vazio ou inexistente. Execute a sincronização primeiro."
        )

    for raw_id in task_ids:
        task_id = raw_id.strip().upper()
        gtask_id = tasks_map.get(task_id)
        if not gtask_id:
            print(f"[AVISO] Tarefa '{task_id}' não encontrada em {state_path}.", file=sys.stderr)
            continue

        service.tasks().patch(
            tasklist=tasklist_id,
            task=gtask_id,
            body={"status": "completed"},
        ).execute()
        print(f"[OK] {task_id} marcada como concluída no Google Tasks.")


def print_dry_run(phases: list[Phase]) -> None:
    total_tasks = sum(len(p.tasks) for p in phases)
    print(f"Dry-run: {len(phases)} fases e {total_tasks} tarefas extraídas:\n")
    for phase in phases:
        print(f"[FASE] {phase.title}")
        for task in phase.tasks:
            print(f"  - {task.gtask_title}")
            print(f"    MoSCoW: {task.moscow} | TDD: {task.tdd_mode} | Req: {task.requirements}")
            print(f"    DoD: {task.dod}")


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        description="Sincroniza docs/TASKS.md com o Google Tasks (idempotente)."
    )
    parser.add_argument(
        "--tasks-file",
        type=Path,
        default=DEFAULT_TASKS_FILE,
        help="Caminho para docs/TASKS.md (padrão: docs/TASKS.md).",
    )
    parser.add_argument(
        "--list-name",
        default=DEFAULT_LIST_NAME,
        help=f"Nome da lista no Google Tasks (padrão: '{DEFAULT_LIST_NAME}').",
    )
    parser.add_argument(
        "--credentials",
        type=Path,
        default=DEFAULT_CREDENTIALS_FILE,
        help="Caminho para credentials.json do OAuth Desktop.",
    )
    parser.add_argument(
        "--token",
        type=Path,
        default=DEFAULT_TOKEN_FILE,
        help="Caminho para salvar/ler token.json.",
    )
    parser.add_argument(
        "--state",
        type=Path,
        default=DEFAULT_STATE_FILE,
        help="Caminho do mapa de idempotência (.gtasks-sync.json).",
    )
    parser.add_argument(
        "--done",
        nargs="+",
        metavar="T-XX",
        help="Marca uma ou mais tarefas (ex.: --done T-01 T-02) como concluídas.",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="Apenas lê docs/TASKS.md e exibe as Fases/Tarefas extraídas sem chamar a API.",
    )
    return parser


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)

    try:
        if args.dry_run:
            phases = parse_tasks_markdown(args.tasks_file)
            print_dry_run(phases)
            return 0

        service = get_tasks_service(args.credentials, args.token)

        if args.done:
            mark_tasks_done(service, args.done, args.state)
            return 0

        phases = parse_tasks_markdown(args.tasks_file)
        if not phases:
            print("[ERRO] Nenhuma fase/tarefa encontrada em docs/TASKS.md.", file=sys.stderr)
            return 1

        sync_tasks(service, phases, args.list_name, args.state)
        return 0
    except Exception as exc:
        print(f"[ERRO] {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
