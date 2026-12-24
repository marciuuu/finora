# Core Workflow Rule (Antigravity)

Ao trabalhar em qualquer projeto que adote o `ai-engineering-kit`, siga estritamente este fluxo:

## 1. Fonte de Verdade
- Consulte sempre `docs/SPEC.md` antes de implementar ou alterar comportamento. Se não existir para uma feature não trivial, crie-o primeiro usando o playbook `standards/01-architecture.md`.
- Consulte o playbook correspondente em `standards/` antes de cada etapa:
  - Arquitetura e contratos → `standards/01-architecture.md`
  - Planejamento e quebra de tarefas → `standards/02-planning.md`
  - UI/UX e acessibilidade → `standards/03-ui-ux-design.md`
  - Implementação e refatoração → `standards/04-coding-standards.md` (+ `standards/stacks/stack-*.md` aplicável)
  - Revisão de diff e segurança → `standards/05-review-and-security.md`
  - Testes automatizados e QA → `standards/06-qa-and-testing.md`
  - Documentação → `standards/07-documentation.md`

### Módulos de Stack Ativos neste Projeto
- Backend & Banco de Dados → `standards/stacks/stack-backend.md`
- Frontend → `standards/stacks/stack-frontend.md`
<!--
- DevOps & Infraestrutura → `standards/stacks/stack-devops-infra.md`
- Segurança & Automação de Redes → `standards/stacks/stack-sec-automation.md`
-->

## 2. Sequência de Execução
1. **Spec (`docs/SPEC.md`)**: entrevista "Grill-me" (5–8 perguntas) → objetivos, escopo, não-escopo, contratos, modelo de dados, riscos e critérios de aceite.
2. **Plano (`docs/TASKS.md`)**: tarefas pequenas, ordenadas por dependência e verificáveis (+ `docs/DESIGN.md`, quando houver UI).
3. **Sessão Limpa (Context Hygiene)**: faça commit exclusivo da documentação (`docs: add spec and tasks`) e inicie uma **nova sessão/chat limpo** para implementar. Nunca comece implementação pesada na mesma sessão de planejamento com contexto carregado (> 50–60%).
4. **Implementação + TDD sob Demanda**: código limpo, modular e aderente à spec (1 tarefa por vez). Use **TDD estrito (`Red → Green → Refactor`)** apenas para segurança crítica (auth, autorização, validação de input, parsers de vulnerabilidade/logs), regras centrais de negócio ou integrações sensíveis; use **testes pós-implementação** para scripts simples, CLI, CRUD básico ou telas estáticas.
5. **Verificação (QA + Review)**: testes automatizados passando + revisão de segurança e manutenibilidade sem achados `Crítico` ou `Médio`.

## 3. Restrições
- Não misture refatorações não solicitadas com correções de bug ou features novas.
- Não introduza segredos no código nem ignore erros silenciosamente.
- Sempre valide o resultado final com comandos reais de teste/lint antes de concluir.
