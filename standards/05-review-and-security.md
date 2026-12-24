# Playbook 05 — Code Review e Segurança (AppSec)

> `[REVISAR APÓS ADICIONAR PDFs DE OWASP/GOOGLE REVIEW]`  
> **Agente:** `code-reviewer` | **Escopo:** estritamente somente leitura no código; escreve apenas `docs/REVIEW.md`.  
> **Teste do Sim/Não:** Todo achado deve citar `arquivo:linha`, regra violada, impacto e correção objetiva.

---

## 1. Critérios de Revisão de Código (Google Code Review Guidelines)

1. **Corretude e aderência à Spec:** Rejeite mudanças que divirjam de `docs/SPEC.md`, omitam casos de borda ou introduzam regressões.
2. **Design e Modularidade:** Rejeite funções monolíticas (> 40 linhas), mistura de I/O com regra de negócio ou violação de limites arquiteturais (`standards/01-architecture.md`).
3. **Complexidade e Legibilidade:** Rejeite funções com aninhamento > 3 níveis, condicionais com > 3 cláusulas sem extração em função nomeada, nomes crípticos (`x`, `d1`, `tmp2`) ou abstrações sem 2º consumidor real.
4. **Testes Proporcionais ao Risco:** Rejeite como `Crítico` a ausência de testes em lógica crítica/segurança (TDD obrigatório) e como `Médio` a ausência de testes pós-implementação em CRUD/CLI/UI.
5. **Escopo do Diff:** Rejeite mudanças que misturem refatorações não solicitadas com correção de bug ou nova feature.

---

## 2. Regras Obrigatórias de Segurança (OWASP Top 10 / ASVS + InfoSec)

6. **Zero Segredos Hardcoded:** **Bloqueie** qualquer API key, senha, token, chave privada ou credencial embutida no código-fonte, testes ou histórico. Exija variáveis de ambiente ou cofre de segredos.
7. **Prevenção de Injeção (Command / SQL / Template):**
   - **Bloqueie** `subprocess.*(..., shell=True)` concatenando ou interpolando entrada externa, `os.system`, `eval` ou `exec`. Exija lista de argumentos (`shell=False`) e validação por allowlist.
   - **Bloqueie** concatenação/f-string em queries SQL/NoSQL. Exija queries parametrizadas (*prepared statements*).
8. **Controle de Acesso e Autenticação (Defesa em Profundidade):** Exija verificação de autenticação **e** autorização (RBAC/ownership) no servidor em toda ação sensível, seguindo o princípio do menor privilégio.
9. **Validação Estrita na Fronteira:** Valide tipo, formato, tamanho e faixa de toda entrada externa (HTTP, CLI, arquivos XML/JSON/CSV). **Bloqueie** *Path Traversal* (`../`) e *SSRF* (valide base path e allowlist de hosts).
10. **Criptografia e Dados Sensíveis:** Exija TLS >= 1.2 em trânsito, Argon2id/bcrypt para senhas e SHA-256+/AES-256-GCM; **bloqueie** MD5, SHA-1, DES e modo ECB para uso criptográfico, além de logs ou mensagens de erro que exponham senhas, tokens, stack traces internos ou PII.
11. **Segurança no Desenvolvimento e Auditoria:** Exija tratamento explícito de falhas (*fail closed*: em caso de erro de validação/permissão, negue acesso por padrão) e ausência de dependências conhecidamente vulneráveis.
12. **Monitoramento, Logs e Privacidade (NSM):** Garanta logs estruturados de eventos de segurança (autenticação, erros de acesso, ações críticas) sem registrar payloads sensíveis ou violar privacidade do usuário.

---

## 3. Classificação Obrigatória em `docs/REVIEW.md`

