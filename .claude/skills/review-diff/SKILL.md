---
name: review-diff
description: Executa revisão rigorosa de código e segurança (AppSec) sobre o git diff atual seguindo standards/05-review-and-security.md.
---

# Skill: `review-diff`

## Quando Usar
Antes de commitar, abrir PR ou aprovar mudanças implementadas.

## Passos
1. Leia `standards/05-review-and-security.md`, `standards/04-coding-standards.md` e `docs/SPEC.md`.
2. Inspecione as alterações via `git status` e `git diff` (staged e unstaged).
3. Avalie na ordem:
   - Corretude e aderência a `docs/SPEC.md`
   - Segurança (injeção, autorização, segredos, validação, SSRF/path traversal)
   - Arquitetura e acoplamento
   - Legibilidade e tratamento de erros
   - Cobertura de testes e casos de borda
4. Emita um relatório estruturado agrupado por severidade (`[BLOCKER / CRÍTICO]`, `[ALTO]`, `[MÉDIO]`, `[NIT]`) com `arquivo:linha`, impacto e correção sugerida, encerrando com o veredito (**APROVADO** ou **BLOQUEADO**).
