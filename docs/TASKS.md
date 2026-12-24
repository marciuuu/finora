# TASKS — Finora (MVP: Controle Financeiro Pessoal)

> **Agente:** `planner` | **Versão:** 1.0.0 | **Status:** Aguardando aprovação  
> **Fontes:** `docs/SPEC.md` (v1.0.0), `CLAUDE.md`, `AGENTS.md`, `.agent/rules/core-workflow.md`, `standards/02-planning.md`, `standards/06-qa-and-testing.md`, `standards/stacks/stack-backend.md`, `standards/stacks/stack-frontend.md`.

---

## 1. Regras de Execução e Higiene de Sessão

- **WIP = 1 (Estrito):** O agente `developer` deve executar **exatamente 1 tarefa por vez**, em ordem sequencial de dependência, sem misturar backend e frontend na mesma tarefa.
- **Trunk-Based Development:** Commits pequenos e frequentes em `main` (ou branch curta `<= 1 dia`), sempre com a suíte da tarefa verde.
- **Regra da Sessão Limpa (Context Hygiene):** Após aprovação de `docs/SPEC.md` e `docs/TASKS.md` (e de `docs/DESIGN.md`, a ser gerado pelo `ui-ux-designer` antes da Fase 4), faça um **commit exclusivo de documentação** (`docs: add spec and tasks`) e inicie uma **nova sessão limpa** antes de acionar o `developer` em `T-01`.
- **TDD Sob Demanda (Proporcionalidade):**
  - **`TDD Estrito (Red -> Green -> Refactor)`:** Obrigatório em autenticação, autorização anti-IDOR, validação de input, precisão monetária (`BigDecimal` / formatador BRL), `Idempotency-Key` e regras do Dashboard.
  - **`Teste Pós-Implementação`:** Aplicado a bootstrap/boilerplate, migrations/seed de schema, wiring HTTP/roteamento, telas CRUD simples e pipeline CI.
- **Bloqueio de Scope Creep (`Won't Have`):** Rejeite qualquer PR ou tarefa fora do escopo do MVP (Open Finance, OFX/CSV, orçamentos/tetos, metas, recorrências, relatórios/gráficos complexos, CRUD de categorias, recuperação de senha, OAuth2, multi-moeda).
- **Pré-requisito da Fase 4 (Frontend):** Antes de iniciar `T-09`, o agente `ui-ux-designer` deve produzir `docs/DESIGN.md` com os tokens de tema (cores com contraste `>= 4.5:1`, tipografia, espaçamentos e alvos de toque `>= 48x48 dp`) para configuração do Tailwind CSS.

---

## 2. Mapa de Fases e Dependências

```mermaid
flowchart LR
    subgraph F1["Fase 1: Bootstrap Backend & DB"]
        T01["T-01: Bootstrap Spring + Health + Logs"]
        T02["T-02: Flyway V1/V2 + Testcontainers"]
        T01 --> T02
    end

    subgraph F2["Fase 2: Auth & Sessão"]
        T03["T-03: Domínio Auth + JWT + Security"]
        T04["T-04: Endpoints Auth + Refresh + Rate Limit"]
        T02 --> T03 --> T04
    end

    subgraph F3["Fase 3: Domínio & API Financeira"]
        T05["T-05: Domínio Financeiro + Categorias"]
        T06["T-06: POST Transações + Idempotency-Key"]
        T07["T-07: Histórico, Edição, Soft Delete Anti-IDOR"]
        T08["T-08: Dashboard Mensal"]
        T04 --> T05 --> T06 --> T07 --> T08
    end

    subgraph F4["Fase 4: Frontend (Requer docs/DESIGN.md)"]
        T09["T-09: Bootstrap React + Tokens + httpClient"]
        T10["T-10: Auth UI (Login/Cadastro/Sessão)"]
        T11["T-11: Painel Financeiro Mensal"]
        T12["T-12: Modal Despesa/Receita + Rascunho + Retry"]
        T13["T-13: Histórico + Filtros + Edição/Exclusão"]
        T08 --> T09 --> T10 --> T11 --> T12 --> T13
    end

    subgraph F5["Fase 5: CI & Gate Final"]
        T14["T-14: Pipeline CI Enxuto + SAST/Lint"]
        T15["T-15: Validação E2E CA-01..CA-10 + QA/Review"]
        T13 --> T14 --> T15
    end
```

---

## 3. Tabela Mestra de Rastreabilidade (MVP — WIP = 1)

