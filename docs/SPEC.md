# SPEC — Finora (MVP: Controle Financeiro Pessoal)

> **Agente:** `architect` | **Versão:** 1.0.0 | **Status:** Aguardando aprovação  
> **Fontes:** Pesquisa Qualitativa e Personas Cooper (Atividade 6), Proposta de Desenvolvimento de Interface (IHC), Fluxo de Interação — Registrar Despesa Diária (Atividade 8), `standards/01-architecture.md`, `standards/stacks/stack-backend.md`, `standards/stacks/stack-frontend.md`.

---

## 1. Contexto e Necessidade de Negócio

O **Finora** é uma aplicação web mobile-first de controle financeiro pessoal projetada para eliminar a sobrecarga cognitiva, a fricção operacional e a insegurança relatadas por usuários reais (pesquisa qualitativa com 13 participantes pelo método *Goal-Directed Design* de Alan Cooper).

### 1.1 Problemas Empíricos Endereçados pelo MVP
- **Sobrecarga cognitiva e excesso de campos (P6, P9, P10, P12, P13):** formulários longos e telas poluídas dificultam o registro rápido de gastos no ponto de compra (Lei de Hick-Hyman e Carga Cognitiva).
- **Perda acidental de dados (P6, P9, P11, P13):** toques fora de modais ou falhas momentâneas descartam dados digitados sem aviso (Abismo de Execução).
- **Falta de feedback e risco de duplicidade (P1, P2, P7):** ausência de confirmação inequívoca leva o usuário a tocar repetidas vezes em "Salvar", gerando lançamentos duplicados (Abismo de Avaliação).
- **Ergonomia e acessibilidade visual (P4, P6, P8, P12, P13):** áreas de toque pequenas (violação da Lei de Fitts) e diferenciação de entradas/saídas baseada apenas em cor verde/vermelha excluindo pessoas com daltonismo (violação de WCAG 2.2 — 1.4.1).
- **Insegurança em ações destrutivas (P7):** medo de perder histórico financeiro por falta de confirmações explícitas e trilha de auditoria.

### 1.2 Objetivo da Primeira Fatia Vertical (MVP)
Entregar uma fatia vertical completa, segura, *stateless* e escalável que permita ao usuário autenticar-se com segurança, visualizar seu painel mensal enxuto, registrar despesas (e receitas) em poucos toques com garantia contra duplicidade e perda de dados, e gerenciar seu histórico com filtros, edição e exclusão segura.

---

## 2. Escopo e Não-Escopo (Priorização MoSCoW)

### Must Have (Obrigatório no MVP)
- **Autenticação segura e gestão de sessão:** cadastro (`nome`, `email`, `senha`), login, renovação automática de sessão com refresh token rotativo e logout com revogação.
- **Painel Financeiro enxuto (mensal):** exibição de saldo do mês selecionado, total de receitas, total de despesas, resumo simples de gastos por categoria (sem gráficos densos e sem dependência exclusiva de cor) e CTA principal em destaque **"Adicionar despesa"**.
- **Fluxo completo de Registro de Transação (`EXPENSE` / `INCOME`):**
  - Pré-seleção de `EXPENSE` ao acionar **"Adicionar despesa"** (com alternância simples para `INCOME`).
  - Formulário enxuto: `Valor`, `Categoria`, `Data` (padrão = data atual, editável, sem datas futuras) e `Descrição` (opcional).
  - Preservação de rascunho no cliente contra toques fora do modal e falhas de rede.
  - Validação por campo com mensagens específicas preservando os demais dados.
  - Estado `"Salvando..."` com bloqueio de duplo envio + `Idempotency-Key` no backend.
  - Recuperação de erro com opção de tentar novamente, revisar dados ou cancelar.
  - Cancelamento seguro com confirmação explícita quando houver dados preenchidos.
  - Confirmação inequívoca (`"Despesa salva"` / `"Receita salva"`) e atualização imediata do Painel e do Histórico.
- **Histórico de Movimentações:** listagem paginada ordenada por `occurred_at DESC, created_at DESC`, filtros por período (`from`/`to`), categoria (`categoryId`) e tipo (`EXPENSE`/`INCOME`), além de **edição** e **exclusão** (soft delete) com confirmação explícita e proteção anti-IDOR.
- **Catálogo fixo de categorias:** pré-populado via migration seed do Flyway, preparado no schema para evolução futura por usuário.
- **Conformidade WCAG 2.2 AA:** contraste mínimo `4.5:1`, alvos de toque `>= 48x48 dp`, navegação por teclado/foco visível e indicação semântica por texto + ícone (`+` / `-`) sem dependência exclusiva de cor.

### Should Have (Desejável no MVP se não comprometer prazo/qualidade)
- Navegação rápida de mês no Painel (mês anterior / atual / próximo até o mês corrente).
- Indicador percentual textual simples por categoria no resumo do Painel (ex.: `"Alimentação — R$ 420,00 (35%)"`).

### Could Have (Evoluções Pós-MVP)
- Ação de "Desfazer" (*undo*) temporária após exclusão (viabilizada pelo `deleted_at` já modelado no MVP).
- Criação/edição de categorias personalizadas pelo usuário (schema de `categories` já preparado).
- Modo claro/escuro e ajuste de tamanho de fonte nas preferências do usuário.

### Won't Have (Escopo Negativo Explícito — Fora do MVP)
- Integração bancária real (Open Finance, importação OFX/CSV, conciliação automática).
- Controle de orçamento mensal por limite/teto (geral ou por categoria).
- Metas financeiras / objetivos de economia.
- Contas a pagar, lançamentos recorrentes, agendamentos futuros e lembretes/notificações push.
- Relatórios avançados, gráficos complexos ou exportação PDF/Excel.
- CRUD de categorias personalizadas na interface ou API.
- Verificação de e-mail, fluxo de recuperação de senha ("esqueci minha senha") e login social (OAuth2).
- Multi-moeda (MVP opera exclusivamente em BRL `R$`).

