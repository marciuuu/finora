# Playbook 04 — Código Limpo e Padrões de Implementação

> **Agente:** `developer` | **Escopo:** código-fonte aderente a `docs/SPEC.md` (1 tarefa de `docs/TASKS.md` por vez).  
> **Teste do Sim/Não:** Toda regra abaixo deve ser verificável objetivamente no diff.

---

## 1. Nomes Significativos

1. **Revele a intenção no nome:** Escolha nomes que expliquem o que o dado representa ou o que a função faz sem exigir comentário.
2. **Proíba nomes crípticos:** **Rejeite** variáveis de uma letra (`x`, `d`, `a`, `b`), sufixos numerados (`d1`, `tmp2`, `data1`) ou abreviações opacas (`mgr`, `proc`, `val`, `info`), exceto índices triviais (`i`, `j`) em loops curtos.
3. **Use nomes pronunciáveis e buscáveis:** Substitua constantes numéricas/strings mágicas por constantes nomeadas (`MAX_RETRY_ATTEMPTS = 3`).
4. **Mantenha consistência léxica:** Use um único verbo por conceito em todo o repositório (não misture `fetch`, `get`, `retrieve` para a mesma operação).
5. **Padronize classes e métodos:** Nomeie classes/structs com substantivos (`VulnerabilityReport`) e funções/métodos com verbos (`parse_openvas_xml`).

---

## 2. Funções Pequenas e Coesas

6. **Faça uma única coisa:** Cada função executa uma responsabilidade em um único nível de abstração. **Rejeite** funções com mais de **40 linhas** ou que misturem I/O, regra de negócio e formatação/saída (`print`).
7. **Limite argumentos a no máximo 3:** Funções com 4+ parâmetros devem receber um objeto/dataclass/struct tipado.
8. **Proíba argumentos booleanos (*flag arguments*):** Se um `bool` muda o comportamento interno da função, divida em duas funções explícitas.
9. **Use retorno antecipado (*Guard Clauses*):** Valide entradas e falhas no topo e retorne/lance erro cedo. **Rejeite** aninhamento maior que **3 níveis**.
10. **Separe Comando de Consulta (CQS):** Funções que retornam valor não alteram estado; funções que alteram estado deixam o efeito explícito e não ocultam efeitos colaterais.

---

## 3. Tratamento de Erros e Fronteiras

11. **Nunca engula exceções:** **Rejeite** blocos `except: pass`, `catch {}` vazios ou retorno silencioso em caso de falha.
12. **Trate I/O explicitamente:** Toda leitura de arquivo, rede, subprocesso ou parsing deve validar entrada, capturar exceções específicas e propagar erro contendo a operação executada e o identificador seguro do recurso (nunca payload bruto, senha ou token).
13. **Não retorne nem passe `null`/`None` sem contrato:** Prefira coleções vazias, objetos especiais, tipos `Optional` explícitos ou exceções de domínio.
14. **Encapsule bibliotecas de terceiros:** Isole APIs externas atrás de adaptadores finos para evitar espalhar tipos de terceiros pelo domínio.

---

## 4. Comentários, Formatação e Classes

15. **Comente apenas o "porquê":** Remova comentários redundantes que repetem o código. Documente apenas decisões não óbvias, restrições externas ou alertas de consequência.
16. **Delete código comentado:** **Rejeite** blocos de código comentados no diff; o Git preserva o histórico.
17. **Mantenha classes pequenas e coesas:** **Rejeite** classes com > 5 atributos de instância ou que agrupem métodos sem ao menos 1 atributo em comum (extraia nova classe). Separe estruturas de dados (DTOs sem comportamento) de objetos (comportamento sobre estado privado).
18. **Respeite a Lei de Demeter:** Não encadeie chamadas atravessando múltiplos objetos internos (`a.getB().getC().doX()`).
19. **Aplique DRY no conhecimento de negócio:** Não duplique regras de negócio; prefira duplicação estrutural simples a abstrações prematuras.

---

## 5. Regra do Escoteiro e Disciplina de Diff

20. **Execute 1 tarefa de `docs/TASKS.md` por vez:** Mantenha o diff focado na tarefa atual.
21. **Não altere arquitetura silenciosamente:** Se descobrir necessidade de mudar contrato, camada ou dependência, pare e atualize `docs/SPEC.md` antes.
22. **Mantenha a base limpa:** Remova imports não utilizados, variáveis mortas e logs de debug (`print`, `console.log`) antes de concluir.

---

## 6. Matriz Rápida de Decisão (Faça vs. Rejeite)

| Aspecto | Faça (Aprovado) | Rejeite (Bloqueia Review) |
| :--- | :--- | :--- |
| **Tamanho de função** | <= 40 linhas, 1 responsabilidade, 1 nível de abstração | Função monolítica misturando I/O, regra e `print` |
| **Nomenclatura** | `parse_openvas_report(report_path, min_severity)` | `proc(d1, x)` com `tmp2`, `c1`, `c2` |
| **Abertura de arquivos** | `with open(path, encoding="utf-8") as fh:` + `try/except` | `open()` solto sem `with` e sem tratamento de erro |
| **Parâmetros** | Até 3 argumentos ou dataclass/struct tipado | 4+ parâmetros posicionais ou flag booleana oculta |
| **Erros** | Exceção específica com contexto seguro | `except: pass` ou erro não tratado em I/O |
| **Saída / Logs** | Retornar dados estruturados + logger configurável | `print()` espalhado dentro de regra de negócio |

---

## 7. Antipadrões Proibidos (Smells & Heuristics)

- ❌ Função monolítica (> 40 linhas) acoplando leitura de arquivo, regra de negócio e `print`/saída.
- ❌ Nomes crípticos (`x`, `d1`, `tmp2`) ou números mágicos espalhados.
- ❌ Exceções genéricas engolidas (`except Exception: pass`) ou ausência de tratamento em operações de I/O.
- ❌ Estado global mutável compartilhado entre funções/módulos.
- ❌ Mistura de refatoração cosmética em arquivos não relacionados com a tarefa atual.
- ❌ Retorno inconsistente (`None` em alguns caminhos, lista em outros) sem contrato tipado.

---

## 8. Checklist de Saída do `developer`

- [ ] Código 100% aderente a `docs/SPEC.md` e limitado à tarefa ativa de `docs/TASKS.md`.
- [ ] Módulo aplicável de `standards/stacks/` consultado (quando ativado no projeto).
- [ ] Nenhuma função acima de 40 linhas ou com aninhamento > 3 níveis.
- [ ] Todos os nomes revelam intenção; zero código morto/comentado ou `print` de debug.
- [ ] Erros de I/O e entradas inválidas tratados explicitamente com exceções específicas.
- [ ] Testes unitários criados via TDD (quando lógica crítica) ou tarefa pronta para testes pós-implementação no `qa-engineer`; suíte existente 100% verde.
- [ ] Nenhuma alteração arquitetural feita sem atualização prévia de `docs/SPEC.md`.

---

## Fontes de Referência

- `04_Codigo_Limpo/codigo-limpo-habilidades-praticas-agile-software-robert-martin.pdf` — *Código Limpo: Habilidades Práticas do Agile Software* (Robert C. Martin)