| ID | Prioridade MoSCoW | Requisitos Cobertos (RF / RNF / CA) | Artefatos Esperados | Modo de TDD | Definition of Done (DoD) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **T-01** | Must Have | RNF-09, RNF-10 | `backend/pom.xml`, `docker-compose.yml` (PostgreSQL 16), `application.yml`, `FinoraApplication.java`, `CorrelationIdFilter.java`, `GlobalExceptionHandler.java` (RFC 7807), `logback-spring.xml` (JSON sem PII), `GET /actuator/health` | Teste Pós-Implementação | `docker compose up -d` sobe PostgreSQL 16; `mvn test` sobe contexto Spring sem JPA/Hibernate; `GET /actuator/health` retorna `200 {"status":"UP"}` sem detalhes internos; erros retornam `application/problem+json` com `correlationId` e zero stack trace. |
| **T-02** | Must Have | RF-04, RNF-06, RNF-07, RNF-08, RNF-10, CA-06 | `V1__init_schema.sql` (tabelas 3FN, FKs, `CHECK`, índices compostos), `V2__seed_system_categories.sql` (8 categorias idempotentes), `FlywayMigrationIT.java` (Testcontainers PostgreSQL 16) | Teste Pós-Implementação | Flyway aplica `V1` e `V2` limpos em PostgreSQL real via Testcontainers; constraints `CHECK (amount > 0)`, `UNIQUE (user_id, idempotency_key)` e índices parciais verificados por teste; `V2` popula exatamente 8 categorias de sistema; `mvn test` passa 100%. |
| **T-03** | Must Have | RF-01, RF-02, RF-03, RNF-01, RNF-03, RNF-10, CA-02, CA-06 | `domain/auth/` (`User`, `Email`, `RefreshToken`, ports `UserRepository`, `RefreshTokenRepository`, `PasswordHasher`), `infrastructure/persistence/` (`JdbcUserRepository`, `JdbcRefreshTokenRepository`), `infrastructure/security/` (`SecurityConfig`, `JwtTokenService`, `JwtAuthenticationFilter`, `BcryptPasswordHasher`) | **TDD Estrito (Red -> Green -> Refactor)** | Domínio `domain/auth/` tem zero imports Spring/Jakarta/SQL; `Email` normaliza lowercase; `BCrypt` custo `>= 12`; `JwtTokenService` valida assinatura/algoritmo (rejeita `alg: none`), `exp`, `iss`, `aud` com TTL `<= 15 min`; `SessionCreationPolicy.STATELESS`; testes unitários TDD + Testcontainers passam 100%. |
| **T-04** | Must Have | RF-01, RF-02, RF-03, RNF-01, RNF-03, RNF-09, CA-02 | `application/auth/` (`RegisterUserUseCase`, `AuthenticateUserUseCase`, `RefreshSessionUseCase`, `LogoutUseCase`), `infrastructure/web/auth/` (`AuthController`, DTO records), `CookieService.java`, `RateLimitFilter.java` (Bucket4j), rotas `POST /api/v1/auth/{register,login,refresh,logout}` e `GET /api/v1/auth/me` | **TDD Estrito (Red -> Green -> Refactor)** | `/register` retorna `201` + cookie `HttpOnly` e `409` em e-mail duplicado; `/login` retorna `401` genérico sem enumerar contas; `/refresh` rotaciona token, exige `X-Requested-With: finora-web` e revoga toda `family_id` em reuso; `/logout` revoga e limpa cookie; rate limit retorna `429` + `Retry-After`; zero PII/tokens em logs; `mvn test` passa 100%. |
| **T-05** | Must Have | RF-04, RF-06, RNF-06, RNF-10, CA-01, CA-06 | `domain/finance/` (`Money`, `TransactionDate`, `Transaction`, `TransactionType`, `Category`, `CategoryType`, `DashboardSummary`, ports), `JdbcCategoryRepository.java`, `ListCategoriesUseCase.java`, `CategoryController.java` (`GET /api/v1/categories?type=`) | **TDD Estrito (Red -> Green -> Refactor)** | Domínio `domain/finance/` tem zero imports Spring/SQL e zero `float`/`double`; `Money` rejeita `<= 0` e `> 2` casas decimais no input e usa `RoundingMode.HALF_EVEN`; `TransactionDate` rejeita datas futuras (`> UTC+1d`) e `< 2000-01-01`; `GET /api/v1/categories?type=EXPENSE` retorna `EXPENSE` + `BOTH`; `mvn test` passa 100%. |
| **T-06** | Must Have | RF-06, RNF-03, RNF-06, RNF-07, RNF-09, CA-04, CA-06 | `domain/idempotency/` (`IdempotencyRecord`, `IdempotencyStatus`, port), `JdbcIdempotencyRepository.java`, `JdbcTransactionRepository.java` (insert), `CreateTransactionUseCase.java`, `TransactionController.java` (`POST /api/v1/transactions`), rate limit em `/api/v1/transactions/**` | **TDD Estrito (Red -> Green -> Refactor)** | Header `Idempotency-Key` (UUID v4) obrigatório; retry com mesmo payload retorna `201` original + `Idempotency-Replayed: true` com 1 única linha no DB; payload divergente ou chave `IN_PROGRESS` retorna `409`; erro `400`/`422`/`5xx` libera chave para retry; categoria incompatível retorna `422`; mensagens exatas da seção 8.7; `mvn test` passa 100%. |
| **T-07** | Must Have | RF-08, RF-09, RF-10, RNF-02, RNF-03, RNF-08, CA-03, CA-05, CA-06 | `JdbcTransactionRepository.java` (find paginado/filtrado, findById, update, softDelete), `ListTransactionsUseCase.java`, `UpdateTransactionUseCase.java`, `DeleteTransactionUseCase.java`, `TransactionController.java` (`GET`, `GET /{id}`, `PATCH /{id}`, `DELETE /{id}`) | **TDD Estrito (Red -> Green -> Refactor)** | 100% das queries filtram `user_id = :authenticatedUserId` e `deleted_at IS NULL`; acesso/edição/exclusão por Usuário B retorna `404` (CA-03); `DELETE` grava `deleted_at` e segundo `DELETE` retorna `404` (CA-05); paginação valida `size <= 50` e `from <= to`, ordenando por `occurred_at DESC, created_at DESC`; `mvn test` passa 100%. |
| **T-08** | Must Have | RF-05, RNF-02, RNF-06, RNF-08, CA-01, CA-03, CA-05, CA-06 | `JdbcTransactionRepository.java` (agregação mensal por usuário/categoria), `GetDashboardSummaryUseCase.java`, `DashboardController.java` (`GET /api/v1/dashboard/summary?month=YYYY-MM`) | **TDD Estrito (Red -> Green -> Refactor)** | Agrega apenas transações ativas (`deleted_at IS NULL`) do usuário autenticado no mês; `balance = totalIncome - totalExpense` exato em `BigDecimal`; `expensesByCategory` retorna `total` e `percentage` (`HALF_EVEN`); valores serializados como string decimal; mês inválido retorna `400`; `mvn test` passa 100%. |
| **T-09** | Must Have | RF-03, RNF-01, RNF-04, RNF-10, CA-09, CA-10 | `frontend/` (`package.json`, `tsconfig.json` strict, `vite.config.ts`, `tailwind.config.ts` com tokens de `docs/DESIGN.md`, `eslint.config.*`), `src/app/` (Router, Layout mobile-first, ErrorBoundary), `src/shared/` (`httpClient.ts` com token em memória + fila única de refresh `401` + `X-Requested-With`, componentes base acessíveis `>= 48x48 dp`) | Teste Pós-Implementação | `tsc --noEmit`, lint, `vitest` e `vite build` passam sem erros e sem `any`; zero `VITE_*` sensíveis; zero `dangerouslySetInnerHTML`; `httpClient` envia `credentials: "include"` e `X-Requested-With: finora-web` e enfileira retries em `401`; componentes base passam `vitest-axe`. |
| **T-10** | Must Have | RF-01, RF-02, RF-03, RNF-01, RNF-04, RNF-10, CA-09 | `src/features/auth/` (`model/authSchemas.ts`, `api/authApi.ts`, `hooks/useAuth.tsx`, `components/LoginPage.tsx`, `components/RegisterPage.tsx`, `components/ProtectedRoute.tsx`) | **TDD Estrito (Red -> Green -> Refactor)** | Schemas Zod validam nome/email/senha com erros inline (`aria-invalid="true"`, `aria-describedby`); access token fica apenas em memória (zero `localStorage`); logout revoga no backend e limpa estado + `sessionStorage`; estados `loading`/`error` tratados; testes Testing Library (queries acessíveis) + `vitest-axe` passam 100%. |
| **T-11** | Must Have | RF-05, RNF-04, RNF-05, RNF-06, RNF-10, CA-09 | `src/shared/formatters/currency.ts` (`Intl.NumberFormat("pt-BR", BRL)`, zero float), `src/features/dashboard/` (`model/dashboardSchemas.ts`, `api/dashboardApi.ts`, `hooks/useDashboardSummary.ts`, `components/DashboardPage.tsx`, `components/CategorySummaryList.tsx`) | **TDD Estrito (Red -> Green -> Refactor)** | Formatador BRL opera sobre string decimal sem `float`; resposta validada com Zod; exibe saldo, receitas (`+`), despesas (`-`) com rótulo textual + ícone sem dependência exclusiva de cor; resumo por categoria com percentual textual; CTA `"Adicionar despesa"` `>= 48x48 dp`; estados `loading`/`empty`/`error` (+ retry); `vitest-axe` zero violações. |
| **T-12** | Must Have | RF-04, RF-06, RF-07, RNF-04, RNF-05, RNF-06, RNF-07, CA-07, CA-08, CA-09 | `src/features/transactions/` (`model/transactionSchemas.ts`, `api/transactionsApi.ts`, `api/categoriesApi.ts`, `hooks/useTransactionDraft.ts`, `hooks/useCreateTransaction.ts`, `components/TransactionModal.tsx`, `components/DiscardDraftDialog.tsx`) | **TDD Estrito (Red -> Green -> Refactor)** | `"Adicionar despesa"` abre modal com `EXPENSE` e data de hoje; clique no backdrop não fecha nem limpa; rascunho persiste em `sessionStorage`; cancelar com dados exibe `"Descartar o preenchimento?"`; validação exibe mensagens exatas da seção 8.7 preservando demais campos; envio desabilita botão com `"Salvando..."` e reutiliza `Idempotency-Key` UUID v4 em retries; falha oferece Tentar novamente / Revisar / Cancelar; sucesso exibe `"Despesa salva"` / `"Receita salva"` e atualiza Painel/Histórico; `vitest-axe` zero violações. |
| **T-13** | Must Have | RF-04, RF-08, RF-09, RF-10, RNF-04, RNF-06, CA-09 | `src/features/transactions/` (`hooks/useTransactionsList.ts`, `hooks/useUpdateTransaction.ts`, `hooks/useDeleteTransaction.ts`, `components/TransactionsHistoryPage.tsx`, `components/TransactionFilters.tsx`, `components/DeleteConfirmDialog.tsx`) | Teste Pós-Implementação | Listagem paginada ordenada por data/criação com estados `loading`/`empty`/`error`; filtros por período (`from`/`to`), categoria e tipo; edição via `PATCH` preservando validações; exclusão exige diálogo `"Excluir lançamento?"`, chama `DELETE`, exibe `"Lançamento excluído"` e atualiza Histórico e Painel; `vitest-axe` zero violações. |
| **T-14** | Must Have | RNF-10, CA-10 | `.github/workflows/ci.yml`, configurações de lint/SAST enxutas (ex.: SpotBugs/Checkstyle ou Maven Enforcer no backend; ESLint + `tsc --noEmit` no frontend) | Teste Pós-Implementação | Pipeline executa build + `mvn test` (backend com Testcontainers) e `tsc --noEmit` + lint + `vitest` + `vite build` (frontend) + verificação estática/segurança (zero segredos commitados, zero `any`); execução local e definição YAML validadas sem erros. |
| **T-15** | Must Have | RF-01..RF-10, RNF-01..RNF-10, CA-01..CA-10 | `docs/QA-REPORT.md` (`qa-engineer`), `docs/REVIEW.md` (`code-reviewer`) | Teste Pós-Implementação | 100% dos critérios `CA-01` a `CA-10` evidenciados com comandos reais de teste; zero testes pulados/flaky; `docs/REVIEW.md` sem achados `Crítico` ou `Médio` (AppSec, Clean Architecture, anti-IDOR, zero PII em logs, WCAG 2.2 AA). |
| **T-16** | Should Have *(somente após 100% dos Must Have)* | RF-05 | `src/features/dashboard/components/MonthSelector.tsx` e integração com `useDashboardSummary` | Teste Pós-Implementação | Permite navegar entre mês anterior, atual e próximo (bloqueando meses futuros além do mês corrente) com alvos `>= 48x48 dp`, navegação por teclado e `vitest-axe` sem violações. |