---

## 3. Requisitos Funcionais (RF)

| ID | Requisito | Critério Verificável Principal |
| :--- | :--- | :--- |
| **RF-01** | **Cadastro de Usuário** | Permitir criar conta com `name` (2–100 chars), `email` válido (único, case-insensitive) e `password` (mín. 8 chars, com letra e número). Retorna `201 Created` + access token + cookie `HttpOnly` de refresh token. |
| **RF-02** | **Autenticação (Login)** | Autenticar por `email` + `password`. Em falha, retorna `401 Unauthorized` com mensagem genérica (sem enumerar e-mail existente). |
| **RF-03** | **Renovação e Revogação de Sessão** | Renovar access token via `POST /api/v1/auth/refresh` usando cookie `HttpOnly`, rotacionando o refresh token e invalidando o anterior. `POST /api/v1/auth/logout` revoga o token ativo e limpa o cookie. |
| **RF-04** | **Listagem de Categorias** | `GET /api/v1/categories` retorna categorias ativas do sistema (opcionalmente filtráveis por `type`), ordenadas por relevância/nome. |
| **RF-05** | **Painel Financeiro Mensal** | `GET /api/v1/dashboard/summary?month=YYYY-MM` retorna `totalIncome`, `totalExpense`, `balance` (`totalIncome - totalExpense`) e `expensesByCategory` (soma e percentual) considerando apenas transações ativas (`deleted_at IS NULL`) do usuário no mês. |
| **RF-06** | **Registro de Transação Idempotente** | `POST /api/v1/transactions` exige header `Idempotency-Key` (UUID v4), cria transação `EXPENSE` ou `INCOME` para o usuário autenticado, valida `amount > 0` (até 2 casas decimais), `categoryId` existente e compatível com `type`, e `occurredAt` não futuro. |
| **RF-07** | **Preservação de Rascunho e Cancelamento Seguro** | No frontend, toques fora do modal de transação não fecham nem limpam o formulário; rascunho persiste em `sessionStorage` durante a sessão até salvar, descartar com confirmação explícita ou fazer logout. |
| **RF-08** | **Histórico com Filtros e Paginação** | `GET /api/v1/transactions` lista transações ativas do usuário autenticado com filtros opcionais `from`, `to`, `categoryId`, `type`, ordenação fixa `occurred_at DESC, created_at DESC` e paginação `page` (0-indexed) e `size` (padrão 20, máx. 50). |
| **RF-09** | **Edição de Transação** | `PATCH /api/v1/transactions/{id}` permite atualizar `type`, `amount`, `categoryId`, `occurredAt` e `description` exclusivamente de transação ativa pertencente ao usuário autenticado, revalidando todas as invariantes. |
| **RF-10** | **Exclusão Segura (Soft Delete)** | `DELETE /api/v1/transactions/{id}` exige confirmação explícita na UI e marca `deleted_at = now()` no banco apenas se a transação pertencer ao usuário autenticado e ainda estiver ativa (`204 No Content`). |

---

## 4. Requisitos Não Funcionais (FURPS+)

| Categoria | ID | Requisito Mensurável |
| :--- | :--- | :--- |
| **Functionality (Segurança)** | **RNF-01** | **API Stateless & JWT:** `SessionCreationPolicy.STATELESS`; assinatura HMAC-SHA256 ou RSA com allowlist explícita (rejeitando `alg: none`); validação de `exp`, `iss`, `aud`; TTL do access token `<= 15 min`; refresh token opaco rotativo (TTL 7 dias) armazenado apenas como hash SHA-256 em banco; detecção de reuso revogando toda a família de tokens. |
| **Functionality (Segurança)** | **RNF-02** | **Proteção Anti-IDOR / BOLA:** 100% das queries e mutações de transações filtram por `user_id = :authenticatedUserId` extraído exclusivamente do `SecurityContext` (nunca de body/query/header). Tentativa de acesso a recurso de outro usuário retorna `404 Not Found` (sem vazar existência do ID). |
| **Functionality (Segurança)** | **RNF-03** | **Rate Limiting e Hash de Senhas:** Senhas com `BCryptPasswordEncoder` (strength >= 12). Rate limiting (Bucket4j) em `/api/v1/auth/**` (ex.: 10 req/min por IP) e mutações críticas (`/api/v1/transactions/**`, ex.: 60 req/min por usuário), retornando `429 Too Many Requests` + header `Retry-After`. |
| **Usability (IHC & WCAG 2.2)** | **RNF-04** | **Acessibilidade AA:** Contraste mínimo `4.5:1` (texto) e `3:1` (UI/foco); alvos de toque `>= 48x48 dp`; zero dependência exclusiva de cor (WCAG 1.4.1 — ícones `+`/`-` e rótulos textuais); erros inline vinculados via `aria-invalid="true"` e `aria-describedby`; anúncios de estado via `aria-live`; auditoria automatizada `vitest-axe` sem violações críticas/sérias nos fluxos principais. |
| **Usability (Performance UX)** | **RNF-05** | **Fluxo Rápido:** Registrar uma despesa a partir do Painel em até 3 interações principais (abrir -> preencher valor/categoria -> salvar), com feedback imediato `"Salvando..."` em `< 100 ms` na UI. |
| **Reliability** | **RNF-06** | **Precisão Monetária e Integridade:** Zero uso de `float`/`double` para valores monetários no backend e no frontend. PostgreSQL `NUMERIC(19,4)`, Java `BigDecimal` (`RoundingMode.HALF_EVEN`), JSON string decimal, formatação via `Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" })`. |
| **Reliability** | **RNF-07** | **Idempotência Concorrente:** Duplos cliques ou retries simultâneos com a mesma `Idempotency-Key` nunca criam registros duplicados; trava `IN_PROGRESS` impede race conditions; falhas `4xx`/`5xx` liberam a chave para correção/retry. |
| **Performance** | **RNF-08** | **Latência da API:** `p95 <= 300 ms` para `GET /dashboard/summary` e `GET /transactions` e `p95 <= 400 ms` para `POST /transactions` em carga normal de banco indexado. |
| **Supportability** | **RNF-09** | **Observabilidade e Erros Padronizados:** Logs estruturados em JSON com `correlationId` (header `X-Correlation-Id`) e zero PII/senhas/tokens/cookies; respostas de erro estritamente em `ProblemDetail` (RFC 7807) sem stack traces ou SQL; `/actuator/health` ativo sem expor detalhes internos em produção. |
| **+ Constraints** | **RNF-10** | **Restrições Arquiteturais:** Backend em Java 21 + Spring Boot 3 enxuto com `JdbcClient` (zero JPA/Hibernate), PostgreSQL + Flyway, Clean Architecture (domínio puro sem imports Spring/Jakarta/SQL). Frontend em React + TypeScript (`strict: true`, `noUncheckedIndexedAccess: true`, zero `any`) + Vite + Tailwind CSS + Zod. |

