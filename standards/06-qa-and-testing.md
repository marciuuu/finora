# Playbook 06 — QA, TDD e Testes Automatizados

> **Agente:** `qa-engineer` | **Escopo:** escrita exclusiva em `tests/` e `docs/QA-REPORT.md`; terminal apenas para rodar testes.  
> **Teste do Sim/Não:** Toda regra abaixo deve ser verificável objetivamente na suíte de testes e no relatório de QA.

---

## 1. Pirâmide e Estratégia de Testes

1. **Priorize Testes de Unidade (Base):** Teste regras de negócio, parsers, validações e cálculos de forma isolada, rápida (milissegundos) e sem I/O real (banco, rede, disco).
2. **Use Testes de Integração nas Fronteiras (Meio):** Valide DAOs/repositórios, queries SQL, serialização HTTP e leitura de arquivos reais em ambiente controlado com limpeza de estado entre testes.
3. **Mantenha Testes de Sistema/E2E Enxutos (Topo):** Automatize apenas fluxos críticos ponta a ponta. Em testes de UI/Web, encapsule seletores e ações usando o padrão **Page Objects**.

---

## 2. TDD Sob Demanda (Proporcionalidade) e Feedback de Design

4. **Aplique o nível de teste proporcional ao risco:**
   - **TDD estrito (`Red → Green → Refactor` em *Baby Steps* — obrigatório):** ative **apenas** para lógica crítica de segurança (autenticação, autorização, validação de input, parsers de vulnerabilidade/logs), regras centrais de negócio ou integrações sensíveis.
   - **Testes pós-implementação (padrão):** para scripts simples, utilitários CLI, CRUD básico ou telas estáticas, implemente primeiro e valide em seguida com testes objetivos no `qa-engineer`.
5. **Use a dor do teste como sinal de design:** Se um teste unitário exigir > 3 mocks/stubs ou > 15 linhas de `Arrange` sem builder, reporte acoplamento excessivo em `docs/QA-REPORT.md` para refatoração arquitetural.
6. **Crie teste de regressão para todo bug:** Nenhum bug é considerado corrigido sem um teste automatizado que falhe antes da correção e passe depois.

---

## 3. Regras de Escrita de Testes Limpos (AAA + FIRST)

7. **Estruture todo teste em AAA:** Separe visualmente **Arrange** (cenário), **Act** (uma única chamada sob teste) e **Assert** (verificação clara do resultado).
8. **Garanta os 5 critérios FIRST:**
   - **Fast:** unidade roda em ms.
   - **Isolated:** nenhum teste depende da ordem de execução ou de estado mutado por outro teste.
   - **Repeatable:** determinístico em qualquer ambiente (injete relógio/IDs/aleatoriedade; proíba `sleep` arbitrário).
   - **Self-Validating:** resultado binário (`PASS`/`FAIL`) via asserções explícitas, sem inspeção manual de console.
   - **Timely:** entregue junto com a feature, nunca adiado para "depois".
9. **Use *Test Data Builders*:** Centralize a construção de objetos complexos de teste em builders/factories reutilizáveis para evitar duplicação de setup.
10. **Nomeie testes pelo comportamento:** Use nomes descritivos indicando cenário e resultado esperado (ex.: `test_parse_rejects_empty_xml_with_value_error`).

---

## 4. Dublês de Teste (Mocks, Stubs e Fakes)

11. **Mocke apenas fronteiras externas:** Use mocks/stubs para rede, e-mail, relógio, sistema de arquivos ou serviços externos. **Rejeite** mockar o próprio domínio ou objetos de valor simples.
12. **Teste comportamento, não implementação:** Valide saídas observáveis, mudanças de estado ou interações de contrato. **Rejeite** testes que apenas espelham a sequência interna de chamadas privadas.

---

## 5. Cobertura Obrigatória de Cenários

Todo critério de aceite de `docs/SPEC.md` deve cobrir no mínimo:
- **Caminho feliz (*happy path*)** com dados representativos.
- **Valores de fronteira (*boundary values*):** `0`, negativo, string vazia, coleção vazia, limite máximo, `None`/`null`.
- **Cenários de erro e segurança:** entradas malformadas, exceções de I/O, tentativas de injeção ou acesso negado.

---

## 6. Matriz de Decisão de Testes (Unidade vs. Integração vs. Sistema)

| Tipo | Quando Usar | O que Mockar / Isolar | Tempo Alvo |
| :--- | :--- | :--- | :--- |
| **Unidade** | Regras de negócio, parsers, validações, cálculos | Rede, disco, relógio, serviços externos | < 10 ms por teste |
| **Integração** | DAOs, queries SQL, leitura de arquivos, rotas HTTP | Apenas serviços de terceiros externos | < 500 ms por teste |
| **Sistema / E2E** | Fluxos críticos ponta a ponta (com Page Objects) | Pagamentos/APIs externas via sandbox | Poucos segundos |

---

## 7. Antipadrões Proibidos (Bloqueiam Aprovação de QA)

- ❌ Código de produção novo/alterado sem nenhum teste automatizado no nível aplicável (TDD estrito em lógica crítica; pós-implementação em CRUD/CLI/UI).
- ❌ Testes desabilitados (`@pytest.mark.skip`, `test.skip`) ou asserções comentadas para mascarar falhas.
- ❌ Testes intermitentes (*flaky*) dependentes de rede externa, relógio real ou ordem de execução.
- ❌ Testes sem asserção real (apenas executam o código sem validar saída ou exceção).
- ❌ `qa-engineer` editando código de produção diretamente em vez de reportar defeitos em `docs/QA-REPORT.md`.
- ❌ Mesmo bloco de setup (>= 5 linhas) repetido em >= 3 testes sem extração para fixture ou *Test Data Builder*.

---

## 8. Checklist de Saída do `qa-engineer`

- [ ] Escrita restrita exclusivamente a `tests/` e `docs/QA-REPORT.md`.
- [ ] Terminal utilizado exclusivamente para executar suítes de testes.
- [ ] Todos os critérios de aceite de `docs/SPEC.md` mapeados para testes automatizados.
- [ ] Casos de fronteira, entradas inválidas e cenários de erro cobertos.
- [ ] Suíte executada integralmente via terminal com **100% de aprovação** e zero testes ignorados.
- [ ] `docs/QA-REPORT.md` registrado com comando executado, total de testes, cobertura de cenários e eventuais falhas/riscos.

---

## Fontes de Referência

- `06_QA_e_Testes/test-driven-development.pdf` — *Test-Driven Development: Teste e Design no Mundo Real* (Maurício Aniche, Casa do Código)
- `06_QA_e_Testes/testes-automatizados-de-software-um-guia-pratico.pdf` — *Testes Automatizados de Software: Um Guia Prático* (Maurício Aniche, Casa do Código)