---

## 4. Detalhamento Atômico por Tarefa (Guia para Sessão Limpa do `developer`)

### Fase 1 — Bootstrap do Backend & Persistência

#### `T-01` — Bootstrap do Backend, Docker Compose, Observabilidade e Healthcheck
- **Prioridade:** `Must Have` | **Modo de TDD:** `Teste Pós-Implementação`
- **Dependências:** Nenhuma (primeira tarefa).
- **Requisitos:** `RNF-09`, `RNF-10`.
- **Escopo:**
  - Inicializar projeto Maven Java 21 + Spring Boot 3 enxuto em `backend/` (`spring-boot-starter-web`, `spring-boot-starter-jdbc`, `spring-boot-starter-validation`, `spring-boot-starter-security`, `spring-boot-starter-actuator`, `flyway-core`, `flyway-database-postgresql`, `postgresql`, `testcontainers`). **Proibido** adicionar `spring-boot-starter-data-jpa` ou Hibernate.
  - Criar `docker-compose.yml` na raiz com PostgreSQL 16 e variáveis configuráveis (sem senhas hardcoded de produção).
  - Configurar `application.yml` (datasource, Flyway habilitado, `/actuator/health` sem expor detalhes internos em perfil de produção, formato JSON estruturado de logs sem PII).
  - Implementar `CorrelationIdFilter` (lê ou gera `X-Correlation-Id`, coloca no MDC e devolve no header de resposta) e `GlobalExceptionHandler` retornando estritamente `ProblemDetail` (RFC 7807) sem stack traces ou SQL.