---

## 5. Arquitetura de Componentes e Fronteiras

### 5.1 Visão de Camadas e Direção de Dependências (Clean Architecture)

```mermaid
flowchart TD
    subgraph Frontend["Frontend (React + TS + Vite + Tailwind)"]
        UI["features/*/components (UI pura, WCAG 2.2)"]
        Hooks["features/*/hooks (Estado, Draft sessionStorage, Idempotency UUID)"]
        ModelFE["features/*/model (Zod schemas, formatadores BRL)"]
        ApiFE["features/*/api + shared/httpClient (Access Token em memória, credentials: include)"]
        UI --> Hooks
        UI --> ModelFE
        Hooks --> ApiFE
        ApiFE --> ModelFE
    end

    subgraph Backend["Backend (Java 21 + Spring Boot 3 Enxuto)"]
        subgraph Infra["infrastructure/ (Adapters & Frameworks)"]
            Web["web/ (@RestController, DTO records, RFC 7807 Advice)"]
            Sec["security/ (SecurityFilterChain, JwtService, RateLimitFilter)"]
            Pers["persistence/ (JdbcClient Repositories, SQL explícito)"]
        end
        subgraph App["application/ (Casos de Uso & Transações)"]
            UC["UseCases (Auth, Dashboard, Transactions, Idempotency)"]
        end
        subgraph Dom["domain/ (100% Java Puro — Zero Spring/SQL)"]
            Ent["Entities & Aggregates (User, Transaction, Category, RefreshToken)"]
            VO["Value Objects (Money, Email, TransactionDate, IdempotencyKey)"]
            Ports["Ports (Repository & Security Interfaces)"]
        end
        Web --> UC
        Sec --> Ports
        Pers --> Ports
        Pers --> Ent
        UC --> Ent
        UC --> VO
        UC --> Ports
    end

    DB[("PostgreSQL 16 + Flyway (3FN)")]
    ApiFE -->|"HTTPS REST + JSON + Cookie HttpOnly"| Sec
    Sec --> Web
    Pers -->|"JdbcClient (SQL parametrizado)"| DB
```

### 5.2 Estrutura de Pacotes Obrigatória
- **Backend (`com.finora`):**
  - `domain/auth/` (`User`, `RefreshToken`, `Email`, `PasswordHasher` port, `UserRepository` port, `RefreshTokenRepository` port)
  - `domain/finance/` (`Transaction`, `TransactionType`, `Category`, `CategoryType`, `Money`, `TransactionDate`, `DashboardSummary`, `TransactionRepository` port, `CategoryRepository` port)
  - `domain/idempotency/` (`IdempotencyRecord`, `IdempotencyStatus`, `IdempotencyRepository` port)
  - `application/auth/` (`RegisterUserUseCase`, `AuthenticateUserUseCase`, `RefreshSessionUseCase`, `LogoutUseCase`)
  - `application/finance/` (`CreateTransactionUseCase`, `ListTransactionsUseCase`, `UpdateTransactionUseCase`, `DeleteTransactionUseCase`, `GetDashboardSummaryUseCase`, `ListCategoriesUseCase`)
  - `infrastructure/web/` (controllers finos, request/response Java `record`s, `GlobalExceptionHandler` RFC 7807, `CorrelationIdFilter`)
  - `infrastructure/persistence/` (adaptadores `JdbcClient`, row mappers imutáveis)
  - `infrastructure/security/` (`SecurityConfig`, `JwtAuthenticationFilter`, `JwtTokenService`, `CookieService`, `RateLimitFilter`)
- **Frontend (`src/`):**
  - `app/` (router, auth provider em memória, layout mobile-first, error boundary)
  - `shared/` (`httpClient` com interceptor de refresh 401 único/enfileirado, formatadores BRL, componentes acessíveis base)
  - `features/auth/` (`api/`, `model/`, `hooks/`, `components/`)
  - `features/dashboard/` (`api/`, `model/`, `hooks/`, `components/`)
  - `features/transactions/` (`api/`, `model/`, `hooks/`, `components/` — incluindo modal de lançamento, gestão de rascunho em `sessionStorage`, chave `Idempotency-Key` por intenção e histórico com filtros/edição/exclusão)

---

## 6. Modelo de Domínio (DDD) e Invariantes

