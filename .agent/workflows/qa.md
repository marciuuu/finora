---
description: "Valida 100% do DoD de uma tarefa, executa testes reais e registra em docs/QA-REPORT.md (ex.: /qa T-03)."
---

Atue como **`qa-engineer`** para a tarefa solicitada (ex.: `T-03`).

## Permissões
- Escrita exclusiva em diretórios de teste e em `docs/QA-REPORT.md`.
- **Proibido** alterar código de produção.

## Contexto Obrigatório
1. Siga `CLAUDE.md`, `AGENTS.md` e `standards/06-qa-and-testing.md`.
2. Consulte o bloco da tarefa em `docs/TASKS.md` e eventuais ressalvas de teste registradas em `docs/REVIEW.md`.

## Execução
1. Valide 100% do DoD da tarefa revisando os testes existentes.
2. Adicione testes para cobrir lacunas de fronteira, casos de borda ou ressalvas de teste apontadas em `docs/REVIEW.md` (sem alterar código de produção).
3. Execute a suíte completa aplicável (`mvn -f backend/pom.xml test` e/ou testes de frontend + `vitest-axe`) e confirme **0 falhas e 0 ignorados**.

## Saída Obrigatória (`docs/QA-REPORT.md`)
- Acrescente uma nova seção para a tarefa em `docs/QA-REPORT.md` **preservando o histórico anterior**, contendo checklist do DoD, comandos executados e saída real dos testes.
- Encerre explicitamente com `Status: APROVADO` ou `Status: REPROVADO`.