- **DoD:** `mvn test` executa e passa; teste de contexto valida `GET /actuator/health` -> `200 {"status":"UP"}`, eco de `X-Correlation-Id` e formato `application/problem+json` em rota inexistente/inválida.

#### `T-02` — Migrations Flyway (`V1` e `V2`) e Teste de Integração com Testcontainers
- **Prioridade:** `Must Have` | **Modo de TDD:** `Teste Pós-Implementação`
- **Dependências:** `T-01`.
- **Requisitos:** `RF-04`, `RNF-06`, `RNF-07`, `RNF-08`, `RNF-10`, `CA-06`.
- **Escopo:**
  - Criar `V1__init_schema.sql` em 3FN conforme `docs/SPEC.md` §7.2: tabelas `users`, `refresh_tokens`, `categories`, `transactions` (`NUMERIC(19,4)`, `CHECK (amount > 0)`, `deleted_at`), `idempotency_keys` (`UNIQUE (user_id, idempotency_key)`), todas as FKs com política `ON DELETE`, colunas de auditoria `created_at`/`updated_at` (`TIMESTAMPTZ`) e todos os índices compostos/parciais.
  - Criar `V2__seed_system_categories.sql` com `ON CONFLICT DO NOTHING` e UUIDs determinísticos para as 8 categorias iniciais (`Alimentação`, `Transporte`, `Moradia`, `Saúde`, `Lazer`, `Educação`, `Salário/Renda`, `Outros`).
  - Criar teste de integração com Testcontainers (PostgreSQL 16) validando aplicação limpa do Flyway, seed das 8 categorias e rejeição de violações de `CHECK`/`UNIQUE`.
- **DoD:** `mvn test` sobe PostgreSQL real via Testcontainers, aplica `V1` e `V2` e valida constraints + seed com 100% de aprovação.

---

### Fase 2 — Autenticação & Segurança de Sessão (Backend)

#### `T-03` — Domínio de Auth, Persistência `JdbcClient`, JWT e `SecurityConfig`
- **Prioridade:** `Must Have` | **Modo de TDD:** `TDD Estrito (Red -> Green -> Refactor)`
- **Dependências:** `T-02`.
- **Requisitos:** `RF-01`, `RF-02`, `RF-03`, `RNF-01`, `RNF-03`, `RNF-10`, `CA-02`, `CA-06`.
- **Escopo:**
  - Implementar `domain/auth/` 100% puro: `Email` (normalização `trim().toLowerCase()`), `User`, `RefreshToken` (invariante de revogação), ports `UserRepository`, `RefreshTokenRepository` e `PasswordHasher`.
  - Implementar adaptadores `JdbcUserRepository` e `JdbcRefreshTokenRepository` com `JdbcClient` e SQL parametrizado nomeado (testados com Testcontainers).
  - Implementar `BcryptPasswordHasher` (custo `>= 12`), `JwtTokenService` (allowlist de algoritmo, rejeição de `alg: none`, validação de `exp`, `iss`, `aud`, TTL `<= 15 min`), `JwtAuthenticationFilter` e `SecurityConfig` (`SessionCreationPolicy.STATELESS`, CORS por allowlist com `allowCredentials: true`, rotas públicas restritas a `/api/v1/auth/**` e `/actuator/health`).
- **DoD:** Ciclo `Red -> Green -> Refactor` seguido; zero imports Spring/Jakarta/SQL em `domain/auth/`; testes unitários cobrem JWT expirado, assinatura inválida, `alg: none`, `iss`/`aud` inválidos e `Email` inválido; testes Testcontainers validam `JdbcUserRepository` e `JdbcRefreshTokenRepository`; `mvn test` passa 100%.

