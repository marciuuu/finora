# CLAUDE.md — AI Engineering Kit

Este repositório define o kit padrão de engenharia guiada por agentes (playbooks técnicos, subagentes e skills reutilizáveis).

## Fluxo Obrigatório de Trabalho

1. **Especificação antes de código:** Toda feature não trivial começa por `docs/SPEC.md` (produzido/validado pelo `architect` e `planner`).
2. **Padrões como fonte de verdade:** Antes de projetar, codar, revisar ou testar, leia os playbooks relevantes em `standards/`:
   - Arquitetura: `standards/01-architecture.md`
   - Planejamento: `standards/02-planning.md`
   - UI/UX: `standards/03-ui-ux-design.md`
   - Código Limpo: `standards/04-coding-standards.md`
   - Code Review & Segurança: `standards/05-review-and-security.md`
   - QA & Testes: `standards/06-qa-and-testing.md`
   - Documentação: `standards/07-documentation.md`
3. **Módulos de Stack Ativos neste Projeto:**
   - Backend & Banco de Dados: `standards/stacks/stack-backend.md`
   - Frontend: `standards/stacks/stack-frontend.md`
<!--
   - DevOps & Infraestrutura: `standards/stacks/stack-devops-infra.md`
   - Segurança & Automação de Redes: `standards/stacks/stack-sec-automation.md`
-->
4. **Delegação por papel:** Use os agentes especializados em `.claude/agents/` (`architect`, `planner`, `ui-ux-designer`, `developer`, `code-reviewer`, `qa-engineer`) e as skills em `.claude/skills/`.
5. **Gate de qualidade:** Nenhuma mudança é considerada pronta sem:
   - aderência a `docs/SPEC.md` e execução de 1 tarefa de `docs/TASKS.md` por vez;
   - testes automatizados passando (`qa-engineer` → `tests/` e `docs/QA-REPORT.md`);
   - revisão de código e segurança (`code-reviewer` → `docs/REVIEW.md`).

## Convenções Gerais

- **Higiene de Sessão (Sessão Limpa):** Após aprovar `docs/SPEC.md` e `docs/TASKS.md` (e `docs/DESIGN.md`, quando houver UI), faça um commit exclusivo da documentação (`docs: add spec and tasks`) e inicie uma **nova sessão/chat limpo** para o `developer` implementar. Nunca comece implementação pesada na mesma sessão de planejamento quando o contexto já estiver carregado (> 50–60%).
- **TDD sob Demanda (Proporcionalidade):** Use **TDD estrito (`Red → Green → Refactor`)** apenas para lógica crítica de segurança (auth, autorização, validação de input, parsers de vulnerabilidade/logs), regras centrais de negócio ou integrações sensíveis; use **testes pós-implementação (padrão)** para scripts simples, utilitários CLI, CRUD básico ou telas estáticas.
- Mantenha diffs pequenos, coesos e rastreáveis.
- Não introduza dependências externas sem justificativa arquitetural.
- Nunca commite segredos, tokens, credenciais ou arquivos `.env`.
- Prefira clareza, simplicidade e testabilidade sobre abstrações prematuras.
