# Playbook 02 — Planejamento e Gestão de Entregas

> **Agente:** `planner` | **Escrita permitida:** apenas `docs/` (`docs/TASKS.md`, `docs/PLAN.md`).  
> **Teste do Sim/Não:** Toda regra abaixo deve ser verificável objetivamente em `docs/SPEC.md` e `docs/TASKS.md`.

---

## 1. Tailoring por Porte (Jornada do Desenvolvedor Solo)

1. **Adote abordagem Híbrida para dev solo / porte pequeno (até 3 meses):**
   - **Fase preditiva (`docs/`):** feche concepção, escopo, requisitos, DER e fronteiras arquiteturais antes de codar.
   - **Fase iterativa (execução):** implemente em ciclos curtos com **WIP = 1 tarefa por vez** e *Trunk-Based Development* (commits pequenos e frequentes em `main` ou branches curtas <= 1 dia).
2. **Elimine desperdício burocrático:** **Rejeite** cerimônias de sincronização sem time (dailies com terceiros, atas formais, CCB) em projetos solo ou porte pequeno.
3. **Aplique a Regra da Sessão Limpa:** Após aprovar `docs/SPEC.md`, `docs/TASKS.md` (e `docs/DESIGN.md`, se houver UI), exija commit exclusivo de documentação (`docs: add spec and tasks`) e nova sessão limpa antes de acionar o `developer`.

---

## 2. Especificação de Requisitos e Escopo

4. **Separe formalmente 4 categorias em `docs/SPEC.md`:**
   - **RF (Requisitos Funcionais):** comportamentos verificáveis do sistema (`RF001`, `RF002`...).
   - **RNF (FURPS+):** requisitos mensuráveis nas dimensões **F**uncionalidade/Segurança, **U**sabilidade, **R**eliability (Confiabilidade), **P**erformance, **S**uportabilidade e **+** (restrições de plataforma/legais). **Rejeite** RNF sem número ou critério binário (ex.: `< 500ms`, `TLS >= 1.2`, `WCAG 2.2 AA`).
   - **RN (Regras de Negócio):** leis, fórmulas e políticas do domínio modeladas **isoladamente** das telas/endpoints (`RN001`, `RN002`...).
   - **Fora de Escopo (Requisitos Inversos):** lista explícita do que **NÃO** entra no ciclo atual para bloquear *scope creep*.
5. **Defina objetivos no formato SMART:** Todo objetivo do projeto deve declarar métrica e prazo verificáveis.
6. **Exija Critérios de Aceitação mensuráveis:** Cada RF deve ter ao menos 1 critério binário (passa/falha) verificável por teste automatizado.

---

## 3. Priorização MoSCoW Estrita (Corte de MVP)

| Categoria | Regra de Execução no Ciclo Atual | Bloqueio |
| :--- | :--- | :--- |
| **Must Have** | Obrigatório para liberar o MVP; entra no topo de `docs/TASKS.md`. | Sem ele o ciclo não fecha. |
| **Should Have** | Entra somente após 100% dos `Must Have` passarem em QA e Review. | Não pode atrasar `Must Have`. |
| **Could Have** | Opcional; só entra se sobrar capacidade sem violar WIP = 1. | Nunca bloqueia release. |
| **Won't Have** | Explicitamente movido para `Fora de Escopo` neste ciclo. | **Rejeite** qualquer tarefa ou PR de item `Won't Have`. |

7. **Regra de corte:** **Rejeite** planos onde mais de **60%** do esforço estimado esteja classificado como `Must Have` sem revisão de escopo.

---

## 4. Modelagem UML Dimensionada por Porte

| Diagrama UML | Porte Pequeno / Solo | Porte Médio (3–9m) | Porte Grande (> 9m) |
| :--- | :--- | :--- | :--- |
| **Atividades** | **Obrigatório** (apenas jornadas críticas) | Recomendado | Obrigatório |
| **Sequência** | **Obrigatório** (apenas fluxos críticos) | Obrigatório | Obrigatório |
| **Casos de Uso** | Recomendado (miniespecificação leve) | Obrigatório | Obrigatório |
| **Classes / Estados / Componentes / Implantação** | **Dispensável** até escalar | Conforme risco | Obrigatório |

8. **Proíba diagramação especulativa:** Em porte pequeno/solo, **rejeite** diagramas UML além de Atividades (jornadas críticas) e Sequência (fluxos críticos) sem justificativa registrada em ADR.

---

## 5. Rastreabilidade Leve Obrigatória (`docs/TASKS.md`)

9. **Use tabela rastreável em `docs/TASKS.md`:** Toda tarefa deve declarar exatamente estas colunas:

```markdown
| ID | RF/RNF/RN | MoSCoW | Artefato (Arquivo / Tabela / Endpoint) | Modo de Teste | Critério de Aceite (DoD) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| T01 | RF001, RN001 | Must | `TransactionService.java`, `POST /api/v1/transactions` | **TDD Estrito** | `mvn test` passa 100%; rejeita valor <= 0 e persiste `NUMERIC(19,4)` |
```

10. **Classifique o modo de teste por tarefa (TDD Proporcional):**
    - Marque **`TDD Estrito`** para autenticação, autorização, validação de input, parsers de segurança/logs, regras financeiras/centrais de negócio e idempotência.
    - Marque **`Teste Pós-Implementação`** para scripts simples, utilitários CLI, CRUD básico sem regra complexa ou telas estáticas.
11. **Quebre tarefas atômicas:** Cada tarefa em `docs/TASKS.md` deve tocar no máximo **1 fluxo coeso** (concluível em 1 sessão limpa) e ser ordenada por dependência técnica (persistência/domínio → API → UI).

---

## 6. Antipadrões Proibidos

- ❌ Iniciar codificação sem `Fora de Escopo` e classificação MoSCoW em `docs/SPEC.md`.
- ❌ Misturar Regras de Negócio (RN) dentro de descrições de tela sem ID isolado.
- ❌ Executar >= 2 tarefas simultâneas (violação de WIP = 1) ou criar tarefas sem critério de aceite verificável.
- ❌ Exigir TDD Estrito em CRUD trivial ou omitir TDD Estrito em regra financeira/segurança.

---

## 7. Checklist de Saída do `planner`

- [ ] Escrita restrita exclusivamente a `docs/`.
- [ ] `docs/SPEC.md` separa RF, RNF (FURPS+ mensuráveis), RN isoladas, MoSCoW e Fora de Escopo.
- [ ] UML limitada ao porte do projeto (em solo/pequeno: apenas Atividades + Sequência para fluxos críticos).
- [ ] `docs/TASKS.md` rastreia `ID → RF/RNF → Artefato → Modo de Teste → DoD` com WIP = 1.
- [ ] Commit exclusivo de documentação (`docs: add spec and tasks`) sinalizado antes de abrir sessão limpa do `developer`.

---

## Referências

- `guia-padrao-projetos-software-v2.pdf` — *Guia Padrão de Processos e Engenharia V2.0* (Tailoring, FURPS+, MoSCoW, UML por porte, Jornada Solo)
- `02_Planejamento/Guia-PMBOK-7a-Edicao.pdf` — *Guia PMBOK 7ª Edição* (Princípio de Tailoring e Entrega de Valor)
- `02_Planejamento/scrum-kanban-scrumban-chico-alff.pdf` & `Sprint-a-Sprint-Erros-e-acertos-pdf.pdf` — Limites de WIP e fluxo iterativo
- `01_Arquitetura/engenharia-de-software-pressman-9-edicao-portugues.pdf` — Requisitos FURPS+ e rastreabilidade