#### `T-04` — Casos de Uso e API de Auth (Register, Login, Refresh Rotativo, Logout, Me) + Rate Limit
- **Prioridade:** `Must Have` | **Modo de TDD:** `TDD Estrito (Red -> Green -> Refactor)`
- **Dependências:** `T-03`.
- **Requisitos:** `RF-01`, `RF-02`, `RF-03`, `RNF-01`, `RNF-03`, `RNF-09`, `CA-02`.
- **Escopo:**
  - Implementar `RegisterUserUseCase`, `AuthenticateUserUseCase`, `RefreshSessionUseCase` (rotação transacional + detecção de reuso revogando toda `family_id` + alerta de segurança em log sem PII) e `LogoutUseCase`.
  - Implementar `CookieService` (`finora_refresh_token` com `HttpOnly`, `SameSite=Lax`, `Path=/api/v1/auth`, `Secure` configurável por ambiente, `Max-Age=604800`) e `AuthController` (`POST /register`, `POST /login`, `POST /refresh`, `POST /logout`, `GET /me`), exigindo header `X-Requested-With: finora-web` em `/refresh` e `/logout`.
  - Implementar `RateLimitFilter` (Bucket4j) para `/api/v1/auth/**` retornando `429 Too Many Requests` + `Retry-After` em `ProblemDetail`.
- **DoD:** Testes cobrem `CA-02` integralmente (hash BCrypt persistido, `409` em duplicidade, `401` genérico no login, rotação de refresh token, revogação em cascata da `family_id` em reuso, bloqueio sem `X-Requested-With`, `429` + `Retry-After`); `mvn test` passa 100%.

---

### Fase 3 — Domínio e API Financeira (Backend)

#### `T-05` — Domínio Financeiro Puro (`Money`, `TransactionDate`, `Transaction`) e API de Categorias
- **Prioridade:** `Must Have` | **Modo de TDD:** `TDD Estrito (Red -> Green -> Refactor)`
- **Dependências:** `T-04`.
- **Requisitos:** `RF-04`, `RF-06`, `RNF-06`, `RNF-10`, `CA-01`, `CA-06`.
- **Escopo:**
  - Implementar `domain/finance/` 100% puro: `Money` (`BigDecimal`, validação `> 0` e até 2 casas decimais na entrada, `RoundingMode.HALF_EVEN`, moeda `BRL`), `TransactionDate` (`LocalDate`, `>= 2000-01-01` e `<= UTC+1d`), `Transaction`, `TransactionType`, `Category`, `CategoryType`, `DashboardSummary` e ports `CategoryRepository` / `TransactionRepository`.
  - Implementar `JdbcCategoryRepository`, `ListCategoriesUseCase` e `CategoryController` (`GET /api/v1/categories?type=EXPENSE|INCOME` retornando categorias compatíveis + `BOTH`, ordenadas).
- **DoD:** Zero imports Spring/SQL e zero `float`/`double` em `domain/finance/`; testes TDD cobrem todos os valores de fronteira de `Money` (`0`, `-1`, `0.001`, `10.50`) e `TransactionDate` (hoje, `+1d`, `+2d`, `1999-12-31`); integração Testcontainers valida `GET /api/v1/categories`; `mvn test` passa 100%.

#### `T-06` — Registro Idempotente de Transações (`POST /api/v1/transactions`) + Rate Limit
- **Prioridade:** `Must Have` | **Modo de TDD:** `TDD Estrito (Red -> Green -> Refactor)`
- **Dependências:** `T-05`.
- **Requisitos:** `RF-06`, `RNF-03`, `RNF-06`, `RNF-07`, `RNF-09`, `CA-04`, `CA-06`.
- **Escopo:**
  - Implementar `domain/idempotency/` (`IdempotencyRecord`, `IdempotencyStatus`, port) e `JdbcIdempotencyRepository` com trava `IN_PROGRESS` -> `COMPLETED`, hash SHA-256 do payload e TTL 24h.
  - Implementar insert em `JdbcTransactionRepository`, `CreateTransactionUseCase` (validando existência e compatibilidade `category.type` vs `transaction.type` -> `422`, e liberando a chave de idempotência em erros `4xx`/`5xx`) e `POST /api/v1/transactions` com validação de header `Idempotency-Key` (UUID v4) e mensagens exatas da seção 8.7 de `docs/SPEC.md`.
  - Estender `RateLimitFilter` (Bucket4j) para mutações em `/api/v1/transactions/**` por usuário autenticado.
- **DoD:** Testes cobrem `CA-04` integralmente (replay retorna `201` + `Idempotency-Replayed: true` com 1 única linha no banco; chave `IN_PROGRESS` ou payload divergente retorna `409`; após `400`, retry com mesma chave e payload válido cria com `201`; categoria incompatível retorna `422`); `mvn test` passa 100%.

#### `T-07` — Histórico Paginado, Edição e Soft Delete com Proteção Anti-IDOR
- **Prioridade:** `Must Have` | **Modo de TDD:** `TDD Estrito (Red -> Green -> Refactor)`
- **Dependências:** `T-06`.
- **Requisitos:** `RF-08`, `RF-09`, `RF-10`, `RNF-02`, `RNF-03`, `RNF-08`, `CA-03`, `CA-05`, `CA-06`.
- **Escopo:**
  - Implementar em `JdbcTransactionRepository`: busca paginada com filtros opcionais (`from`, `to`, `categoryId`, `type`) ordenada por `occurred_at DESC, created_at DESC`, `findByIdAndUserId`, `update` e `softDelete` (`deleted_at = now()`).
  - Implementar `ListTransactionsUseCase` (validação `from <= to`, `page >= 0`, `1 <= size <= 50`), `UpdateTransactionUseCase` (revalidando todas as invariantes de domínio e compatibilidade de categoria) e `DeleteTransactionUseCase`.
  - Expor `GET /api/v1/transactions`, `GET /api/v1/transactions/{id}`, `PATCH /api/v1/transactions/{id}` e `DELETE /api/v1/transactions/{id}` extraindo `userId` exclusivamente do `SecurityContext`.
