# Finora

[![CI](https://github.com/marciuuu/finora/actions/workflows/ci.yml/badge.svg)](https://github.com/marciuuu/finora/actions/workflows/ci.yml)

**Status:** MVP concluído — **projeto experimental de estudo e portfólio**.

Aplicação web de controle financeiro pessoal em reais (BRL) construída como **teste prático de desenvolvimento assistido por agentes de IA**, aplicando intencionalmente uma stack e padrões de arquitetura, segurança, testes e acessibilidade mais robustos do que o habitual para um MVP.

---

## Sobre o projeto e motivação

O **Finora** não tem pretensão comercial nem objetivo de substituir produtos consolidados de mercado. Ele foi concebido como um laboratório de engenharia de software para avaliar como conduzir um projeto full-stack de ponta a ponta com agentes de IA mantendo rigor técnico real:

- **Especificação antes do código:** requisitos, contratos HTTP, DER e critérios de aceite formalizados em [`docs/SPEC.md`](docs/SPEC.md) e quebrados em tarefas incrementais em [`docs/TASKS.md`](docs/TASKS.md).
- **Arquitetura e guardrails verificáveis:** decisões como *Clean Architecture* sem ORM/JPA, precisão monetária exata e bloqueio de padrões inseguros no frontend são validadas automaticamente no CI, e não apenas documentadas.
- **Revisão e QA independentes:** cada entrega passou por validação de testes ([`docs/QA-REPORT.md`](docs/QA-REPORT.md)) e auditoria de código e AppSec ([`docs/REVIEW.md`](docs/REVIEW.md)).

---

## Capturas de tela

> **Nota:** o diretório [`docs/screenshots/`](docs/screenshots/) está reservado para as capturas finais da aplicação (`landing.png`, `dashboard.png`, `transactions.png` e `register.png`), mas ainda não contém arquivos de imagem neste commit. Assim que as imagens forem adicionadas em `docs/screenshots/`, basta descomentar a tabela abaixo.

<!--
| Landing Page | Painel Financeiro |
| :---: | :---: |
| ![Landing Page do Finora](docs/screenshots/landing.png) | ![Painel Financeiro mensal](docs/screenshots/dashboard.png) |

| Movimentações | Cadastro de Conta |
| :---: | :---: |
| ![Histórico de Movimentações com filtros](docs/screenshots/transactions.png) | ![Tela de cadastro de conta](docs/screenshots/register.png) |
-->

---

## Funcionalidades do MVP

- **Landing Page e onboarding:** página de entrada para visitantes com preview interativo em BRL, fluxo de cadastro com tela de confirmação e tela dedicada de carregamento de sessão.
- **Autenticação com sessão protegida:** cadastro, login, renovação automática de sessão, consulta do usuário autenticado (`/api/v1/auth/me`) e logout com revogação de sessão.
- **Painel financeiro mensal (`/dashboard`):** exibição de saldo do mês, total de receitas (`+`), total de despesas (`-`), navegação entre meses (`?month=YYYY-MM`), gráfico **Donut em SVG puro** de gastos por categoria e card com as 5 últimas movimentações.
- **CRUD de movimentações (`/transactions`):** criação, listagem paginada e agrupada por data, edição (`PATCH`), exclusão com confirmação explícita e *soft delete* (`deleted_at`), além de filtros por tipo (`Todas`, `Receitas`, `Despesas`), categoria, período (`De`/`Até`) e busca textual.
- **Rascunho seguro no modal de lançamento:** persistência temporária de formulário em `sessionStorage` (isolada entre criação e edição), diálogo de confirmação ao descartar preenchimento e limpeza automática no logout.
- **Cálculo exato em BRL:** aritmética decimal exata sem ponto flutuante (`BigDecimal` + `NUMERIC(19,4)` no backend; `BigInt` + `Intl.NumberFormat` no frontend).

---

## Stack e arquitetura

| Camada | Tecnologias e versões | Decisões principais |
| :--- | :--- | :--- |
| **Backend** | Java 21, Spring Boot `3.4.3`, Spring Web, Spring Security, Spring Validation, Spring `JdbcClient`, Flyway, PostgreSQL 16, Bucket4j `8.14.0`, Logstash Logback Encoder `8.0` | Arquitetura limpa/modular (`domain` puro sem imports Spring/Jakarta/SQL), zero JPA/Hibernate (`maven-enforcer-plugin`), erros padronizados em RFC 7807 (`application/problem+json`) e logs JSON com `X-Correlation-Id`. |
| **Frontend** | React `19.1.0`, TypeScript `5.8.3` (`strict`), Vite `6.3.5`, Tailwind CSS `4.1.7`, React Router `7.6.0`, Zod `3.25.0`, Lucide React `0.511.0`, Motion `15.0.3` | Arquitetura por *features* (`auth`, `dashboard`, `transactions`, `landing`), tokens CSS centralizados em `frontend/src/app/tokens.css`, validação de schemas em runtime com Zod e suporte a `prefers-reduced-motion`. |
| **Qualidade e Testes** | JUnit 5, Spring Boot Test, Testcontainers (`postgres:16-alpine`), Vitest `3.1.4`, Testing Library `16.3.0`, `vitest-axe` `0.1.0`, Python `unittest` | Testes unitários de domínio/aplicação, testes de integração contra PostgreSQL 16 real (migrations Flyway, constraints, idempotência, anti-IDOR) e auditoria automatizada de acessibilidade WCAG 2.2 AA. |
| **CI e Segurança** | GitHub Actions (`.github/workflows/ci.yml`), `scripts/ci_guardrails.py`, ESLint `9.27.0` (`typescript-eslint` `strictTypeChecked` + `eslint-plugin-jsx-a11y`), Maven Enforcer `3.5.0` | Pipeline com 3 jobs independentes (`guardrails`, `backend`, `frontend`), permissão mínima (`contents: read`) e bloqueio estático de anti-padrões de segurança e arquitetura. |

---

## Segurança e guardrails

Os mecanismos abaixo estão implementados no código e cobertos por testes automatizados:

- **JWT e Refresh Token rotativo:** *access token* assinado com `HS256` em allowlist (rejeita `alg: none`, valida `iss`, `aud`, `exp`, `iat`, TTL `<= 900s`), mantido **apenas em memória** no frontend. *Refresh token* opaco persistido como hash `SHA-256` e trafegado em cookie `HttpOnly` (`SameSite=Lax`, `Path=/api/v1/auth`), com rotação atômica e revogação de toda a família (`family_id`) em caso de reuso.
- **Proteção CSRF e CORS restrito:** rotas com cookie (`/refresh` e `/logout`) exigem o header `X-Requested-With: finora-web`; CORS configurado por allowlist explícita sem wildcard (`*`).
- **Isolamento por usuário (anti-IDOR / BOLA):** o identificador do usuário é sempre extraído do `SecurityContext` (`@AuthenticationPrincipal`); consultas e mutações filtram `user_id` e retornam `404` uniforme para recursos inexistentes ou de terceiros.
- **Idempotência e concorrência:** `POST /api/v1/transactions` exige `Idempotency-Key` (UUID v4) com reserva transacional (`IN_PROGRESS` -> `COMPLETED` com *fencing token*); `PATCH` usa `SELECT ... FOR UPDATE`; o resumo do Dashboard executa em transação `readOnly` com `REPEATABLE_READ`.
- **Rate limiting e proteção contra abuso:** `RateLimitFilter` com Bucket4j protege endpoints de autenticação e mutações de transações retornando `429` (RFC 7807 + `Retry-After`), e a paginação limita `size <= 50`.
- **Guardrails automatizados (`scripts/ci_guardrails.py` + ESLint SAST):** bloqueiam arquivos sensíveis rastreados no Git, padrões de segredos vazados, dependências JPA/Hibernate no `pom.xml`, imports de infraestrutura em `domain/`, além de `any`, `@ts-ignore`, `@ts-nocheck`, `eval`, `innerHTML`, `dangerouslySetInnerHTML` e `localStorage` no código de produção do frontend.
- **Acessibilidade (WCAG 2.2 AA):** contraste mínimo `>= 4.5:1`, alvos interativos `>= 48px`, sinais textuais `+`/`-` combinados com ícones, foco visível (`:focus-visible`), `aria-live` e verificação com `vitest-axe` nas telas e fluxos principais.

---

## Como executar localmente

### Pré-requisitos

- **Java 21+** e **Maven 3.9+**
- **Node.js 22+** e **npm**
- **Docker** (com Docker Compose) — necessário para o PostgreSQL local e para os testes de integração via Testcontainers
- **Python 3.12+** — opcional, para executar os guardrails de CI localmente

### 1. Configurar variáveis de ambiente

Copie o arquivo de exemplo na raiz do repositório e ajuste os placeholders locais em `.env` (nunca versione o `.env`):

```bash
# Linux / macOS
cp .env.example .env

# Windows (PowerShell)
Copy-Item .env.example .env
```

> **Dica:** para `FINORA_JWT_SECRET`, utilize uma string com pelo menos 32 bytes (por exemplo, gerada via `openssl rand -base64 48`).

### 2. Subir o PostgreSQL 16 via Docker Compose

```bash
docker compose up -d
```

O banco sobe em `127.0.0.1:5432` e as migrations Flyway (`V1__init_schema.sql` e `V2__seed_system_categories.sql`) são aplicadas automaticamente na inicialização do backend.

### 3. Executar o backend (Spring Boot)

Carregue as variáveis do `.env` no shell e inicie a API (porta `8080`):

```bash
# Linux / macOS
set -a && source .env && set +a
mvn -f backend/pom.xml spring-boot:run
```

```powershell
# Windows (PowerShell)
Get-Content .env | ForEach-Object {
  if ($_ -match '^\s*([^#][^=]*)=(.*)$') {
    [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), "Process")
  }
}
mvn -f backend/pom.xml spring-boot:run
```

Verificação rápida de saúde: `GET http://localhost:8080/actuator/health` → `{"status":"UP"}`.

### 4. Executar o frontend (Vite)

Em outro terminal:

```bash
cd frontend
npm ci
npm run dev
```

A aplicação ficará disponível em `http://localhost:5173` (com proxy configurado em `frontend/vite.config.ts` para `/api` → `http://localhost:8080`).

### 5. Rodar a suíte completa de validação (espelho do CI)

```bash
# 1. Guardrails de segurança e arquitetura
python3 -m unittest discover -s scripts/tests -v
python3 scripts/ci_guardrails.py

# 2. Backend (Maven Enforcer + unitários + integração com Testcontainers)
mvn -B -f backend/pom.xml verify

# 3. Frontend (typecheck + lint + Vitest/vitest-axe + build)
npm --prefix frontend run typecheck
npm --prefix frontend run lint
npm --prefix frontend test
npm --prefix frontend run build
```

---

## Estrutura de pastas

```text
finora/
├── .github/workflows/ci.yml      # Pipeline CI (guardrails, backend, frontend)
├── backend/
│   ├── pom.xml                   # Java 21, Spring Boot 3.4.3, Maven Enforcer
│   └── src/
│       ├── main/java/com/finora/
│       │   ├── domain/           # Entidades, VOs e regras puras (zero Spring/SQL)
│       │   ├── application/      # Casos de uso e portas
│       │   └── infrastructure/   # Controllers REST, JdbcClient, Security/JWT, Flyway
│       ├── main/resources/db/migration/
│       └── test/                 # Testes unitários (*Test) e integração Testcontainers (*IT)
├── frontend/
│   ├── index.html                # Carregamento de fontes e root React
│   ├── eslint.config.js          # Regras strictTypeChecked, jsx-a11y e SAST
│   ├── vitest.config.ts          # Configuração de testes jsdom + vitest-axe
│   └── src/
│       ├── app/                  # App, AppRouter, AppLayout, ErrorBoundary, tokens.css
│       ├── features/
│       │   ├── auth/             # Login, Cadastro, Splash, Confirmação, AuthProvider
│       │   ├── dashboard/        # Painel mensal, Donut SVG, Últimas movimentações
│       │   ├── landing/          # Landing Page e preview interativo em BRL
│       │   └── transactions/     # Histórico, filtros, modal de criação/edição e exclusão
│       └── shared/               # httpClient, tokenStore, componentes base e formatadores BRL
├── scripts/
│   ├── ci_guardrails.py          # Verificações automatizadas de arquitetura e segurança
│   └── tests/                    # Testes unitários dos guardrails
├── docs/                         # SPEC, TASKS, DESIGN, QA-REPORT, REVIEW e screenshots
├── standards/                    # Playbooks de arquitetura, código, revisão, QA e stacks
├── docker-compose.yml            # PostgreSQL 16 local
└── .env.example                  # Modelo de variáveis de ambiente (sem segredos)
```

---

## Aprendizados do experimento

- **Contratos explícitos reduzem deriva:** manter [`docs/SPEC.md`](docs/SPEC.md), schemas Zod e controllers alinhados desde o início evitou endpoints inventados e facilitou a evolução incremental do frontend sem quebrar o backend.
- **Guardrails executáveis superam checklists manuais:** regras como proibição de JPA/Hibernate, pureza do domínio, ausência de `localStorage` e bloqueio de `any` só se mantiveram consistentes ao longo de 15+ tarefas porque falhavam automaticamente no CI (`maven-enforcer-plugin`, ESLint e `ci_guardrails.py`).
- **Separação de papéis melhora a qualidade do diff:** alternar entre especificação, implementação focada em uma tarefa por vez, QA com testes de borda/PostgreSQL real e revisão independente capturou problemas reais antes do fechamento (ex.: isolamento de rascunhos por ID, nomes exatos de constraints SQL e violações sutis de ARIA).
- **Testes de acessibilidade no loop de desenvolvimento:** rodar `vitest-axe` junto com os testes de componente detectou regressões de papéis ARIA, rótulos e contraste ainda durante a codificação.
