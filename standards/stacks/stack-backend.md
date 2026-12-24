# Stack Module — Backend (Java 21 + Spring Boot 3 Enxuto + PostgreSQL)

> **Agente:** `developer` *(sob demanda)* & `qa-engineer` | **Stack:** Java 21 + Spring Boot 3 (`Web`, `Security` JWT, `Validation`, `JdbcClient` sem JPA/Hibernate) + PostgreSQL + Flyway.  
> **Teste do Sim/Não:** Toda regra abaixo deve ser verificável via `mvn test`, análise de migrations SQL ou revisão de diff.

---

## 1. Clean Architecture / Ports & Adapters (Sem JPA/Hibernate)

1. **Isole o domínio puro do Spring:** Mantenha `domain/` (entidades, Value Objects, regras financeiras, portas/interfaces) **100% livre** de imports `org.springframework.*`, `jakarta.*` ou SQL.
2. **Estruture pacotes por domínio + camadas:**
   ```text
   src/main/java/<base>/
   ├── domain/          # Entidades, Value Objects (Money), portas (Repository interfaces)
   ├── application/     # Casos de uso / serviços de aplicação (transações e orquestração)
   └── infrastructure/
       ├── web/         # @RestController, DTOs (Java records), @ControllerAdvice (RFC 7807)
       ├── persistence/ # Adaptadores JdbcClient + SQL explícito (zero Hibernate/JPA)
       └── security/    # SecurityFilterChain stateless, JwtService, RateLimitFilter
   ```
3. **Proíba JPA/Hibernate neste perfil:** **Rejeite** `spring-boot-starter-data-jpa`, `@Entity` ou lazy loading. Use `JdbcClient` com SQL explícito, parâmetros nomeados (`:param`) e Java `record` para projeções imutáveis.
4. **Injeção por construtor obrigatória:** **Rejeite** `@Autowired` em campos; use construtor único com campos `private final`.

---

## 2. Persistência Relacional (PostgreSQL + Flyway + 3FN)

5. **Migrations versionadas obrigatórias:** Toda alteração de schema ocorre exclusivamente via Flyway (`src/main/resources/db/migration/V<N>__<descricao>.sql`). **Rejeite** DDL manual ou `ddl-auto`.
6. **Normalização em 3FN e integridade referencial:**
   - Exija `PRIMARY KEY` (preferencialmente `UUID`), `FOREIGN KEY` explícitas com política `ON DELETE` definida, `NOT NULL` por padrão e constraints `CHECK` no banco (ex.: `amount > 0`).
   - Inclua colunas de auditoria `created_at TIMESTAMPTZ NOT NULL DEFAULT now()` e `updated_at TIMESTAMPTZ NOT NULL DEFAULT now()` em toda tabela de negócio.
7. **Índices orientados a consulta:** Crie índices compostos explícitos para filtros recorrentes (ex.: `CREATE INDEX idx_tx_user_date ON transactions (user_id, occurred_at DESC)` e `(user_id, category_id)`).
8. **Precisão monetária obrigatória:** Use **`NUMERIC(19,4)`** (ou `BIGINT` em centavos) no PostgreSQL e **`BigDecimal`** (com `RoundingMode.HALF_EVEN` explícito) ou `long` em centavos no Java. **Bloqueie** `FLOAT`, `DOUBLE`, `REAL`, `float` ou `double` para dinheiro.

---

## 3. Segurança e Escalabilidade (*Security by Design* — OWASP)

9. **API Stateless e Autenticação JWT:**
   - Configure Spring Security com `SessionCreationPolicy.STATELESS`, CSRF desabilitado apenas para APIs puramente token/header, e CORS restrito a allowlist explícita de origens.
   - Valide assinatura criptográfica (allowlist de algoritmo, rejeitando `alg: none`), `exp`, `iss` e `aud`; use access token curto (`<= 15 min`) + refresh token rotativo com revogação persistida. Armazene senhas apenas com `BCryptPasswordEncoder` (custo >= 12) ou `Argon2PasswordEncoder`.
10. **Autorização por recurso (Anti-IDOR / BOLA):** Toda query e mutação de recurso pertencente ao usuário **deve** filtrar explicitamente por `WHERE id = :id AND user_id = :authenticatedUserId` (obtido do `SecurityContext`, **nunca** do payload/query string). **Bloqueie** acesso por ID sem checagem de ownership.
11. **Validação Server-Side e Erros Padronizados:** Valide 100% dos DTOs de entrada com Bean Validation (`@Valid`, `@NotNull`, `@Positive`, `@Size`) + invariantes de domínio. Retorne erros em `ProblemDetail` (RFC 7807) sem stack traces, nomes de tabela ou SQL.
12. **Idempotência em mutações financeiras:** Exija header `Idempotency-Key` (UUID) em `POST` financeiros, persistido em tabela com `UNIQUE (user_id, idempotency_key)` + hash do payload, retornando a resposta original em retries (e `409 Conflict` se o payload divergir).
13. **Rate Limiting, Logs e Healthcheck:**
    - Aplique *rate limiting* (ex.: Bucket4j) em rotas de auth (`/api/v1/auth/**`) e mutações críticas, retornando `429 Too Many Requests` + `Retry-After`.
    - Emita logs estruturados em JSON com `correlationId` e **zero** PII, senhas, tokens ou headers `Authorization`.
    - Exponha `/actuator/health` (liveness/readiness) sem vazar detalhes internos em produção.

---

## 4. Testes Automatizados (TDD Estrito Obrigatório nas Fronteiras Críticas)

14. **TDD Estrito (`Red → Green → Refactor`):** Obrigatório antes da implementação para:
    - Regras financeiras e aritmética monetária (`BigDecimal` / centavos).
    - Autenticação JWT, autorização anti-IDOR, validação de input e `Idempotency-Key`.
15. **Testes de Integração Reais:** Valide adaptadores `JdbcClient` e migrations Flyway contra PostgreSQL real via **Testcontainers** (`@JdbcTest` / `@SpringBootTest`) com isolamento entre testes.

---

## 5. Checklist de Saída do Backend

- [ ] Domínio puro sem imports do Spring; zero JPA/Hibernate; queries SQL explícitas e parametrizadas via `JdbcClient`.
- [ ] Schema em 3FN versionado no Flyway com FKs, índices compostos por `user_id` e `NUMERIC(19,4)` para dinheiro.
- [ ] Ownership (`user_id` do token) validado em todas as queries/mutações (zero IDOR).
- [ ] `Idempotency-Key`, rate limiting em rotas críticas, logs JSON sem PII e `/actuator/health` ativos.
- [ ] Testes TDD unitários (domínio/segurança) + integração PostgreSQL passando 100% em `mvn test`.

---

## Referências

- Spring Framework `JdbcClient` & Spring Security 6 Docs (`https://docs.spring.io`) & PostgreSQL Docs (`https://www.postgresql.org/docs/`)
- OWASP REST Security, JWT & Authorization Cheat Sheets (`https://cheatsheetseries.owasp.org`)
- `07_Stacks_Sob_Demanda/backend/Java Efetivo by Joshua Bloch.pdf` (imutabilidade, `BigDecimal`, contratos)
- `07_Stacks_Sob_Demanda/database/Sistemas de Banco de Dados (Ramez Elmasri, Shamkant B. Navathe).pdf` & `Carlos Alberto Heuser - Projeto de Banco de Dados.pdf`
- `guia-padrao-projetos-software-v2.pdf` (Clean Architecture, 3FN, Security by Design)