### 6.1 Linguagem Onipresente e Objetos de Valor
- **`Money` (VO imutável):** encapsula `BigDecimal amount` (escala 4 interna, escala 2 validada na entrada) e `CurrencyCode` (`BRL`). Invariante: `amount > 0` para valores de transação; operações de soma/subtração no painel usam `RoundingMode.HALF_EVEN`.
- **`TransactionDate` (VO imutável):** encapsula `LocalDate value`. Invariante: `value` obrigatório, não nulo, `value >= 2000-01-01` e `value <= LocalDate.now(ZoneOffset.UTC).plusDays(1)` no servidor (tolerância de `+1 dia` UTC para evitar falso positivo no fuso `America/Sao_Paulo`, que é validado estritamente contra "hoje" no cliente).
- **`Email` (VO imutável):** normaliza `trim().toLowerCase(Locale.ROOT)` e valida formato RFC simplificado (máx. 255 chars).
- **`Transaction` (Aggregate Root):** possui `id`, `userId`, `categoryId`, `type` (`EXPENSE` | `INCOME`), `money`, `occurredAt`, `description` (opcional, máx. 200 chars, trimmed), `createdAt`, `updatedAt`, `deletedAt`.
  - Invariante 1: somente mutável se `deletedAt == null` e se o `userId` corresponder ao ator autenticado.
  - Invariante 2: a categoria informada deve existir e ter `category.type == BOTH` ou `category.type == transaction.type`.
- **`RefreshToken` (Entity):** possui `id`, `userId`, `familyId`, `tokenHash`, `expiresAt`, `revokedAt`, `replacedByTokenId`.
  - Invariante: um token revogado nunca pode ser reutilizado; tentativa de uso dispara revogação em cascata de toda a `familyId`.

---

## 7. DER e Modelo Lógico de Dados (PostgreSQL — 3FN)

### 7.1 Diagrama Entidade-Relacionamento (DER)

```mermaid
erDiagram
    USERS ||--o{ REFRESH_TOKENS : "possui"
    USERS ||--o{ TRANSACTIONS : "registra"
    USERS ||--o{ CATEGORIES : "personaliza (futuro)"
    USERS ||--o{ IDEMPOTENCY_KEYS : "reserva"
    CATEGORIES ||--o{ TRANSACTIONS : "classifica"
    REFRESH_TOKENS ||--o| REFRESH_TOKENS : "substituido_por"

    USERS {
        uuid id PK
        varchar name "NOT NULL (100)"
        varchar email UK "NOT NULL (255)"
        varchar password_hash "NOT NULL (255)"
        timestamptz created_at "NOT NULL"
        timestamptz updated_at "NOT NULL"
    }

    REFRESH_TOKENS {
        uuid id PK
        uuid user_id FK "NOT NULL"
        uuid family_id "NOT NULL"
        char token_hash UK "NOT NULL (64)"
        timestamptz expires_at "NOT NULL"
        timestamptz revoked_at "NULL"
        uuid replaced_by_token_id FK "NULL"
        timestamptz created_at "NOT NULL"
        timestamptz updated_at "NOT NULL"
    }

    CATEGORIES {
        uuid id PK
        uuid user_id FK "NULL (sistema)"
        varchar name "NOT NULL (60)"
        varchar slug "NOT NULL (60)"
        varchar type "NOT NULL (EXPENSE|INCOME|BOTH)"
        varchar icon_key "NOT NULL (40)"
        boolean is_system "NOT NULL"
        timestamptz created_at "NOT NULL"
        timestamptz updated_at "NOT NULL"
    }

    TRANSACTIONS {
        uuid id PK
        uuid user_id FK "NOT NULL"
        uuid category_id FK "NOT NULL"
        varchar type "NOT NULL (EXPENSE|INCOME)"
        numeric amount "NOT NULL (19,4) > 0"
        char currency "NOT NULL ('BRL')"
        date occurred_at "NOT NULL"
        varchar description "NULL (200)"
        timestamptz created_at "NOT NULL"
        timestamptz updated_at "NOT NULL"
        timestamptz deleted_at "NULL"
    }

    IDEMPOTENCY_KEYS {
        uuid id PK
        uuid user_id FK "NOT NULL"
        uuid idempotency_key "NOT NULL"
        char request_hash "NOT NULL (64)"
        varchar status "NOT NULL (IN_PROGRESS|COMPLETED)"
        smallint response_status "NULL"
        jsonb response_body "NULL"
        timestamptz expires_at "NOT NULL"
        timestamptz created_at "NOT NULL"
        timestamptz updated_at "NOT NULL"
    }
```

### 7.2 Regras de Normalização (3FN), Constraints e Índices (Flyway)

- **Migration `V1__init_schema.sql`:**
  - Todas as tabelas possuem `PRIMARY KEY (id UUID)` e colunas de auditoria `created_at TIMESTAMPTZ NOT NULL DEFAULT now()` e `updated_at TIMESTAMPTZ NOT NULL DEFAULT now()`.
  - Nenhuma dependência transitiva ou atributo derivado armazenado (saldo e totais mensais são sempre calculados via agregação SQL sobre `transactions` onde `deleted_at IS NULL`, garantindo consistência estrita em 3FN).
  - **Integridade Referencial (`ON DELETE`):**
    - `refresh_tokens.user_id -> users(id) ON DELETE CASCADE`
    - `refresh_tokens.replaced_by_token_id -> refresh_tokens(id) ON DELETE SET NULL`
    - `categories.user_id -> users(id) ON DELETE CASCADE`
    - `transactions.user_id -> users(id) ON DELETE CASCADE`
    - `transactions.category_id -> categories(id) ON DELETE RESTRICT`
    - `idempotency_keys.user_id -> users(id) ON DELETE CASCADE`
  - **Constraints `CHECK` e `UNIQUE`:**
    - `users`: `UNIQUE (email)` (sempre salvo em lowercase).
    - `categories`: `CHECK (type IN ('EXPENSE', 'INCOME', 'BOTH'))`, `CHECK ((is_system = TRUE AND user_id IS NULL) OR (is_system = FALSE AND user_id IS NOT NULL))`, índice único parcial `uq_categories_system_slug ON categories (slug) WHERE user_id IS NULL` e `uq_categories_user_slug ON categories (user_id, slug) WHERE user_id IS NOT NULL`.
    - `transactions`: `CHECK (type IN ('EXPENSE', 'INCOME'))`, `CHECK (amount > 0)`, `CHECK (currency = 'BRL')`.
    - `idempotency_keys`: `UNIQUE (user_id, idempotency_key)`, `CHECK (status IN ('IN_PROGRESS', 'COMPLETED'))`.
  - **Índices Compostos Orientados a Consulta:**
    - `idx_refresh_tokens_family ON refresh_tokens (family_id)`
    - `idx_refresh_tokens_user_active ON refresh_tokens (user_id) WHERE revoked_at IS NULL`
    - `idx_tx_user_active_occurred ON transactions (user_id, occurred_at DESC, created_at DESC) WHERE deleted_at IS NULL`
    - `idx_tx_user_active_category ON transactions (user_id, category_id, occurred_at DESC) WHERE deleted_at IS NULL`
    - `idx_tx_user_active_type_occurred ON transactions (user_id, type, occurred_at DESC) WHERE deleted_at IS NULL`
    - `idx_idempotency_expires_at ON idempotency_keys (expires_at)`