Todo parecer deve agrupar os achados estritamente nestas 3 prioridades:
- **`Crítico`** *(Bloqueia merge)*: vulnerabilidade de segurança (segredo hardcoded, injeção, bypass de acesso, fail-open), bug de produção, perda de dados, violação grave de contrato ou ausência total de testes em lógica crítica.
- **`Médio`** *(Corrigir antes do merge)*: função monolítica (> 40 linhas), falta de tratamento de erro em I/O, nomes crípticos que prejudicam manutenção, violação de camada, lacuna de caso de borda ou ausência de teste pós-implementação em CRUD/CLI/UI.
- **`Sugestão`** *(Não bloqueia)*: melhoria pontual de clareza, simplificação idiomática ou documentação complementar.

---

## 4. Formato Obrigatório de Cada Achado

```markdown
- **[Crítico | Médio | Sugestão]** `arquivo:linha` — **Regra violada:** <ID/seção do playbook>
  - **Problema:** descrição objetiva do defeito.
  - **Impacto:** risco técnico ou de segurança.
  - **Correção:** ação concreta para resolver.
```

---

## 5. Matriz de Segurança Rápida (OWASP + Defesa em Profundidade)

| Vetor | Padrão Seguro (Aprovar) | Padrão Inseguro (Bloquear como `Crítico`) |
| :--- | :--- | :--- |
| **Credenciais** | `os.environ["API_KEY"]` ou cofre de segredos | API key, senha ou token literal no código |
| **Subprocessos** | `subprocess.run(["cmd", arg], shell=False, check=True)` | `subprocess.run(f"cmd {user_input}", shell=True)` |
| **SQL / Queries** | Placeholders parametrizados (`WHERE id = ?`) | `f"SELECT ... WHERE id = {user_input}"` |
| **Arquivos / XML** | Validar caminho base + parser seguro (`defusedxml`) | `open(user_path)` sem validação ou XXE aberto |
| **Logs / Retorno** | Eventos estruturados sem segredos/PII | Incluir tokens/senhas em dicts, prints ou logs |
| **Falha de Controle** | *Fail-closed* (negar acesso em erro) | *Fail-open* (permitir em caso de exceção) |

---

## 6. Antipadrões Proibidos (Bloqueio Automático)

- ❌ Credencial, token ou API key literal no código-fonte.
- ❌ `subprocess` com `shell=True`, `os.system`, `eval`/`exec` ou SQL montado por concatenação com input.
- ❌ Falha silenciosa (`except: pass`) ou comportamento *fail-open* em checagem de segurança.
- ❌ Ausência de testes automatizados em lógica crítica/segurança (`Crítico`) ou ausência de validação pós-implementação em CRUD/CLI/UI (`Médio`).
- ❌ Revisor editando diretamente código de produção em vez de registrar o parecer em `docs/REVIEW.md`.
- ❌ Exposição de segredos em objetos de retorno, `print`, logs ou mensagens de erro ao usuário.

---

## 7. Checklist de Saída do `code-reviewer`

- [ ] Nenhum arquivo de código-fonte foi modificado; apenas `docs/REVIEW.md` foi escrito.
- [ ] Checklist OWASP (segredos, injeção, acesso, validação, logs/fail-closed) verificado linha a linha.
- [ ] Checklist de Código Limpo (`standards/04-coding-standards.md`) verificado.
- [ ] Existência de testes automatizados validada.
- [ ] Todos os achados possuem severidade (`Crítico` / `Médio` / `Sugestão`), `arquivo:linha`, regra violada e correção.
- [ ] Veredito final explícito: **APROVADO** (zero `Crítico` e zero `Médio` pendentes) ou **BLOQUEADO**.

---

## Fontes de Referência

- `05_CodeReview_e_Seguranca/Seguranca_dos_Sistemas_de_Informacao_Liv 2.pdf` — *Segurança dos Sistemas de Informação* (Centro Atlântico)
- `05_CodeReview_e_Seguranca/The Practice of Network.pdf` — *The Practice of Network Security Monitoring* (Richard Bejtlich)
- *OWASP Top 10 & ASVS* e *Google Engineering Practices — Code Review Guidelines* *(pendentes de adição em PDF — ver `05_CodeReview_e_Seguranca/PENDENTES.md`)*
