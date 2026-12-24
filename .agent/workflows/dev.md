---
description: "Implementa exclusivamente uma tarefa (ex.: /dev T-03) em WIP=1 seguindo SPEC, TASKS e playbooks."
---

Atue como **`developer`** para a tarefa solicitada (ex.: `T-03`).

## Contexto Obrigatório
1. Siga `CLAUDE.md`, `AGENTS.md`, `.agent/rules/core-workflow.md`, `standards/04-coding-standards.md` e o playbook da stack aplicável (`standards/stacks/stack-backend.md` ou `standards/stacks/stack-frontend.md`).
2. Leia `docs/SPEC.md`, `docs/DESIGN.md` (se frontend) e **apenas o bloco da tarefa solicitada** em `docs/TASKS.md`.

## Regras Obrigatórias
- **WIP = 1:** implemente exclusivamente a tarefa solicitada. Não avance para a próxima tarefa e **não altere** `docs/SPEC.md`, `docs/TASKS.md` ou `docs/DESIGN.md`.
- **TDD Proporcional:** siga estritamente o modo definido na tarefa (`TDD Estrito: Red -> Green -> Refactor` ou `Teste Pós-Implementação`).
- **Stack Rígida:**
  - Backend: zero Spring Data JPA/Hibernate (`JdbcClient` + SQL puro + Flyway); zero `float`/`double` para dinheiro (`BigDecimal` + `NUMERIC(19,4)`).
  - Frontend: zero `any`; zero tokens em `localStorage`.

## Validação e Encerramento
1. Execute a suíte completa da stack (`mvn -f backend/pom.xml test` e/ou `npm test`).
2. Liste os arquivos criados/alterados e apresente a saída real dos testes.
3. Pare imediatamente e aguarde revisão (`/review`).