- **Migration `V2__seed_system_categories.sql`:**
  - Seed idempotente (`ON CONFLICT DO NOTHING`) com UUIDs determinísticos para as 8 categorias iniciais do sistema (`is_system = TRUE`, `user_id = NULL`):
    1. `Alimentação` (`slug: alimentacao`, `type: EXPENSE`, `icon_key: utensils`)
    2. `Transporte` (`slug: transporte`, `type: EXPENSE`, `icon_key: car`)
    3. `Moradia` (`slug: moradia`, `type: EXPENSE`, `icon_key: home`)
    4. `Saúde` (`slug: saude`, `type: EXPENSE`, `icon_key: heart-pulse`)
    5. `Lazer` (`slug: lazer`, `type: EXPENSE`, `icon_key: film`)
    6. `Educação` (`slug: educacao`, `type: EXPENSE`, `icon_key: book-open`)
    7. `Salário/Renda` (`slug: salario-renda`, `type: INCOME`, `icon_key: wallet`)
    8. `Outros` (`slug: outros`, `type: BOTH`, `icon_key: tag`)

---

## 8. Contrato de API REST (`/api/v1`)

### 8.1 Convenções Globais
- **Base URL:** `/api/v1`
- **Content-Type:** `application/json; charset=utf-8`
- **Autenticação:** Header `Authorization: Bearer <accessToken>` para todas as rotas protegidas.
- **Cookie de Refresh Token:** `finora_refresh_token` (`HttpOnly`, `SameSite=Lax`, `Path=/api/v1/auth`, `Secure=true` em produção / configurável via propriedade em `localhost`, `Max-Age=604800`).
- **Correlação:** Header opcional `X-Correlation-Id` (gerado no servidor se ausente) ecoado na resposta e nos logs JSON.
- **Formato de Erros (RFC 7807 — `application/problem+json`):**
  ```json
  {
    "type": "https://finora.app/errors/validation-error",
    "title": "Dados inválidos",
    "status": 400,
    "detail": "Verifique os campos destacados.",
    "instance": "/api/v1/transactions",
    "code": "VALIDATION_ERROR",
    "correlationId": "8f1c9a12-4d3e-4c1a-9a21-0c8b1e234567",
    "errors": [
      { "field": "amount", "message": "Informe um valor maior que zero." }
    ]
  }
  ```

### 8.2 Endpoints de Autenticação (`/api/v1/auth`)

| Método | Rota | Auth | Request / Response | Códigos |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/register` | Pública (Rate limit) | **Req:** `{ "name": "Lucas Silva", "email": "lucas@email.com", "password": "Password123" }`<br>**Res (201):** `{ "accessToken": "<jwt>", "expiresIn": 900, "user": { "id": "uuid", "name": "Lucas Silva", "email": "lucas@email.com" } }` + `Set-Cookie: finora_refresh_token` | `201`, `400`, `409` (e-mail já cadastrado), `429` |
| `POST` | `/api/v1/auth/login` | Pública (Rate limit) | **Req:** `{ "email": "lucas@email.com", "password": "Password123" }`<br>**Res (200):** igual ao `/register` + `Set-Cookie: finora_refresh_token` | `200`, `400`, `401` (credenciais inválidas), `429` |
| `POST` | `/api/v1/auth/refresh` | Cookie `HttpOnly` (Rate limit) | **Req:** corpo vazio + cookie `finora_refresh_token`<br>**Res (200):** `{ "accessToken": "<novo-jwt>", "expiresIn": 900, "user": { ... } }` + novo `Set-Cookie` (token rotacionado) | `200`, `401` (ausente, expirado, revogado ou reuso detectado), `429` |
| `POST` | `/api/v1/auth/logout` | Cookie `HttpOnly` ou Bearer | **Req:** corpo vazio<br>**Res (204):** sem corpo + `Set-Cookie: finora_refresh_token=; Max-Age=0` | `204` |
| `GET` | `/api/v1/auth/me` | Bearer | **Res (200):** `{ "id": "uuid", "name": "Lucas Silva", "email": "lucas@email.com" }` | `200`, `401` |

### 8.3 Endpoints de Categorias (`/api/v1/categories`)

| Método | Rota | Auth | Request / Response | Códigos |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/categories?type=EXPENSE\|INCOME` | Bearer | **Res (200):** `{ "items": [ { "id": "uuid", "name": "Alimentação", "slug": "alimentacao", "type": "EXPENSE", "iconKey": "utensils", "isSystem": true } ] }` (quando `type=EXPENSE`, retorna categorias `EXPENSE` e `BOTH`; análogo para `INCOME`). | `200`, `400`, `401` |

### 8.4 Endpoints do Painel Financeiro (`/api/v1/dashboard`)