- **DoD:** Testes cobrem `CA-03` (Usuário B recebe `404` em `GET`/`PATCH`/`DELETE` de recurso do Usuário A e listagem isolada) e `CA-05` (`deleted_at IS NOT NULL` no PostgreSQL, ausência na listagem e `404` no segundo `DELETE`); `mvn test` passa 100%.

#### `T-08` — Painel Financeiro Mensal (`GET /api/v1/dashboard/summary`)
- **Prioridade:** `Must Have` | **Modo de TDD:** `TDD Estrito (Red -> Green -> Refactor)`
- **Dependências:** `T-07`.
- **Requisitos:** `RF-05`, `RNF-02`, `RNF-06`, `RNF-08`, `CA-01`, `CA-03`, `CA-05`, `CA-06`.
- **Escopo:**
  - Implementar agregação SQL mensal em `JdbcTransactionRepository` (filtrando `user_id = :userId`, `deleted_at IS NULL` e intervalo `[primeiroDiaMes, ultimoDiaMes]`).
  - Implementar `GetDashboardSummaryUseCase` (padrão = mês atual em `America/Sao_Paulo`, cálculo de `balance = totalIncome - totalExpense` e percentual por categoria em `BigDecimal` com `RoundingMode.HALF_EVEN`) e `DashboardController` (`GET /api/v1/dashboard/summary?month=YYYY-MM`).
- **DoD:** Testes cobrem precisão decimal (`CA-01`), isolamento entre usuários (`CA-03`), exclusão de itens com soft delete (`CA-05`), mês vazio retornando `"0.00"` e `expensesByCategory: []`, e `400` para formato de mês inválido; `mvn test` passa 100%.

---

### Fase 4 — Bootstrap do Frontend & Fluxos Conectados à API

> **Gate antes de `T-09`:** Validar que `docs/DESIGN.md` foi aprovado com os tokens visuais, paleta WCAG 2.2 AA (`>= 4.5:1`) e especificações de componentes.

#### `T-09` — Bootstrap do Frontend, Tokens do `DESIGN.md` e `httpClient`
- **Prioridade:** `Must Have` | **Modo de TDD:** `Teste Pós-Implementação`
- **Dependências:** `T-08` e `docs/DESIGN.md`.
- **Requisitos:** `RF-03`, `RNF-01`, `RNF-04`, `RNF-10`, `CA-09`, `CA-10`.
- **Escopo:**
  - Inicializar projeto Vite + React + TypeScript (`strict: true`, `noUncheckedIndexedAccess: true`, `noImplicitAny: true`) + Tailwind CSS configurado com os tokens de `docs/DESIGN.md` + Zod + React Router + Vitest + Testing Library + `vitest-axe` + ESLint em `frontend/`.
  - Criar estrutura `src/app/` (Router, Layout mobile-first com navegação acessível, `ErrorBoundary`) e `src/shared/` (`httpClient` com token em memória, `credentials: "include"`, `X-Requested-With: finora-web`, fila única de refresh em `401` evitando tempestade de refreshes, e componentes base acessíveis `Button`, `Input`, `Dialog`, `Alert` com alvos `>= 48x48 dp` e foco visível).
- **DoD:** `tsc --noEmit`, lint, `vitest` e `vite build` passam sem erros e sem `any`; zero `VITE_*` com segredos; `httpClient` testado para retry único após `401` + refresh; componentes base passam `vitest-axe`.

#### `T-10` — Fluxo de Autenticação no Frontend (Login, Cadastro e Sessão em Memória)
- **Prioridade:** `Must Have` | **Modo de TDD:** `TDD Estrito (Red -> Green -> Refactor)`
- **Dependências:** `T-09`.
- **Requisitos:** `RF-01`, `RF-02`, `RF-03`, `RNF-01`, `RNF-04`, `RNF-10`, `CA-09`.
- **Escopo:**
  - Implementar `src/features/auth/` (`model/authSchemas.ts`, `api/authApi.ts`, `hooks/useAuth.tsx`, `components/LoginPage.tsx`, `components/RegisterPage.tsx`, `components/ProtectedRoute.tsx`).
  - Manter access token exclusivamente em memória (reidratação de sessão no boot via `POST /api/v1/auth/refresh`), limpar estado e `sessionStorage` no logout, validar formulários com Zod e exibir erros inline vinculados via `aria-invalid="true"` + `aria-describedby`.
- **DoD:** Testes TDD cobrem schemas Zod, preservação de campos em erro, login/cadastro/logout, redirecionamento de rota protegida e ausência de tokens em `localStorage`; `vitest-axe` passa sem violações.

#### `T-11` — Painel Financeiro Mensal no Frontend
- **Prioridade:** `Must Have` | **Modo de TDD:** `TDD Estrito (Red -> Green -> Refactor)`
- **Dependências:** `T-10`.
- **Requisitos:** `RF-05`, `RNF-04`, `RNF-05`, `RNF-06`, `RNF-10`, `CA-09`.
- **Escopo:**
  - Implementar formatador monetário `src/shared/formatters/currency.ts` (string decimal -> `Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" })`, zero aritmética `float`).
  - Implementar `src/features/dashboard/` (`model/dashboardSchemas.ts`, `api/dashboardApi.ts`, `hooks/useDashboardSummary.ts`, `components/DashboardPage.tsx`, `components/CategorySummaryList.tsx`).
  - Exibir saldo, total de receitas e total de despesas com ícone + sinal (`+` / `-`) + rótulo textual (WCAG 1.4.1), resumo por categoria com percentual textual, CTA em destaque **"Adicionar despesa"** (`>= 48x48 dp`) e os 4 estados obrigatórios (`loading` com `aria-busy="true"`, `empty`, `error` com botão `Tentar novamente`, `success`).
