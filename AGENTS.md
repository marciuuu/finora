# AGENTS.md — Guia Universal de Agentes

Instruções compartilhadas para agentes de IA (Claude Code, OpenCode, Antigravity, Codex e similares) que operam neste repositório ou em projetos que adotam o `ai-engineering-kit`.

## Mapa de Papéis (6 Agentes)

| Agente | Missão Principal | Playbook de Referência |
| :--- | :--- | :--- |
| `architect` | Definir arquitetura, limites de domínio, contratos, ADRs e `docs/SPEC.md`. | `standards/01-architecture.md` |
| `planner` | Quebrar a spec em tarefas executáveis, riscos, dependências e critérios de aceite. | `standards/02-planning.md` |
| `ui-ux-designer` | Garantir usabilidade, hierarquia visual, responsividade e acessibilidade. | `standards/03-ui-ux-design.md` |
| `developer` | Implementar código limpo, modular e testável aderente à spec e à stack. | `standards/04-coding-standards.md` + `standards/stacks/` |
| `code-reviewer` | Auditar diffs quanto a corretude, manutenibilidade e segurança (AppSec). | `standards/05-review-and-security.md` |
| `qa-engineer` | Projetar e executar estratégia de testes (TDD, unidade, integração, regressão). | `standards/06-qa-and-testing.md` |

## Ciclo Padrão (Spec → Plan → Build → Verify → Review)

1. **`architect`** cria ou atualiza `docs/SPEC.md`.
2. **`planner`** converte `docs/SPEC.md` em plano de tarefas pequenas e verificáveis.
3. **`ui-ux-designer`** (quando há interface) valida fluxos, estados e acessibilidade.
4. **`developer`** implementa seguindo `standards/04-coding-standards.md` e o módulo de stack aplicável em `standards/stacks/`.
5. **`qa-engineer`** valida cobertura, casos de borda e regressões conforme `standards/06-qa-and-testing.md`.
6. **`code-reviewer`** executa revisão final de qualidade e segurança conforme `standards/05-review-and-security.md`.

## Regras Invioláveis

- Nunca pule `docs/SPEC.md` em mudanças arquiteturais ou features com múltiplos módulos.
- Nunca altere requisitos silenciosamente: atualize `docs/SPEC.md` primeiro.
- **Regra da Sessão Limpa (Context Hygiene):** Após aprovar `docs/SPEC.md` e `docs/TASKS.md` (e `docs/DESIGN.md`, se houver UI), faça commit exclusivo da documentação (`docs: add spec and tasks`) e abra uma **nova sessão/chat limpo** antes de acionar o `developer`. Nunca inicie implementação pesada na sessão de planejamento com contexto carregado (> 50–60%).
- **TDD sob Demanda:** Aplique **TDD estrito (`Red → Green → Refactor`)** apenas em lógica crítica de segurança (auth, autorização, validação de input, parsers de vulnerabilidade/logs), regras centrais de negócio ou integrações sensíveis; para scripts simples, utilitários CLI, CRUD básico ou telas estáticas, use **testes pós-implementação** no `qa-engineer`.
- Execute **1 tarefa de `docs/TASKS.md` por vez** no papel de `developer`.
- Trate achados `Crítico` em `docs/REVIEW.md` como bloqueantes.

## Módulos de Stack Ativos neste Projeto
- Backend & Banco de Dados: `standards/stacks/stack-backend.md`
- Frontend: `standards/stacks/stack-frontend.md`
<!--
- DevOps & Infraestrutura: `standards/stacks/stack-devops-infra.md`
- Segurança & Automação de Redes: `standards/stacks/stack-sec-automation.md`
-->