| Método | Rota | Auth | Request / Response | Códigos |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/dashboard/summary?month=YYYY-MM` | Bearer | `month` opcional (padrão: mês atual em `America/Sao_Paulo`).<br>**Res (200):**<br>`{ "month": "2026-04", "currency": "BRL", "totalIncome": "3200.00", "totalExpense": "1450.50", "balance": "1749.50", "expensesByCategory": [ { "categoryId": "uuid", "categoryName": "Alimentação", "iconKey": "utensils", "total": "620.00", "percentage": "42.74" } ] }` | `200`, `400`, `401` |

### 8.5 Endpoints de Transações (`/api/v1/transactions`)

| Método | Rota | Auth | Request / Response | Códigos |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/transactions` | Bearer + Header `Idempotency-Key: <uuid-v4>` (Rate limit) | **Req:** `{ "type": "EXPENSE", "amount": "45.90", "categoryId": "uuid", "occurredAt": "2026-04-12", "description": "Almoço" }`<br>**Res (201):** `{ "id": "uuid", "type": "EXPENSE", "amount": "45.90", "currency": "BRL", "category": { "id": "uuid", "name": "Alimentação", "iconKey": "utensils" }, "occurredAt": "2026-04-12", "description": "Almoço", "createdAt": "2026-04-12T15:30:00Z", "updatedAt": "2026-04-12T15:30:00Z" }` | `201` (ou replay com header `Idempotency-Replayed: true`), `400`, `401`, `409` (chave em andamento ou payload divergente), `422` (categoria incompatível com tipo), `429` |
| `GET` | `/api/v1/transactions` | Bearer | **Query params:** `from` (`YYYY-MM-DD`), `to` (`YYYY-MM-DD`), `categoryId` (`UUID`), `type` (`EXPENSE`\|`INCOME`), `page` (padrão `0`, min `0`), `size` (padrão `20`, min `1`, máx `50`).<br>**Res (200):** `{ "items": [ ...TransactionResponse ], "page": 0, "size": 20, "totalElements": 42, "totalPages": 3 }` | `200`, `400` (ex.: `from > to` ou `size > 50`), `401` |
| `GET` | `/api/v1/transactions/{id}` | Bearer | **Res (200):** `TransactionResponse` (apenas se `user_id == authUser` e `deleted_at IS NULL`). | `200`, `401`, `404` |
| `PATCH` | `/api/v1/transactions/{id}` | Bearer (Rate limit) | **Req:** campos atualizáveis (`type`, `amount`, `categoryId`, `occurredAt`, `description` — validação completa das invariantes resultantes).<br>**Res (200):** `TransactionResponse` atualizado. | `200`, `400`, `401`, `404`, `422`, `429` |
| `DELETE` | `/api/v1/transactions/{id}` | Bearer (Rate limit) | Soft delete (`deleted_at = now()`) filtrado por `id` e `user_id`.<br>**Res (204):** sem corpo. | `204`, `401`, `404`, `429` |

### 8.6 Operação e Saúde
- `GET /actuator/health` (Pública, retorna apenas `{"status":"UP"}` sem detalhes de datasource/disco em produção).

### 8.7 Mapeamento de Mensagens de Validação (Alinhado à Atividade 8)
- `amount` ausente, `<= 0` ou formato inválido: `"Informe um valor maior que zero."`
- `categoryId` ausente ou inexistente: `"Selecione uma categoria."`
- `occurredAt` ausente, formato inválido ou data futura: `"Verifique a data informada."`
- `description` acima de 200 caracteres: `"A descrição deve ter no máximo 200 caracteres."`

---

## 9. Modelo de Ameaças (STRIDE + OWASP API/Web)

| Ameaça (STRIDE / OWASP) | Vetor de Ataque | Mitigação Obrigatória no Finora |
| :--- | :--- | :--- |
| **Broken Object Level Authorization (IDOR / BOLA)** | Usuário A tenta ler (`GET`), editar (`PATCH`) ou excluir (`DELETE`) transação do Usuário B manipulando `{id}`. | Toda query SQL inclui `AND user_id = :authenticatedUserId` vindo do `SecurityContext`. Retorno uniforme `404 Not Found` para não vazar existência do ID. Testes TDD dedicados de isolamento entre usuários. |
| **Spoofing / Roubo de Sessão (JWT & Refresh)** | Roubo de token via XSS (`localStorage`), falsificação de JWT (`alg: none`), ou reuso de refresh token roubado. | Access token mantido apenas em memória no React (TTL 15 min); refresh token em cookie `HttpOnly; Secure; SameSite=Lax`; validação estrita de algoritmo/assinatura/`iss`/`aud`/`exp`; rotação obrigatória + detecção de reuso revogando toda a `family_id`. |
| **Tampering / Duplicidade Financeira** | Duplo clique ou replay de `POST /transactions` gerando cobrança/registro duplicado ou corrida concorrente. | Trava `Idempotency-Key` (`UNIQUE (user_id, idempotency_key)`) com estado `IN_PROGRESS` -> `COMPLETED` + SHA-256 do payload; `409 Conflict` em corrida ou payload divergente; botão desabilitado na UI durante envio. |
| **Injection (SQLi / XSS)** | Payloads maliciosos em `description`, `name` ou parâmetros de filtro. | `JdbcClient` exclusivamente com parâmetros nomeados (`:param`), zero concatenação SQL. No React, zero `dangerouslySetInnerHTML` / `innerHTML` e validação de entrada com Zod. |
| **Brute Force / Denial of Service** | Ataque de força bruta em `/auth/login`, enumeração de contas ou flood de criação de transações. | Rate limiting via Bucket4j em `/api/v1/auth/**` e mutações (`429` + `Retry-After`); `BCrypt` custo >= 12; mensagem genérica no login; paginação limitada a `size <= 50`. |
| **Information Disclosure** | Vazamento de stack traces, nomes de tabelas, PII ou tokens em respostas HTTP ou logs. | `ProblemDetail` (RFC 7807) sanitizado; logs JSON estruturados com `correlationId` e máscara/exclusão estrita de `password`, `Authorization`, `Cookie` e `email` em logs de debug; zero segredos em `VITE_*`. |
| **CSRF em Rotas com Cookie** | Site malicioso aciona `POST /api/v1/auth/refresh` ou `/logout` aproveitando cookie `HttpOnly`. | Cookie `SameSite=Lax`, CORS com allowlist estrita de origens (`allowCredentials: true` apenas para origens confiáveis) e exigência de header customizado `X-Requested-With: finora-web` nas rotas de cookie (`/refresh` e `/logout`). |