- **DoD:** Testes TDD validam formatador BRL e schema Zod; testes de UI validam os 4 estados, ausência de dependência exclusiva de cor e `vitest-axe` sem violações.

#### `T-12` — Modal de Registro de Despesa/Receita (Rascunho, Idempotência, Retry e Cancelamento Seguro)
- **Prioridade:** `Must Have` | **Modo de TDD:** `TDD Estrito (Red -> Green -> Refactor)`
- **Dependências:** `T-11`.
- **Requisitos:** `RF-04`, `RF-06`, `RF-07`, `RNF-04`, `RNF-05`, `RNF-06`, `RNF-07`, `CA-07`, `CA-08`, `CA-09`.
- **Escopo:**
  - Implementar `src/features/transactions/` (`model/transactionSchemas.ts`, `api/categoriesApi.ts`, `api/transactionsApi.ts`, `hooks/useTransactionDraft.ts`, `hooks/useCreateTransaction.ts`, `components/TransactionModal.tsx`, `components/DiscardDraftDialog.tsx`).
  - Pré-selecionar `EXPENSE` e data atual local (`America/Sao_Paulo`) ao abrir via `"Adicionar despesa"`, permitindo alternar para `INCOME` (recarregando/filtrando categorias compatíveis).
  - Persistir rascunho em `sessionStorage`; bloquear fechamento ao tocar fora do modal (backdrop); exigir confirmação `"Descartar o preenchimento?"` ao cancelar com dados preenchidos.
  - Gerar UUID v4 (`crypto.randomUUID()`) por intenção e reutilizar no header `Idempotency-Key` durante retries; desabilitar botão exibindo `"Salvando..."`; em erro HTTP/rede preservar dados e oferecer **Tentar novamente**, **Revisar dados** ou **Cancelar**; em sucesso limpar rascunho, anunciar `"Despesa salva"` / `"Receita salva"` via `aria-live` e atualizar Painel/Histórico.
- **DoD:** Testes TDD cobrem `CA-07`, `CA-08` e `CA-09` integralmente (mensagens exatas da seção 8.7, backdrop bloqueado, diálogo de descarte, duplo submit bloqueado, reuso da mesma `Idempotency-Key` no retry, `vitest-axe` zero violações).

#### `T-13` — Histórico de Movimentações (Filtros, Paginação, Edição e Exclusão Segura)
- **Prioridade:** `Must Have` | **Modo de TDD:** `Teste Pós-Implementação`
- **Dependências:** `T-12`.
- **Requisitos:** `RF-04`, `RF-08`, `RF-09`, `RF-10`, `RNF-04`, `RNF-06`, `CA-09`.
- **Escopo:**
  - Implementar `hooks/useTransactionsList.ts`, `hooks/useUpdateTransaction.ts`, `hooks/useDeleteTransaction.ts`, `components/TransactionsHistoryPage.tsx`, `components/TransactionFilters.tsx` (`from`, `to`, `categoryId`, `type` + paginação) e `components/DeleteConfirmDialog.tsx`.
  - Conectar edição ao modal de transação via `PATCH /api/v1/transactions/{id}` e exclusão via `DELETE /api/v1/transactions/{id}` precedida obrigatoriamente pelo diálogo `"Excluir lançamento?"` (`Cancelar` / `Excluir`), exibindo confirmação `"Lançamento excluído"` e atualizando Histórico e Painel.
- **DoD:** Testes validam os 4 estados (`loading`/`empty`/`error`/`success`), filtros, paginação, edição, confirmação explícita de exclusão e `vitest-axe` sem violações.

---

### Fase 5 — Pipeline CI Enxuto & Validação Ponta a Ponta

#### `T-14` — Pipeline CI Enxuto (Build + Testes + SAST/Lint)
- **Prioridade:** `Must Have` | **Modo de TDD:** `Teste Pós-Implementação`
- **Dependências:** `T-13`.
- **Requisitos:** `RNF-10`, `CA-10`.
- **Escopo:**
  - Criar `.github/workflows/ci.yml` com jobs separados para `backend` (`mvn verify` / `mvn test` com suporte a Docker/Testcontainers + análise estática enxuta sem falsos positivos bloqueantes) e `frontend` (`npm ci`, `tsc --noEmit`, `npm run lint`, `npm test`, `npm run build`).
  - Adicionar checagem leve contra vazamento de segredos e uso proibido de `any` / `dangerouslySetInnerHTML` / `spring-boot-starter-data-jpa`.
- **DoD:** Todos os comandos definidos no workflow executam localmente com código de saída `0` (`CA-10`).

#### `T-15` — Validação Ponta a Ponta (`CA-01` a `CA-10`), QA Report e Code Review Final
- **Prioridade:** `Must Have` | **Modo de TDD:** `Teste Pós-Implementação` (executado por `qa-engineer` e `code-reviewer`)
- **Dependências:** `T-14`.
- **Requisitos:** `RF-01`..`RF-10`, `RNF-01`..`RNF-10`, `CA-01`..`CA-10`.
- **Escopo:**
  - `qa-engineer`: executar a suíte completa de backend (`mvn test`) e frontend (`vitest`, `vitest-axe`, `tsc --noEmit`, `vite build`), validar 100% dos cenários `CA-01` a `CA-10` (incluindo testes de fronteira e regressão) e gerar `docs/QA-REPORT.md`.
  - `code-reviewer`: auditar segurança AppSec (OWASP, anti-IDOR, JWT/refresh, idempotência, rate limit, logs sem PII), Clean Architecture (zero Spring em `domain/`, zero JPA) e WCAG 2.2 AA, emitindo `docs/REVIEW.md`.
- **DoD:** `docs/QA-REPORT.md` registra 100% de aprovação com zero testes ignorados; `docs/REVIEW.md` registra zero achados `Crítico` ou `Médio`.

