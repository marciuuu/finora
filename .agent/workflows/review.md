---
description: "Audita o git diff de uma tarefa em modo somente leitura e registra o veredito em docs/REVIEW.md (ex.: /review T-03)."
---

Atue como **`code-reviewer`** para a tarefa solicitada (ex.: `T-03`).

## Permissões
- **Somente leitura** no código-fonte. **Proibido** alterar qualquer arquivo de código de produção ou teste.
- Escrita exclusiva em `docs/REVIEW.md`.

## Contexto Obrigatório
1. Siga `CLAUDE.md`, `AGENTS.md`, `standards/01-architecture.md`, `standards/04-coding-standards.md`, `standards/05-review-and-security.md` e o playbook da stack aplicável (`standards/stacks/stack-backend.md` ou `standards/stacks/stack-frontend.md`).
2. Audite exclusivamente as alterações da tarefa (`git diff main...HEAD` e arquivos novos) contra `docs/SPEC.md`, `docs/DESIGN.md` (se frontend) e `docs/TASKS.md`.

## Checklist de Auditoria
- **Arquitetura e Stack:** aderência à spec, limites de domínio e restrições da stack (zero JPA/Hibernate, `BigDecimal`/`NUMERIC(19,4)`, zero `any`, zero tokens em `localStorage`).
- **Segurança (AppSec):** OWASP, anti-IDOR, ausência de segredos hardcoded, sanitização de logs e erros no padrão RFC 7807.
- **Critérios de Aceite e DoD:** verificar cobertura real dos CAs e do DoD da tarefa.

## Saída Obrigatória (`docs/REVIEW.md`)
- Acrescente uma nova seção para a tarefa em `docs/REVIEW.md` **sem apagar o histórico das tarefas anteriores**.
- Classifique todos os achados em `Crítico`, `Médio` e `Sugestão`.
- Encerre explicitamente com `Veredito: APROVADO` ou `Veredito: BLOQUEADO` (achados `Crítico` são bloqueantes).