---

## 10. Fluxos Críticos (Diagramas de Sequência)

### 10.1 Registro de Despesa Diária (Caminho Feliz, Validação, Idempotência e Retry)

```mermaid
sequenceDiagram
    actor U as Usuário
    participant UI as Frontend (React + Zod)
    participant API as Backend (Controller + UseCase)
    participant DB as PostgreSQL (JdbcClient)

    U->>UI: Toca em "Adicionar despesa"
    UI-->>U: Abre modal (EXPENSE pré-selecionado, data=hoje)
    Note over UI: Toques fora do modal não fecham.<br/>Rascunho salvo em sessionStorage.

    U->>UI: Preenche valor, categoria, descrição e toca em "Salvar"
    UI->>UI: Valida com Zod (valor > 0, categoria, data <= hoje)
    alt Dados inválidos no cliente
        UI-->>U: Exibe erro inline por campo e mantém dados
    else Dados válidos
        UI->>UI: Desabilita botão ("Salvando...") e gera/reutiliza Idempotency-Key (UUID)
        UI->>API: POST /api/v1/transactions (Bearer + Idempotency-Key)
        API->>DB: INSERT idempotency_keys (status = IN_PROGRESS, request_hash)
        alt Chave já existe (CONFLICT)
            DB-->>API: Registro existente (status, request_hash, response_body)
            alt status == IN_PROGRESS
                API-->>UI: 409 Conflict (IDEMPOTENCY_IN_PROGRESS)
            else status == COMPLETED e hash igual
                API-->>UI: 201 Created (Idempotency-Replayed: true, resposta original)
            else status == COMPLETED e hash diferente
                API-->>UI: 409 Conflict (IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD)
            end
        else Chave reservada (IN_PROGRESS)
            API->>API: Valida invariantes de domínio (Money, TransactionDate, Category)
            alt Erro de validação (400/422) ou falha interna (5xx)
                API->>DB: DELETE idempotency_keys (libera chave para correção/retry)
                API-->>UI: 400/422/500 ProblemDetail (RFC 7807)
                UI-->>U: Mantém dados e exibe erro + opções (Tentar novamente / Revisar / Cancelar)
            else Sucesso
                API->>DB: BEGIN TX -> INSERT transactions -> UPDATE idempotency_keys (COMPLETED, 201, body) -> COMMIT
                API-->>UI: 201 Created (TransactionResponse)
                UI->>UI: Limpa rascunho do sessionStorage e invalida cache do Painel/Histórico
                UI-->>U: Exibe confirmação "Despesa salva" e atualiza Painel + Histórico
            end
        end
    end
```

### 10.2 Autenticação, Refresh Token Rotativo e Detecção de Reuso

```mermaid
sequenceDiagram
    actor U as Usuário
    participant UI as Frontend (Access Token em memória)
    participant API as AuthController / RefreshUseCase
    participant DB as PostgreSQL (refresh_tokens)

    UI->>API: Requisição protegida (Bearer expirado)
    API-->>UI: 401 Unauthorized
    UI->>API: POST /api/v1/auth/refresh (Cookie HttpOnly + X-Requested-With)
    API->>DB: SELECT refresh_tokens WHERE token_hash = SHA256(cookie)
    alt Token inexistente ou expirado
        API-->>UI: 401 Unauthorized (limpa cookie)
        UI-->>U: Redireciona para Login
    else Token já revogado (revoked_at IS NOT NULL — REUSO DETECTADO!)
        API->>DB: UPDATE refresh_tokens SET revoked_at = now() WHERE family_id = :familyId
        API-->>UI: 401 Unauthorized (limpa cookie + log de alerta de segurança)
        UI-->>U: Encerra sessão e redireciona para Login
    else Token válido e ativo
        API->>DB: BEGIN TX -> INSERT novo refresh_token (mesma family_id) -> UPDATE antigo (revoked_at=now(), replaced_by_token_id) -> COMMIT
        API-->>UI: 200 OK (novo Access Token JWT 15m + Set-Cookie novo Refresh Token)
        UI->>API: Repete requisição original com novo Access Token
    end
```

### 10.3 Edição e Exclusão (Soft Delete) com Proteção Anti-IDOR

```mermaid
sequenceDiagram
    actor U as Usuário
    participant UI as Frontend (Histórico)
    participant API as TransactionController / UseCase
    participant DB as PostgreSQL

    U->>UI: Seleciona "Excluir" em uma transação
    UI-->>U: Exibe diálogo explícito "Excluir lançamento?" (Cancelar / Excluir)
    U->>UI: Confirma "Excluir"
    UI->>API: DELETE /api/v1/transactions/{id} (Bearer)
    API->>API: Extrai authenticatedUserId do SecurityContext
    API->>DB: UPDATE transactions SET deleted_at = now(), updated_at = now() WHERE id = :id AND user_id = :authenticatedUserId AND deleted_at IS NULL
    alt rowsAffected == 0 (inexistente, já excluído ou de outro usuário)
        API-->>UI: 404 Not Found (ProblemDetail)
    else rowsAffected == 1
        API-->>UI: 204 No Content
        UI->>UI: Atualiza lista do Histórico e resumo do Painel
        UI-->>U: Confirma "Lançamento excluído"
    end
```