---

### Backlog `Should Have` (Somente Após 100% dos `Must Have` Aprovados)

#### `T-16` — Navegação Rápida de Mês no Painel
- **Prioridade:** `Should Have` | **Modo de TDD:** `Teste Pós-Implementação`
- **Dependências:** `T-15` (100% dos `Must Have` aprovados em QA e Review).
- **Requisitos:** `RF-05`, `RNF-04`.
- **Escopo:** Adicionar controle acessível de troca rápida de mês (`mês anterior` / `atual` / `próximo` limitado ao mês corrente) no Painel Financeiro, atualizando a chamada `GET /api/v1/dashboard/summary?month=YYYY-MM`.
- **DoD:** Alvos `>= 48x48 dp`, bloqueio de mês futuro, testes de interação e `vitest-axe` passando 100%.

---

## 5. Matriz de Cobertura dos Critérios de Aceite (`CA-01` a `CA-10`)

| Critério | Descrição Resumida (`docs/SPEC.md` §12) | Tarefas Responsáveis |
| :--- | :--- | :--- |
| **CA-01** | Domínio monetário (`Money`), bloqueio de data futura (`TransactionDate`) e `balance` exato no Dashboard | `T-05`, `T-08`, `T-15` |
| **CA-02** | Auth (`/register`, `/login` 401 genérico, `/refresh` rotativo com revogação de `family_id` em reuso) | `T-03`, `T-04`, `T-15` |
| **CA-03** | Proteção anti-IDOR / BOLA (`404` uniforme em `GET`/`PATCH`/`DELETE` e isolamento em listagem/painel) | `T-07`, `T-08`, `T-15` |
| **CA-04** | Idempotência em `POST /transactions` (replay `201`, conflito `409`, liberação após erro `400`) | `T-06`, `T-15` |
| **CA-05** | Soft delete (`deleted_at IS NOT NULL`), ausência no Histórico/Painel e `404` no segundo `DELETE` | `T-07`, `T-08`, `T-15` |
| **CA-06** | Migrations Flyway (`V1` e `V2`), constraints e repositórios `JdbcClient` contra PostgreSQL real (Testcontainers) | `T-02`, `T-03`, `T-06`, `T-07`, `T-08`, `T-15` |
| **CA-07** | Fluxo de despesa (`EXPENSE` + data de hoje), backdrop bloqueado, rascunho em `sessionStorage` e descarte seguro | `T-12`, `T-15` |
| **CA-08** | Validação inline preservando dados, botão `"Salvando..."` anti-duplo submit e retry com mesma `Idempotency-Key` | `T-12`, `T-15` |
| **CA-09** | WCAG 2.2 AA (`vitest-axe` zero violações, `+`/`-` + rótulo textual, alvos `>= 48x48 dp`, foco visível) | `T-09`, `T-10`, `T-11`, `T-12`, `T-13`, `T-15` |
| **CA-10** | Build e qualidade (`tsc --noEmit`, lint, `vitest`, `vite build`, `mvn test` com zero erros e zero `any`) | `T-14`, `T-15` |

---

## 6. Riscos Técnicos e Mitigações

| Risco | Impacto | Mitigação Planejada |
| :--- | :--- | :--- |
| **`docs/DESIGN.md` ainda não gerado** | Bloqueia configuração fiel de tokens Tailwind em `T-09`. | Acionar `ui-ux-designer` para produzir `docs/DESIGN.md` antes do início da Fase 4 (pode ocorrer antes ou em paralelo à conclusão da Fase 3, sem quebrar WIP = 1 do `developer`). |
| **Concorrência de `401` no Frontend** | Múltiplas requisições simultâneas disparando `/auth/refresh` ao mesmo tempo podem causar falso alerta de reuso de refresh token e revogar a `family_id`. | Implementar em `T-09` uma promessa única compartilhada (*single-flight refresh queue*) no `httpClient` para serializar renovações concorrentes. |
| **Diferença de fuso horário (UTC vs `America/Sao_Paulo`)** | Falso positivo ao bloquear "data futura" perto da meia-noite. | Seguir `ADR-005`: cliente valida estritamente contra "hoje" em `America/Sao_Paulo`; servidor aceita tolerância `<= LocalDate.now(ZoneOffset.UTC).plusDays(1)` em `T-05`. |
| **Ambiente Docker para Testcontainers** | `T-02`..`T-08` e `T-14` exigem Docker ativo para PostgreSQL real. | Garantir Docker Desktop / daemon disponível localmente e runner Ubuntu com Docker no GitHub Actions (`T-14`). |

---

## 7. Checklist de Saída do `planner`

- [x] Escrita restrita exclusivamente a `docs/TASKS.md` (zero código-fonte criado ou alterado).
- [x] Execução incremental em fatias testáveis respeitando WIP = 1 e separação estrita entre tarefas de backend e frontend.
- [x] Rastreabilidade completa (`ID -> MoSCoW -> RF/RNF/CA -> Artefatos -> Modo de TDD -> DoD`) cobrindo 100% de `RF-01`..`RF-10`, `RNF-01`..`RNF-10` e `CA-01`..`CA-10`.
- [x] TDD Proporcional aplicado (`TDD Estrito` em Auth, anti-IDOR, validação, precisão monetária, `Idempotency-Key` e Dashboard; `Teste Pós-Implementação` em boilerplate, migrations, wiring, CRUD/UI simples e CI).
- [ ] **Próximo passo após sua revisão:** aprovar `docs/TASKS.md`, gerar `docs/DESIGN.md` (via `ui-ux-designer`, se desejar fechar toda a documentação agora), executar o commit exclusivo `docs: add spec and tasks` e abrir uma **nova sessão limpa** para iniciar o `developer` pela tarefa `T-01`.