---

## 11. ADRs (Decisões Arquiteturais e Trade-offs)

| ADR | Decisão | Alternativas Descartadas | Consequências / Trade-offs |
| :--- | :--- | :--- | :--- |
| **ADR-001** | **Clean Architecture + `JdbcClient` sem JPA/Hibernate.** | Spring Data JPA / Hibernate. | Elimina N+1, lazy loading e vazamento de `@Entity` no domínio; exige escrita explícita de SQL e RowMappers (mitigado por Java `record`s e testes com Testcontainers). |
| **ADR-002** | **Dinheiro em `NUMERIC(19,4)` + `BigDecimal` + string decimal no JSON (BRL único).** | `DOUBLE` / `FLOAT` ou inteiro em centavos no banco. | Zero erro de arredondamento IEEE-754 e leitura direta no SQL; exige validação estrita de escala no input (máx. 2 casas decimais) e `RoundingMode.HALF_EVEN`. |
| **ADR-003** | **Access JWT (15 min) em memória + Refresh rotativo em cookie `HttpOnly` com detecção de reuso.** | JWT em `localStorage` ou sessão stateful em servidor. | Protege refresh token contra XSS mantendo API *stateless* para rotas de negócio; exige controle de CORS/cookie e uma consulta leve ao banco apenas no `/refresh`. |
| **ADR-004** | **Idempotência com trava `IN_PROGRESS` -> `COMPLETED`, TTL 24h e liberação em erro `4xx`/`5xx`.** | Dedup apenas no frontend ou cache em memória local (HashMap). | Funciona sob concorrência e múltiplas instâncias sem criar duplicatas e sem travar correções de erro do usuário; requer rotina/query simples para ignorar/limpar chaves expiradas. |
| **ADR-005** | **`occurred_at` como `DATE` civil + bloqueio de datas futuras com tolerância `+1 dia` UTC no servidor.** | `TIMESTAMPTZ` para data de compra. | Evita bugs de "compra de ontem" por diferença de fuso horário em agregações mensais; mantém regra de negócio consistente entre `America/Sao_Paulo` no cliente e UTC no servidor. |
| **ADR-006** | **Rascunho apenas no cliente (`sessionStorage`) + Soft Delete (`deleted_at`) em transações.** | Tabela de rascunhos no banco e `DELETE` físico. | Mantém o backend simples e rápido para o fluxo de rascunho (Atividade 8), enquanto `deleted_at` preserva trilha de auditoria e habilita futura funcionalidade de *undo* (Persona P7). |

---

## 12. Critérios de Aceite Testáveis (Mapeamento para QA e TDD)

### 12.1 Backend — TDD Estrito Obrigatório (`Red -> Green -> Refactor`)
1. **CA-01 (Domínio Monetário e Data):** `Money` rejeita `0`, negativos e `> 2` casas decimais no input; `TransactionDate` rejeita datas futuras além da tolerância; `DashboardSummary` calcula `balance = totalIncome - totalExpense` com exatidão decimal.
2. **CA-02 (Auth & Sessão):** `/register` persiste hash BCrypt (nunca senha pura) e rejeita e-mail duplicado com `409`; `/login` falha com `401` genérico; `/refresh` rotaciona token e, ao detectar reuso de token revogado, revoga toda a `family_id` e retorna `401`.
3. **CA-03 (Anti-IDOR / BOLA):** Usuário B recebe `404` ao chamar `GET`, `PATCH` ou `DELETE /api/v1/transactions/{idDoUsuarioA}`; `GET /transactions` e `GET /dashboard/summary` retornam exclusivamente dados do usuário autenticado.
4. **CA-04 (Idempotência):** Dois `POST /transactions` com mesma `Idempotency-Key` e mesmo payload criam exatamente 1 linha no banco e retornam o mesmo `id`; mesma chave com payload diferente retorna `409`; após erro `400` de validação, reenvio com a mesma chave e payload corrigido cria o registro com `201`.
5. **CA-05 (Soft Delete e Filtros):** Após `DELETE /transactions/{id}`, a linha permanece no PostgreSQL com `deleted_at IS NOT NULL`, deixa de aparecer em `GET /transactions` e no `GET /dashboard/summary`, e um segundo `DELETE` retorna `404`.
6. **CA-06 (Integração Real):** Migrations Flyway (`V1` e `V2`), constraints `CHECK`, índices e repositórios `JdbcClient` passam contra PostgreSQL real via Testcontainers.

### 12.2 Frontend — TDD Proporcional & Acessibilidade (Testing Library + `vitest-axe`)
7. **CA-07 (Fluxo de Despesa & Rascunho):** Abrir modal via `"Adicionar despesa"` pré-seleciona `EXPENSE` e data de hoje; clique no backdrop não fecha nem limpa os campos; cancelar com dados preenchidos exige confirmação (`"Descartar o preenchimento?"`).
8. **CA-08 (Validação, Retry e Duplo Submit):** Submeter valor `0` exibe `"Informe um valor maior que zero."` mantendo categoria/descrição; durante envio, botão fica desabilitado com `"Salvando..."`; em falha de rede, dados permanecem preenchidos com mensagem de recuperação e retry reutiliza a mesma `Idempotency-Key`.
9. **CA-09 (WCAG 2.2):** Componentes de Painel, Formulário de Transação e Histórico passam em `vitest-axe` sem violações; entradas/saídas exibem rótulo textual + sinal (`+`/`-`) além de cor; todos os controles interativos possuem alvo `>= 48x48 dp` e foco visível.
10. **CA-10 (Build & Qualidade):** `tsc --noEmit`, linter, `vitest` e `vite build` (frontend) e `mvn test` (backend) executam com zero erros e zero `any`.
