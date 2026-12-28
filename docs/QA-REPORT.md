# QA-REPORT — Finora

> **Agente:** `qa-engineer` | **Playbooks:** `CLAUDE.md`, `AGENTS.md`, `standards/06-qa-and-testing.md`  
> **Escopo de escrita:** exclusivo em `backend/src/test/` e `docs/QA-REPORT.md`.

---

## T-01 — Bootstrap do Backend, Docker Compose, Observabilidade e Healthcheck

- **Data:** 2026-12-24
- **Requisitos:** `RNF-09`, `RNF-10` (Modo: `Teste Pós-Implementação`)
- **Status QA:** **APROVADO (100% dos testes passando)**

### 1. Execução da Suíte de Testes

- **Comando executado:** `mvn -f backend/pom.xml test`
- **Ambiente:** Java 21.0.2, Spring Boot 3.4.3, JUnit 5 (Maven Surefire 3.5.2)
- **Resultado Baseline (pré-complementação QA):** `Tests run: 10, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, 13.449 s)
- **Resultado Final (pós-complementação QA):** `Tests run: 13, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, 16.681 s)

### 2. Matriz de Validação do DoD (`T-01`)

| Critério do DoD / Requisito | Cobertura em `FinoraApplicationBootstrapTest` | Evidência / Resultado | Status |
| :--- | :--- | :--- | :--- |
| Contexto Spring sobe sem JPA/Hibernate no classpath (`RNF-10`) | `contextLoadsWithoutJpaOrHibernateOnClasspath` | Verifica `ClassUtils.isPresent("jakarta.persistence.EntityManagerFactory") == false` e `ClassUtils.isPresent("org.hibernate.SessionFactory") == false`; `backend/pom.xml` usa `spring-boot-starter-jdbc` + Flyway + PostgreSQL, sem `spring-boot-starter-data-jpa`. | **PASS** |
| `GET /actuator/health` retorna `200 {"status":"UP"}` sem detalhes internos (`RNF-09`) | `actuatorHealthReturnsUpWithoutInternalDetails` | Valida HTTP `200`, `$.status == "UP"` e ausência de `$.components` e `$.details` (alinhado a `application.yml`: `show-details: never`, `show-components: never`). | **PASS** |
| Eco e sanitização de `X-Correlation-Id` (`RNF-09`) | `correlationIdHeaderIsEchoedWhenValid`, `correlationIdHeaderIsGeneratedWhenMissingOrUnsafe`, `correlationIdHeaderRespectsBoundaryLengthAndTrimsWhitespace` | Valida eco de ID válido (`req-corr-12345`), geração de UUID v4 quando ausente, em branco (`"   "`) ou inseguro (`bad value with spaces/../../`), trim de espaços externos (`"  req-trim-01  "` -> `"req-trim-01"`), fronteira máxima aceita (64 chars) e rejeição acima do limite (65 chars -> novo UUID). | **PASS** |
| `400 Bad Request` em `application/problem+json` sem stack trace (`RNF-09`) | `validationErrorReturns400ProblemDetailWithFieldErrors`, `malformedJsonReturns400ProblemDetailWithoutLeakingParserDetails` | Valida `application/problem+json`, `status: 400`, `code: VALIDATION_ERROR` com `errors[0].field`/`message` e `code: BAD_REQUEST` para JSON malformado, `correlationId`, ausência de `$.trace` e ausência de `JsonParseException`/`HttpMessageNotReadableException` no corpo. | **PASS** |
| `401 Unauthorized` em `application/problem+json` sem stack trace (`RNF-09`) | `unauthenticatedRouteReturnsProblemDetailWithCorrelationId` | Valida HTTP `401`, `application/problem+json`, eco do header `X-Correlation-Id`, `status: 401`, `code: UNAUTHORIZED`, `correlationId` no payload e ausência de `$.trace`. | **PASS** |
| `403 Forbidden` em `application/problem+json` sem stack trace (`RNF-09`) | `accessDeniedReturns403ProblemDetail` | Valida HTTP `403`, `application/problem+json`, `status: 403`, `code: FORBIDDEN`, `correlationId` e ausência de `$.trace`. | **PASS** |
| `404 Not Found` em `application/problem+json` sem stack trace (`RNF-09`) | `unknownRouteReturns404ProblemDetailWithoutStackTrace` | Valida HTTP `404`, `application/problem+json`, eco do header `X-Correlation-Id`, `type`, `status: 404`, `code: RESOURCE_NOT_FOUND`, `instance`, `correlationId` e ausência de `$.trace`. | **PASS** |
| `405 Method Not Allowed` em `application/problem+json` sem stack trace (`RNF-09`) | `methodNotAllowedReturns405ProblemDetailWithoutStackTrace` | Valida HTTP `405`, `application/problem+json`, eco do header `X-Correlation-Id`, `type`, `status: 405`, `code: METHOD_NOT_ALLOWED`, `correlationId` e ausência de `$.trace`. | **PASS** |
| `415 Unsupported Media Type` em `application/problem+json` sem stack trace (`RNF-09`) | `unsupportedMediaTypeReturns415ProblemDetail` | Valida HTTP `415`, `application/problem+json`, `status: 415`, `code: UNSUPPORTED_MEDIA_TYPE`, `correlationId` e ausência de `$.trace`. | **PASS** |
| `500 Internal Server Error` em `application/problem+json` sem stack trace ou vazamento (`RNF-09`) | `unexpectedExceptionReturns500ProblemDetailWithoutLeakingDetails` | Valida HTTP `500`, `application/problem+json`, `status: 500`, `code: INTERNAL_SERVER_ERROR`, `correlationId`, ausência de `$.trace`, e garante que o corpo não contém `"sensitive-internal-detail"` nem `"IllegalStateException"`. | **PASS** |
| Logs estruturados em JSON com `correlationId` e sem PII (`RNF-09`) | Inspeção de `logback-spring.xml` + saída real do `mvn test` | `LogstashEncoder` emite JSON estruturado com `timestamp`, `level`, `logger`, `message`, `service: "finora-backend"` e `correlationId` via MDC (confirmado na execução real: `"correlationId":"server-err-001"`). | **PASS** |
| `docker-compose.yml` com PostgreSQL 16 sem senha hardcoded (`T-01`) | Inspeção estática de `docker-compose.yml` | Imagem `postgres:16-alpine`, `POSTGRES_PASSWORD:?POSTGRES_PASSWORD is required` (sem senha padrão), porta vinculada a `127.0.0.1` e `healthcheck` com `pg_isready`. *(Nota: subida de container `docker compose up -d` não foi executada nesta rodada; banco real PostgreSQL 16 será exercitado via Testcontainers na `T-02`.)* | **PASS (estático)** |

### 3. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em `backend/src/test/`)

1. **`backend/src/test/java/com/finora/FinoraApplicationBootstrapTest.java`:**
   - Adicionado `correlationIdHeaderRespectsBoundaryLengthAndTrimsWhitespace` (valores de fronteira: 64 chars válido, 65 chars rejeitado, trim de espaços e string em branco).
   - Adicionado `malformedJsonReturns400ProblemDetailWithoutLeakingParserDetails` (entrada malformada `400 BAD_REQUEST` sem vazamento de exceções de parser).
   - Adicionado `methodNotAllowedReturns405ProblemDetailWithoutStackTrace` (`405 METHOD_NOT_ALLOWED` em RFC 7807 sem stack trace).
2. **`backend/src/test/resources/application-bootstrap-test.yml`:**
   - Incluído `org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration` na lista `spring.autoconfigure.exclude` do perfil de teste (antes sobrescrita sem essa entrada do `application.yml`), eliminando o `WARN` de senha gerada em memória durante o boot da suíte.

### 4. Riscos e Observações Não Bloqueantes

- **Aviso de self-attach do Mockito na JVM 21:** `Mockito is currently self-attaching to enable the inline-mock-maker`. Não bloqueia a `T-01` (já há `-XX:+EnableDynamicAgentLoading` no `maven-surefire-plugin`), mas vale registrar para eventual fixação explícita de `-javaagent` em futuras atualizações do JDK.
- **Execução de PostgreSQL real:** `T-01` valida o contexto com perfil `bootstrap-test` sem datasource ativo (conforme esperado antes das migrations `V1`/`V2`). A validação contra PostgreSQL 16 real ocorrerá na `T-02` via Testcontainers.

### 5. Checklist de Saída do `qa-engineer`

- [x] Escrita restrita exclusivamente a `backend/src/test/` e `docs/QA-REPORT.md`.
- [x] Terminal utilizado exclusivamente para executar a suíte de testes e listar arquivos de verificação.
- [x] Todos os itens verificáveis do DoD da `T-01` (`RNF-09`, `RNF-10`) mapeados para testes automatizados.
- [x] Casos de fronteira, entradas malformadas e cenários de erro (`400`, `401`, `403`, `404`, `405`, `415`, `500`) cobertos.
- [x] Suíte executada integralmente via `mvn -f backend/pom.xml test` com **100% de aprovação** (`13/13`, 0 falhas, 0 erros, 0 ignorados).
- [x] `docs/QA-REPORT.md` registrado com comando executado, total de testes, matriz de cobertura e observações.

---

## T-02 — Migrations Flyway (`V1` e `V2`) e Teste de Integração com Testcontainers

- **Data:** 2026-12-24
- **Requisitos:** `RF-04`, `RNF-06`, `RNF-07`, `RNF-08`, `RNF-10`, `CA-06` (Modo: `Teste Pós-Implementação`)
- **Ressalvas de `docs/REVIEW.md` cobertas:** `M-02` (asserção explícita do nome da constraint PostgreSQL via `PSQLException`), `M-03` (verificação da definição completa dos índices em `pg_indexes.indexdef`) e lacunas de borda `S-06`.

### 1. Execução da Suíte de Testes

- **Comando executado:** `mvn -f backend/pom.xml test`
- **Ambiente:** Java 21.0.2, Spring Boot 3.4.3, Maven Surefire 3.5.2, Testcontainers (`postgres:16-alpine`, PostgreSQL 16.16)
- **Saída real:**
  ```text
  [INFO] Running com.finora.FinoraApplicationBootstrapTest
  [INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0
  [INFO] Running com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 44.05 s -- in com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO]
  [INFO] Results:
  [INFO]
  [INFO] Tests run: 25, Failures: 0, Errors: 0, Skipped: 0
  [INFO] BUILD SUCCESS
  [INFO] Total time:  01:00 min
  ```

### 2. Matriz de Validação do DoD (`T-02`) e Ressalvas de Review

| Critério do DoD / Ressalva | Cobertura em `FlywayMigrationIT` | Evidência / Resultado | Status |
| :--- | :--- | :--- | :--- |
| Flyway aplica `V1` e `V2` limpos em PostgreSQL 16 real via Testcontainers (`CA-06`, `RNF-10`) | `flywayAppliesV1AndV2AndCreatesAllDomainTables` | `flyway_schema_history` registra versões `["1", "2"]` com `success = TRUE` em PostgreSQL 16.16; cria as 5 tabelas de domínio (`users`, `refresh_tokens`, `categories`, `transactions`, `idempotency_keys`). | **PASS** |
| Precisão monetária `NUMERIC(19,4)` e soft delete `deleted_at TIMESTAMPTZ` (`RNF-06`, `RNF-08`) | `transactionsColumnsMatchNumericPrecisionAndSoftDeleteMetadata`, `transactionsTablePreservesNumericPrecisionSoftDeleteAndCategoryRestrict` | Valida `numeric(19,4)` no schema e persistência exata (`12345.6789`, `scale = 4`), `deleted_at` nulo -> preenchido em soft delete e `fk_transactions_category` (`ON DELETE RESTRICT`). | **PASS** |
| **Ressalva `M-03`:** Validação completa dos 8 índices compostos e parciais em `pg_indexes.indexdef` (`RNF-08`) | `expectedCompositeAndPartialIndexesMatchDefinition` | Consulta `pg_indexes.indexdef` e valida unicidade (`CREATE UNIQUE INDEX`), tabela alvo, colunas/ordem `DESC` e predicados parciais (`WHERE (user_id IS NULL)`, `WHERE (user_id IS NOT NULL)`, `WHERE (revoked_at IS NULL)`, `WHERE (deleted_at IS NULL)`) para todos os 8 índices. | **PASS** |
| `V2` popula exatamente 8 categorias de sistema determinísticas e idempotentes (`RF-04`) | `v2SeedsAllEightSystemCategoriesWithExpectedMetadata`, `v2SeedIsIdempotentWhenReexecuted` | Valida os 8 UUIDs fixos, nomes UTF-8, slugs, tipos (`EXPENSE`/`INCOME`/`BOTH`), `icon_key`, `is_system = TRUE` e reexecução direta do SQL de `V2` retornando `0` linhas inseridas e mantendo contagem `= 8`. | **PASS** |
| **Ressalva `M-02`:** Rejeição de violações `CHECK`/`UNIQUE`/`FK` validando o nome exato da constraint PostgreSQL (`RNF-06`, `RNF-07`, `CA-06`) | `usersTableEnforcesUniqueEmailConstraint`, `categoriesTableEnforcesCheckAndPartialUniqueSlugConstraints`, `transactionsTableEnforcesAmountTypeAndCurrencyCheckConstraints`, `transactionsTablePreservesNumericPrecisionSoftDeleteAndCategoryRestrict`, `idempotencyKeysTableEnforcesUniqueUserKeyStatusCheckAndJsonbResponse`, `refreshTokensTableEnforcesUniqueHashAndSetNullOnReplacement` | Helper `assertConstraintViolation` valida `DataIntegrityViolationException` + `PSQLException.getServerErrorMessage().getConstraint()` exato para: `uq_users_email`, `chk_categories_type`, `chk_categories_system_owner` (ambos ramos), `uq_categories_system_slug`, `uq_categories_user_slug`, `chk_transactions_amount_positive` (`0`, `-0.0001`, `-5.00`), `chk_transactions_type`, `chk_transactions_currency`, `fk_transactions_category`, `uq_idempotency_user_key`, `chk_idempotency_status` e `uq_refresh_tokens_token_hash`. | **PASS** |
| Fronteira positiva mínima em `transactions.amount` (`RNF-06`) | `transactionsTableEnforcesAmountTypeAndCurrencyCheckConstraints` | Valida persistência de `0.0001` (menor valor positivo suportado por `NUMERIC(19,4)`) enquanto `0` e `-0.0001` são rejeitados por `chk_transactions_amount_positive`. | **PASS** |
| Escopo composto de `idempotency_keys` e persistência de `JSONB` (`RNF-07`, `S-06`) | `idempotencyKeysTableEnforcesUniqueUserKeyStatusCheckAndJsonbResponse` | Valida que dois usuários distintos podem usar o mesmo `idempotency_key` UUID, rejeita duplicidade no mesmo usuário (`uq_idempotency_user_key`) e valida persistência de `response_status` e `response_body` (`JSONB`). | **PASS** |
| Políticas `ON DELETE CASCADE` e `ON DELETE SET NULL` (`S-06`) | `refreshTokensTableEnforcesUniqueHashAndSetNullOnReplacement`, `deletingUserCascadesOwnedRecordsAndPreservesSystemCategories` | Valida `SET NULL` em `replaced_by_token_id` e `CASCADE` em `categories` (custom), `refresh_tokens`, `transactions` e `idempotency_keys` preservando as 8 categorias de sistema. | **PASS** |

### 3. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em `backend/src/test/`)

1. **`backend/src/test/java/com/finora/infrastructure/persistence/FlywayMigrationIT.java`:**
   - **M-02:** Adicionado helper `assertConstraintViolation(ThrowingCallable, String)` que valida o nome exato da constraint via `PSQLException.getServerErrorMessage().getConstraint()` em todas as asserções de violação `CHECK`, `UNIQUE` e `FK` (eliminando risco de falso positivo por `DataIntegrityViolationException` genérica).
   - **M-03:** Substituído `expectedCompositeAndPartialIndexesExist` por `expectedCompositeAndPartialIndexesMatchDefinition`, inspecionando `pg_indexes.indexdef` para validar unicidade, colunas/ordenação `DESC` e predicados `WHERE` dos 8 índices.
   - **Casos de borda (`S-06`):** Adicionado `v2SeedIsIdempotentWhenReexecuted`, fronteira `0.0001` vs `-0.0001` em `amount`, compartilhamento da mesma `idempotency_key` por usuários distintos com persistência `JSONB`, e verificação de `ON DELETE CASCADE` para `categories.user_id` preservando as 8 categorias de sistema.

### 4. Riscos e Observações Não Bloqueantes

- **Ressalva `M-01` de `docs/REVIEW.md`:** `backend/src/test/resources/docker-java.properties` mantém `api.version=1.44` (compatibilidade com Docker Engine local). Acompanhamento previsto na `T-14` (CI) para eventual atualização de `testcontainers.version` em `backend/pom.xml` (fora do escopo de escrita do `qa-engineer`).
- **Regressão `T-01`:** Todos os 13 testes de `FinoraApplicationBootstrapTest` permaneceram verdes junto aos 12 testes de `FlywayMigrationIT` (`25/25`).

### 5. Checklist de Saída do `qa-engineer` (`T-02`)

- [x] Escrita restrita exclusivamente a `backend/src/test/` e `docs/QA-REPORT.md` (zero alterações em código de produção).
- [x] Todos os critérios do DoD da `T-02` e as ressalvas `M-02` e `M-03` de `docs/REVIEW.md` cobertos por testes automatizados.
- [x] Suíte completa executada via `mvn -f backend/pom.xml test` com **25 testes, 0 falhas, 0 erros e 0 ignorados**.
- [x] Histórico anterior de `docs/QA-REPORT.md` preservado.

Status: APROVADO

---

## T-03 — Domínio de Auth, Persistência `JdbcClient`, JWT e `SecurityConfig`

- **Data:** 2026-12-24
- **Requisitos:** `RF-01`, `RF-02`, `RF-03`, `RNF-01`, `RNF-03`, `RNF-10`, `CA-02`, `CA-06` (Modo: `TDD Estrito (Red -> Green -> Refactor)`)
- **Ressalvas/Sugestões de `docs/REVIEW.md` cobertas em testes:** validação de `iat` na fronteira do clock skew (`±30s`), `exp`/`iat` ausentes ou não numéricos, `sub` não-UUID, `alg` em caixa baixa (`hs256`), asserção explícita da constraint PostgreSQL `uq_users_email` e `fk_refresh_tokens_user` via `PSQLException`, e `ON DELETE CASCADE` entre `users` e `refresh_tokens`.

### 1. Execução da Suíte de Testes

- **Comando executado:** `mvn -f backend/pom.xml test`
- **Ambiente:** Java 21.0.2, Spring Boot 3.4.3, Maven Surefire 3.5.2, Testcontainers (`postgres:16-alpine`)
- **Saída real:**
  ```text
  [INFO] Running com.finora.domain.auth.DomainAuthPurityTest
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.115 s -- in com.finora.domain.auth.DomainAuthPurityTest
  [INFO] Running com.finora.domain.auth.EmailTest
  [INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.091 s -- in com.finora.domain.auth.EmailTest
  [INFO] Running com.finora.domain.auth.RefreshTokenTest
  [INFO] Tests run: 11, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.099 s -- in com.finora.domain.auth.RefreshTokenTest
  [INFO] Running com.finora.domain.auth.UserTest
  [INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.047 s -- in com.finora.domain.auth.UserTest
  [INFO] Running com.finora.FinoraApplicationBootstrapTest
  [INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 6.968 s -- in com.finora.FinoraApplicationBootstrapTest
  [INFO] Running com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 44.05 s -- in com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO] Running com.finora.infrastructure.persistence.JdbcAuthRepositoriesIT
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 7.803 s -- in com.finora.infrastructure.persistence.JdbcAuthRepositoriesIT
  [INFO] Running com.finora.infrastructure.security.BcryptPasswordHasherTest
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.237 s -- in com.finora.infrastructure.security.BcryptPasswordHasherTest
  [INFO] Running com.finora.infrastructure.security.JwtAuthenticationFilterTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.001 s -- in com.finora.infrastructure.security.JwtAuthenticationFilterTest
  [INFO] Running com.finora.infrastructure.security.JwtTokenServiceTest
  [INFO] Tests run: 16, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.053 s -- in com.finora.infrastructure.security.JwtTokenServiceTest
  [INFO] Running com.finora.infrastructure.security.SecurityConfigTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.648 s -- in com.finora.infrastructure.security.SecurityConfigTest
  [INFO] Tests run: 99, Failures: 0, Errors: 0, Skipped: 0
  [INFO] BUILD SUCCESS
  [INFO] Total time:  01:12 min
  ```

### 2. Matriz de Validação do DoD (`T-03`)

| Critério do DoD / Requisito | Cobertura de Testes | Evidência / Resultado | Status |
| :--- | :--- | :--- | :--- |
| `domain/auth/` tem zero imports Spring/Jakarta/SQL (`RNF-10`) | `DomainAuthPurityTest` (1) | Varre todos os `.java` de `src/main/java/com/finora/domain/auth` e rejeita imports de `org.springframework.`, `jakarta.`, `java.sql.` e `javax.sql.`. | **PASS** |
| `Email` normaliza `trim().toLowerCase()` e rejeita formatos/comprimentos inválidos (`RF-01`, `RF-02`) | `EmailTest` (17) | Valida normalização (`"  Lucas.Silva+finora@Example.COM  "` -> `"lucas.silva+finora@example.com"`), fronteira exata de 255 chars, rejeição > 255 chars e 14 casos nulos/vazios/malformados. | **PASS** |
| Invariantes de `User` e `RefreshToken` + redação de segredos em `toString()` (`RF-01`, `RF-03`, `CA-02`) | `UserTest` (10), `RefreshTokenTest` (11) | Valida limites de `name` (2..100 chars), campos obrigatórios, ciclo `active` -> `revoke`/`rotateTo`, bloqueio de reuso (`RefreshTokenAlreadyRevokedException` com `familyId`), bloqueio de auto-substituição, validação de SHA-256 (64 hex lowercase), `expiresAt > createdAt`, `isExpired(null)` e redação `[REDACTED]` de `passwordHash`/`tokenHash`. | **PASS** |
| `BCrypt` com custo `>= 12` (`RNF-01`, `CA-02`) | `BcryptPasswordHasherTest` (6) | Verifica hash `$2a/b/y$12..19$`, correspondência correta/incorreta, rejeição de `strength < 12` (`11`), rejeição de senha nula/vazia/em branco e retorno `false` seguro em `matches`. | **PASS** |
| `JwtTokenService` valida assinatura, allowlist de algoritmo (rejeita `alg: none` e não-`HS256`), `exp`, `iat`, `iss`, `aud` com TTL `<= 15 min` (`RF-02`, `RNF-01`, `RNF-03`) | `JwtTokenServiceTest` (16) | Cobre geração/verificação válida, fronteira `exp - 1s` (aceito) vs `exp` (rejeitado), assinatura inválida, `alg: none`, `alg: HS512`, `alg: hs256` (case-sensitive), `iss`/`aud` inválidos, `iat` na fronteira de skew (`+30s` aceito vs `+31s` rejeitado), `exp`/`iat` ausentes ou não numéricos, `sub` não-UUID, `email` ausente, não vazamento do token na mensagem de erro, limites de `JwtProperties` (31 vs 32 bytes, TTL 0/900/901, `issuer`/`audience` em branco, `secret` redigido) e rejeição de `*`/vazio/branco em `CorsProperties`. | **PASS** |
| `JwtAuthenticationFilter` e `SecurityConfig` (`STATELESS`, CORS allowlist com `allowCredentials`, rotas públicas restritas) (`RF-02`, `RF-03`, `RNF-01`, `RNF-03`) | `JwtAuthenticationFilterTest` (4), `SecurityConfigTest` (4) | Valida população do `SecurityContext` com `Bearer` válido, limpeza/ausência de contexto em header ausente, esquema não-`Bearer` (`Basic`), token inválido e token expirado; valida endpoint protegido sem sessão (`getSession(false) == null`, sem `Set-Cookie`), `401` RFC 7807 em token inválido e em `GET /api/v1/auth/me`, e CORS preflight permitindo origem configurada com `Access-Control-Allow-Credentials: true` e bloqueando origem desconhecida com `403`. | **PASS** |
| `JdbcUserRepository` e `JdbcRefreshTokenRepository` com `JdbcClient` e PostgreSQL real via Testcontainers (`CA-02`, `CA-06`) | `JdbcAuthRepositoriesIT` (5) | Valida `save`/`findById`/`findByEmail`/`existsByEmail` com e-mail normalizado, `Optional.empty()` e retorno `false`/`0` para registros inexistentes, unicidade exata de e-mail (`uq_users_email`), FK `fk_refresh_tokens_user` e `ON DELETE CASCADE` de `users` -> `refresh_tokens`, além de `markRevoked` retornando `true` na 1ª chamada e `false` na 2ª (sem sobrescrever `revoked_at`/`replaced_by_token_id`) e `revokeFamily` isolado por `family_id`. | **PASS** |
| Regressão das tarefas anteriores (`T-01`, `T-02`) | `FinoraApplicationBootstrapTest` (13), `FlywayMigrationIT` (12) | 25/25 testes anteriores continuam passando sem regressões. | **PASS** |

### 3. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em `backend/src/test/`)

1. **`backend/src/test/java/com/finora/infrastructure/security/JwtTokenServiceTest.java`:**
   - Adicionados testes de fronteira e segurança sugeridos em `docs/REVIEW.md`: `acceptsTokenOneSecondBeforeExpiration`, `rejectsLowercaseHs256Algorithm`, `validatesIssuedAtClockSkewBoundary` (`+30s` vs `+31s`), `rejectsMissingOrNonNumericExpAndIatClaims`, `rejectsInvalidSubjectOrMissingPrincipalClaims`, fronteira exata de 31 vs 32 bytes em `JwtProperties` (mais `issuer`/`audience` em branco) e validação de lista nula/vazia/em branco em `CorsProperties`.
2. **`backend/src/test/java/com/finora/infrastructure/persistence/JdbcAuthRepositoriesIT.java`:**
   - Endurecido `rejectsDuplicateEmailOnUserSave` para validar explicitamente a constraint PostgreSQL `uq_users_email` via `PSQLException`.
   - Adicionados `returnsEmptyAndZeroForUnknownUsersAndRefreshTokens` e `enforcesForeignKeyAndCascadeDeleteBetweenUserAndRefreshTokens` (validando `fk_refresh_tokens_user` e `ON DELETE CASCADE`).
3. **`backend/src/test/java/com/finora/infrastructure/security/JwtAuthenticationFilterTest.java`:**
   - Adicionados `ignoresNonBearerAuthorizationScheme` e `leavesSecurityContextEmptyWhenBearerTokenIsExpired`.
4. **`backend/src/test/java/com/finora/domain/auth/UserTest.java` e `RefreshTokenTest.java`:**
   - Adicionados `acceptsNameAtMinimumAndMaximumLengthBoundaries` (2 e 100 chars) e `rejectsExpirationNotAfterCreationAndNullReferenceTime`.

### 4. Observações Não Bloqueantes

- **Testcontainers singleton (`S-05`):** `FlywayMigrationIT` e `JdbcAuthRepositoriesIT` ainda instanciam contêineres PostgreSQL separados (~52s somados). Recomendado consolidar em classe base/configuração compartilhada antes de `T-04` para acelerar o feedback da suíte.
- **T-04 (próxima tarefa):** O retorno booleano de `RefreshTokenRepository.markRevoked` já está coberto em banco real (`true` -> `false`); a `T-04` deverá tratar `false` como detecção de reuso concorrente revogando toda a `family_id`.

### 5. Checklist de Saída do `qa-engineer` (`T-03`)

- [x] Escrita restrita exclusivamente a `backend/src/test/` e `docs/QA-REPORT.md` (zero alterações em código de produção).
- [x] 100% do DoD da `T-03` e lacunas de fronteira/review cobertos por testes automatizados.
- [x] Suíte completa executada via `mvn -f backend/pom.xml test` com **99 testes, 0 falhas, 0 erros e 0 ignorados**.
- [x] Histórico anterior de `docs/QA-REPORT.md` (`T-01` e `T-02`) preservado integralmente.

Status: APROVADO


---

## T-04 — Casos de Uso e API de Auth (Register, Login, Refresh Rotativo, Logout, Me) + Rate Limit

- **Data:** 2026-12-25
- **Requisitos:** `RF-01`, `RF-02`, `RF-03`, `RNF-01`, `RNF-03`, `RNF-09`, `CA-02` (Modo: `TDD Estrito (Red -> Green -> Refactor)`)
- **Ressalvas/Pontos de `docs/REVIEW.md` validados em testes:** `M-01` (e-mail sem domínio com ponto como `a@b` e `user@localhost` retornando `400 VALIDATION_ERROR`, não `500`), `M-02` (isolamento por `IP:rota`, evicção LRU sem `clear()` global e recusa de `X-Forwarded-For` forjado), `M-03` (validação estrita de 72 bytes UTF-8 para senhas multibyte no DTO e no caso de uso) e redação de PII/credenciais em `toString()` e logs.

### 1. Execução da Suíte de Testes

- **Comando executado:** `mvn -f backend/pom.xml test`
- **Ambiente:** Java 21.0.2, Spring Boot 3.4.3, Maven Surefire 3.5.2, Testcontainers (`postgres:16-alpine`)
- **Baseline (pré-complementação QA):** `Tests run: 141, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, `01:25 min`)
- **Saída real (pós-complementação QA):**
  ```text
  [INFO] Running com.finora.application.auth.AuthenticateUserUseCaseTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.822 s -- in com.finora.application.auth.AuthenticateUserUseCaseTest
  [INFO] Running com.finora.application.auth.GetCurrentUserUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.019 s -- in com.finora.application.auth.GetCurrentUserUseCaseTest
  [INFO] Running com.finora.application.auth.LogoutUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.014 s -- in com.finora.application.auth.LogoutUseCaseTest
  [INFO] Running com.finora.application.auth.OpaqueTokenServiceTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.015 s -- in com.finora.application.auth.OpaqueTokenServiceTest
  [INFO] Running com.finora.application.auth.RefreshSessionUseCaseTest
  [INFO] Tests run: 7, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.207 s -- in com.finora.application.auth.RefreshSessionUseCaseTest
  [INFO] Running com.finora.application.auth.RegisterUserUseCaseTest
  [INFO] Tests run: 11, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.152 s -- in com.finora.application.auth.RegisterUserUseCaseTest
  [INFO] Running com.finora.domain.auth.DomainAuthPurityTest
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.031 s -- in com.finora.domain.auth.DomainAuthPurityTest
  [INFO] Running com.finora.domain.auth.EmailTest
  [INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.053 s -- in com.finora.domain.auth.EmailTest
  [INFO] Running com.finora.domain.auth.RefreshTokenTest
  [INFO] Tests run: 11, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.035 s -- in com.finora.domain.auth.RefreshTokenTest
  [INFO] Running com.finora.domain.auth.UserTest
  [INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.015 s -- in com.finora.domain.auth.UserTest
  [INFO] Running com.finora.FinoraApplicationBootstrapTest
  [INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 5.686 s -- in com.finora.FinoraApplicationBootstrapTest
  [INFO] Running com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 17.35 s -- in com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO] Running com.finora.infrastructure.persistence.JdbcAuthRepositoriesIT
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 8.445 s -- in com.finora.infrastructure.persistence.JdbcAuthRepositoriesIT
  [INFO] Running com.finora.infrastructure.security.BcryptPasswordHasherTest
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.377 s -- in com.finora.infrastructure.security.BcryptPasswordHasherTest
  [INFO] Running com.finora.infrastructure.security.CookieServiceTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.013 s -- in com.finora.infrastructure.security.CookieServiceTest
  [INFO] Running com.finora.infrastructure.security.JwtAuthenticationFilterTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.009 s -- in com.finora.infrastructure.security.JwtAuthenticationFilterTest
  [INFO] Running com.finora.infrastructure.security.JwtTokenServiceTest
  [INFO] Tests run: 16, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.046 s -- in com.finora.infrastructure.security.JwtTokenServiceTest
  [INFO] Running com.finora.infrastructure.security.RateLimitFilterTest
  [INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.044 s -- in com.finora.infrastructure.security.RateLimitFilterTest
  [INFO] Running com.finora.infrastructure.security.SecurityConfigTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.814 s -- in com.finora.infrastructure.security.SecurityConfigTest
  [INFO] Running com.finora.infrastructure.web.auth.AuthControllerTest
  [INFO] Tests run: 16, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 2.020 s -- in com.finora.infrastructure.web.auth.AuthControllerTest
  [INFO] Running com.finora.infrastructure.web.auth.AuthFlowIT
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 15.36 s -- in com.finora.infrastructure.web.auth.AuthFlowIT
  [INFO] Tests run: 168, Failures: 0, Errors: 0, Skipped: 0
  [INFO] BUILD SUCCESS
  [INFO] Total time:  01:06 min
  ```

### 2. Matriz de Validação do DoD (`T-04`)

| Critério do DoD / Requisito | Cobertura de Testes | Evidência / Resultado | Status |
| :--- | :--- | :--- | :--- |
| `POST /api/v1/auth/register` retorna `201` + cookie `HttpOnly` e `409` em e-mail duplicado; persiste hash BCrypt (`RF-01`, `CA-02`) | `RegisterUserUseCaseTest` (11), `AuthControllerTest` (16), `AuthFlowIT` (6), `CookieServiceTest` (5) | Valida criação com hash BCrypt (`$2...`), normalização de e-mail, `Set-Cookie` (`finora_refresh_token`, `HttpOnly`, `SameSite=Lax`, `Path=/api/v1/auth`), `409 EMAIL_ALREADY_REGISTERED` em duplicidade (incluindo corrida `DataIntegrityViolationException`), fronteira de 8 chars e 72 bytes UTF-8 (`M-03`) e rejeição `400 VALIDATION_ERROR` para `a@b`/`user@localhost` (`M-01`). | **PASS** |
| `POST /api/v1/auth/login` retorna `401` genérico sem enumerar contas e equaliza tempo via hash dummy (`RF-02`, `CA-02`) | `AuthenticateUserUseCaseTest` (5), `AuthControllerTest` (16), `AuthFlowIT` (6) | Valida resposta idêntica `401 INVALID_CREDENTIALS` (`"Credenciais inválidas."`) para e-mail inexistente, senha errada e e-mail malformado; verifica chamada a `passwordHasher.matches` com hash dummy `$2a$12$` quando usuário não existe; rejeita payload com campos em branco com `400 VALIDATION_ERROR`. | **PASS** |
| `POST /api/v1/auth/refresh` rotaciona token, exige `X-Requested-With: finora-web`, persiste apenas SHA-256 e revoga toda `family_id` em reuso (`RF-03`, `RNF-01`, `CA-02`) | `RefreshSessionUseCaseTest` (7), `OpaqueTokenServiceTest` (3), `AuthControllerTest` (16), `AuthFlowIT` (6) | Valida rotação na mesma `family_id`, bloqueio `403 CSRF_HEADER_REQUIRED` sem header ou com valor divergente (`XMLHttpRequest`, `FINORA-WEB`), limpeza do cookie (`Max-Age=0`) em `401`, detecção de reuso (token já revogado e corrida concorrente `markRevoked == false`) revogando toda a `family_id` sem afetar outras famílias de sessão do mesmo usuário, expiração exata na fronteira (`expiresAt == now`), usuário removido e persistência exclusiva de hash SHA-256 de 64 chars hex no PostgreSQL. | **PASS** |
| `POST /api/v1/auth/logout` exige `X-Requested-With`, revoga token e limpa cookie de forma idempotente (`RF-03`, `CA-02`) | `LogoutUseCaseTest` (3), `AuthControllerTest` (16), `AuthFlowIT` (6) | Valida `403 CSRF_HEADER_REQUIRED` sem header/valor incorreto, revogação do token ativo, `204 No Content` + `Max-Age=0`, idempotência para token ausente/desconhecido/já revogado e recusa `401` em tentativa posterior de `/refresh`. | **PASS** |
| `GET /api/v1/auth/me` retorna perfil do usuário autenticado e `401` para sessão/usuário inválido (`RF-02`, `RNF-01`) | `GetCurrentUserUseCaseTest` (3), `AuthControllerTest` (16), `AuthFlowIT` (6), `SecurityConfigTest` (4) | Valida `200` com `id`/`name`/`email` do usuário autenticado via Bearer JWT e `401 UNAUTHORIZED` em RFC 7807 quando sem token, token inválido ou usuário inexistente no banco. | **PASS** |
| Rate limit retorna `429 Too Many Requests` + `Retry-After` em `ProblemDetail` (`RNF-03`, `M-02`) | `RateLimitFilterTest` (10), `AuthFlowIT` (6) | Valida bloqueio na 11ª requisição (IT) e acima do limite configurado (unit) com `429`, `application/problem+json`, `code: RATE_LIMIT_EXCEEDED`, `Retry-After >= 1`, isolamento por `IP:rota`, evicção LRU sem reset global, recusa de `X-Forwarded-For` forjado, bypass de `OPTIONS` e de rotas não-auth, e flag `enabled = false`. | **PASS** |
| Zero PII/tokens em logs e `toString()` (`RNF-09`, `RNF-01`) | `RegisterUserUseCaseTest`, `AuthControllerTest`, inspeção dos logs reais de `AuthFlowIT` | `AuthSessionResult`, `RegisterRequest` e `LoginRequest` redigem e-mail, senha e tokens em `toString()`; logs JSON de alerta de reuso gravam apenas `familyId`, `userId`, `revokedCount` e `correlationId` (zero tokens ou e-mails). | **PASS** |
| Regressão das tarefas anteriores (`T-01`, `T-02`, `T-03`) | 11 classes anteriores (99 testes) | 99/99 testes de `T-01`..`T-03` permaneceram verdes sem regressões. | **PASS** |

### 3. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em `backend/src/test/`)

1. **Novas classes de teste unitário:**
   - `backend/src/test/java/com/finora/application/auth/GetCurrentUserUseCaseTest.java` (+3 testes: busca válida, `userId == null`, usuário inexistente).
   - `backend/src/test/java/com/finora/application/auth/OpaqueTokenServiceTest.java` (+3 testes: entropia/formato Base64url 43 chars sem padding, determinismo SHA-256 64 chars hex lowercase, rejeição de nulo/em branco).
2. **Ampliação de casos de borda em testes existentes (`+21 testes`):**
   - `RegisterUserUseCaseTest`: corrida concorrente `DataIntegrityViolationException -> EmailAlreadyRegisteredException`, senha `null`, fronteira mínima exata de 8 caracteres (`"Abcdef12"`).
   - `AuthenticateUserUseCaseTest`: verificação explícita da chamada de equalização de tempo (`passwordHasher.matches` com hash dummy `$2a$12$`) e rejeição de comando `null` / senha nula ou em branco.
   - `RefreshSessionUseCaseTest`: fronteira exata de expiração (`expiresAt == now`) e token ativo cujo usuário foi removido.
   - `LogoutUseCaseTest`: idempotência quando o refresh token já está revogado.
   - `CookieServiceTest`: rejeição de token em branco na criação, extração ignorando cookie em branco e limites de `AuthCookieProperties`.
   - `RateLimitFilterTest`: `enabled = false`, bypass de preflight `OPTIONS`, `resetBuckets()` restaurando cota e validação de fronteiras de `RateLimitProperties`/`maxTrackedKeys`.
   - `AuthControllerTest`: valores incorretos de `X-Requested-With` (`XMLHttpRequest`, `FINORA-WEB`), `/refresh` e `/logout` sem cookie, `/login` com campos em branco, `/me` com `AuthenticatedUserNotFoundException -> 401` e redação em `toString()` de `RegisterRequest`/`LoginRequest`.
   - `AuthFlowIT`: validação ponta a ponta de `M-01` (`a@b` -> `400`) e `M-03` (senha > 72 bytes UTF-8 -> `400`) sem persistir usuários, verificação de que apenas SHA-256 é armazenado em `refresh_tokens` e isolamento de revogação de `family_id` (reuso na Família A revoga A sem invalidar Família B do mesmo usuário).

### 4. Observações Não Bloqueantes

- **Higiene de processo (`S-07` em `docs/REVIEW.md`):** Os arquivos de `T-04` (incluindo os testes adicionados pelo QA) seguem na working tree sem commit; recomenda-se commitar a entrega consolidada de `T-04` antes de iniciar `T-05`.
- **Testcontainers singleton:** `FlywayMigrationIT`, `JdbcAuthRepositoriesIT` e `AuthFlowIT` sobem contêineres PostgreSQL independentes (~41 s somados); consolidar em contêiner compartilhado continua recomendado para reduzir o tempo da suíte nas próximas tarefas.

### 5. Checklist de Saída do `qa-engineer` (`T-04`)

- [x] Escrita restrita exclusivamente a `backend/src/test/` e `docs/QA-REPORT.md` (zero alterações em código de produção).
- [x] 100% do DoD da `T-04`, `CA-02` e ressalvas `M-01`, `M-02` e `M-03` de `docs/REVIEW.md` cobertos por testes automatizados.
- [x] Suíte completa executada via `mvn -f backend/pom.xml test` com **168 testes, 0 falhas, 0 erros e 0 ignorados**.
- [x] Histórico anterior de `docs/QA-REPORT.md` (`T-01`, `T-02` e `T-03`) preservado integralmente.

Status: APROVADO


---

## T-05 — Domínio Financeiro Puro (`Money`, `TransactionDate`, `Transaction`) e API de Categorias

- **Data:** 2026-12-25
- **Requisitos:** `RF-04`, `RF-06`, `RNF-06`, `RNF-10`, `CA-01`, `CA-06` (Modo: `TDD Estrito (Red -> Green -> Refactor)`)
- **Ressalvas/Pontos de `docs/REVIEW.md` validados em testes:** `M-01` (limite superior `NUMERIC(19,4)` de 15 dígitos inteiros / `999999999999999.99` e rejeição de notação científica e expoentes extremos sem materializar escala), `M-02` (`IllegalArgumentException` de hidratação/persistência retornando `500 INTERNAL_SERVER_ERROR` em RFC 7807 em vez de mascarar como `400`), `M-03` (`CategoryRepository.findByIdForUser` filtrando `is_system = TRUE OR user_id = :userId` e bloqueando categoria privada de outro usuário) e precisão `RoundingMode.HALF_EVEN`.

### 1. Execução da Suíte de Testes

- **Comandos executados:**
  1. `mvn -B -f backend/pom.xml test -Dtest=*Test` → `Tests run: 207, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, `31.781 s`)
  2. `mvn -B -f backend/pom.xml test` → `Tests run: 233, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, `01:35 min`)
- **Ambiente:** Java 21.0.2, Spring Boot 3.4.3, Maven Surefire 3.5.2, Testcontainers (`postgres:16-alpine`)
- **Saída real (suíte completa pós-complementação QA):**
  ```text
  [INFO] Running com.finora.application.auth.AuthenticateUserUseCaseTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.985 s -- in com.finora.application.auth.AuthenticateUserUseCaseTest
  [INFO] Running com.finora.application.auth.GetCurrentUserUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.017 s -- in com.finora.application.auth.GetCurrentUserUseCaseTest
  [INFO] Running com.finora.application.auth.LogoutUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.020 s -- in com.finora.application.auth.LogoutUseCaseTest
  [INFO] Running com.finora.application.auth.OpaqueTokenServiceTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.007 s -- in com.finora.application.auth.OpaqueTokenServiceTest
  [INFO] Running com.finora.application.auth.RefreshSessionUseCaseTest
  [INFO] Tests run: 7, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.184 s -- in com.finora.application.auth.RefreshSessionUseCaseTest
  [INFO] Running com.finora.application.auth.RegisterUserUseCaseTest
  [INFO] Tests run: 11, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.179 s -- in com.finora.application.auth.RegisterUserUseCaseTest
  [INFO] Running com.finora.application.finance.ListCategoriesUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.091 s -- in com.finora.application.finance.ListCategoriesUseCaseTest
  [INFO] Running com.finora.domain.auth.DomainAuthPurityTest
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.027 s -- in com.finora.domain.auth.DomainAuthPurityTest
  [INFO] Running com.finora.domain.auth.EmailTest
  [INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.063 s -- in com.finora.domain.auth.EmailTest
  [INFO] Running com.finora.domain.auth.RefreshTokenTest
  [INFO] Tests run: 11, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.056 s -- in com.finora.domain.auth.RefreshTokenTest
  [INFO] Running com.finora.domain.auth.UserTest
  [INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.029 s -- in com.finora.domain.auth.UserTest
  [INFO] Running com.finora.domain.finance.CategoryTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.024 s -- in com.finora.domain.finance.CategoryTest
  [INFO] Running com.finora.domain.finance.DashboardSummaryTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.021 s -- in com.finora.domain.finance.DashboardSummaryTest
  [INFO] Running com.finora.domain.finance.DomainFinancePurityTest
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.029 s -- in com.finora.domain.finance.DomainFinancePurityTest
  [INFO] Running com.finora.domain.finance.MoneyTest
  [INFO] Tests run: 29, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.068 s -- in com.finora.domain.finance.MoneyTest
  [INFO] Running com.finora.domain.finance.TransactionDateTest
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.011 s -- in com.finora.domain.finance.TransactionDateTest
  [INFO] Running com.finora.domain.finance.TransactionTest
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.015 s -- in com.finora.domain.finance.TransactionTest
  [INFO] Running com.finora.FinoraApplicationBootstrapTest
  [INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 7.773 s -- in com.finora.FinoraApplicationBootstrapTest
  [INFO] Running com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 43.78 s -- in com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO] Running com.finora.infrastructure.persistence.JdbcAuthRepositoriesIT
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 8.804 s -- in com.finora.infrastructure.persistence.JdbcAuthRepositoriesIT
  [INFO] Running com.finora.infrastructure.persistence.JdbcCategoryRepositoryTest
  [INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.220 s -- in com.finora.infrastructure.persistence.JdbcCategoryRepositoryTest
  [INFO] Running com.finora.infrastructure.security.BcryptPasswordHasherTest
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.351 s -- in com.finora.infrastructure.security.BcryptPasswordHasherTest
  [INFO] Running com.finora.infrastructure.security.CookieServiceTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.009 s -- in com.finora.infrastructure.security.CookieServiceTest
  [INFO] Running com.finora.infrastructure.security.JwtAuthenticationFilterTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.017 s -- in com.finora.infrastructure.security.JwtAuthenticationFilterTest
  [INFO] Running com.finora.infrastructure.security.JwtTokenServiceTest
  [INFO] Tests run: 16, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.037 s -- in com.finora.infrastructure.security.JwtTokenServiceTest
  [INFO] Running com.finora.infrastructure.security.RateLimitFilterTest
  [INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.042 s -- in com.finora.infrastructure.security.RateLimitFilterTest
  [INFO] Running com.finora.infrastructure.security.SecurityConfigTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.697 s -- in com.finora.infrastructure.security.SecurityConfigTest
  [INFO] Running com.finora.infrastructure.web.auth.AuthControllerTest
  [INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.826 s -- in com.finora.infrastructure.web.auth.AuthControllerTest
  [INFO] Running com.finora.infrastructure.web.auth.AuthFlowIT
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 15.02 s -- in com.finora.infrastructure.web.auth.AuthFlowIT
  [INFO] Running com.finora.infrastructure.web.finance.CategoryApiIT
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 9.428 s -- in com.finora.infrastructure.web.finance.CategoryApiIT
  [INFO] Running com.finora.infrastructure.web.finance.CategoryControllerTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.245 s -- in com.finora.infrastructure.web.finance.CategoryControllerTest
  [INFO] Tests run: 233, Failures: 0, Errors: 0, Skipped: 0
  [INFO] BUILD SUCCESS
  [INFO] Total time:  01:35 min
  ```

### 2. Matriz de Validação do DoD (`T-05`)

| Critério do DoD / Requisito | Cobertura de Testes | Evidência / Resultado | Status |
| :--- | :--- | :--- | :--- |
| `domain/finance/` tem zero imports Spring/Jakarta/SQL e zero `float`/`double` (`RNF-10`, `RNF-06`) | `DomainFinancePurityTest` (1) | Varre todos os `.java` de `src/main/java/com/finora/domain/finance` e rejeita imports `org.springframework.`, `jakarta.`, `java.sql.`, `javax.sql.` e tokens `float`/`double`/`Float`/`Double`. | **PASS** |
| `Money` rejeita `<= 0`, `> 2` casas decimais na entrada, notação científica/overflow (`> 15` dígitos inteiros — `M-01`) e aplica `RoundingMode.HALF_EVEN` (`RNF-06`, `CA-01`) | `MoneyTest` (29) | Valida fronteiras (`0.01`, `10.50`, `25`, `0.1`, `999999999999999.99`), rejeição de `0`, `0.00`, `-1`, `-0.01`, `0.001`, `10.123`, `10.500`, `1E+999999999`, `1E+20`, `1e1`, `1000000000000000.00`, formatos inválidos (`10,50`, `R$ 10.50`, `+10.50`, `.50`, `10.`), escala interna `4` em `fromPersistence`, soma exata (`0.10 + 0.20 = 0.30`), arredondamento `HALF_EVEN` (`10.1250 -> 10.12`, `10.1350 -> 10.14`, `10.1450 -> 10.14`, `10.1550 -> 10.16`) e contrato `equals`/`hashCode`. | **PASS** |
| `TransactionDate` rejeita datas futuras (`> UTC+1d`) e `< 2000-01-01` com `Clock` injetável (`RF-06`, `CA-01`, `ADR-005`) | `TransactionDateTest` (6) | Valida hoje, `UTC+1d`, `2000-01-01`, avaliação em UTC mesmo com `Clock` em `America/Sao_Paulo`, rejeição de `+2d`, `1999-12-31`, `null` e `clock == null`, e `fromPersistence`. | **PASS** |
| Invariantes de `Category`, `Transaction` e `DashboardSummary` (`RF-04`, `RF-06`, `RNF-06`, `CA-01`) | `CategoryTest` (4), `TransactionTest` (6), `DashboardSummaryTest` (5) | Valida compatibilidade `EXPENSE`/`INCOME`/`BOTH`/`null`, posse `isSystem <-> userId == null`, limites de texto (`60`/`60`/`40` em `Category`, `200` em `Transaction.description`), proteção de dono e estado ativo em `update`/`softDelete`, `balance = totalIncome - totalExpense`, arredondamento `HALF_EVEN` exato de percentuais (`12.505 -> 12.50`, `12.515 -> 12.52`), lista imutável e validação de totais negativos/nulos. | **PASS** |
| `JdbcCategoryRepository` com escopo anti-IDOR (`M-03`) e `ListCategoriesUseCase` (`RF-04`, `CA-06`) | `JdbcCategoryRepositoryTest` (2), `ListCategoriesUseCaseTest` (3), `CategoryApiIT` (3) | Valida filtro `WHERE id = :id AND (is_system = TRUE OR user_id = :userId)` em unitário e PostgreSQL real via Testcontainers (sistema acessível, privada acessível apenas ao dono, bloqueada para outro usuário), rejeição de `type == null` em `listByType` e retorno vazio sem query para argumentos nulos. | **PASS** |
| `GET /api/v1/categories?type=EXPENSE|INCOME` retorna categorias compatíveis + `BOTH`, ordenadas, exige auth e trata erros em RFC 7807 (`RF-04`, `CA-06`, `M-02`) | `CategoryControllerTest` (5), `CategoryApiIT` (3) | Valida `401 UNAUTHORIZED` sem token, retorno das 8 categorias ordenadas (com `outros` por último), `EXPENSE` -> 7 categorias (`EXPENSE` + `BOTH`), `INCOME` -> 2 categorias (`INCOME` + `BOTH`), `400 BAD_REQUEST` para `INVALID`/`BOTH`/`expense`, `500 INTERNAL_SERVER_ERROR` em `IllegalArgumentException` de hidratação (`M-02`) e ausência de campos internos (`userId`, `createdAt`, `updatedAt`) no payload. | **PASS** |
| Regressão das tarefas anteriores (`T-01`..`T-04`) | 21 classes anteriores (169 testes) | 169/169 testes anteriores permaneceram verdes sem regressões. | **PASS** |

### 3. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em `backend/src/test/`)

1. **`MoneyTest.java` (+10 execuções):** adicionados testes explícitos de arredondamento `HALF_EVEN` (`10.1250`/`10.1350`/`10.1450`/`10.1550`), menor valor positivo (`0.01`), trim de espaços, formatos não plain (`10,50`, `R$ 10.50`, `+10.50`, `.50`, `10.`, `10.50.00`), limites de `fromPersistence` (escala > 4, > 15 dígitos inteiros, zeros à direita redundantes, `null`, negativo), `add(null)` e contrato `equals`/`hashCode`/`toString`.
2. **`TransactionDateTest.java` (+1 teste):** adicionada verificação de fronteira UTC com `Clock` em `America/Sao_Paulo`, `clock == null` e contrato `equals`/`hashCode`/`toString`.
3. **`CategoryTest.java` (+2 testes):** adicionada cobertura de `CategoryType.INCOME`, `supports(null)`, categoria custom válida (`isSystem = false`), trim de texto e limites de tamanho (`60`/`61`, `40`/`41`) e campos nulos obrigatórios.
4. **`TransactionTest.java` (+1 teste + ampliação):** adicionada cobertura para `update` após `softDelete`, fronteira exata de 200 caracteres na descrição (com trim), `create(null, now)`, `softDelete(null, ...)` e `softDelete(user, null)`.
5. **`DashboardSummaryTest.java` (+2 testes):** adicionada verificação explícita de empate `HALF_EVEN` em percentuais (`12.505 -> 12.50` e `12.515 -> 12.52`), imutabilidade de `expensesByCategory`, `totalExpense == 0` com itens de categoria, lista `null` e validações de `CategoryExpenseTotal`/`DashboardSummary.of`.
6. **`ListCategoriesUseCaseTest.java` (+1 teste):** adicionada validação de `listByType(null)` sem interação com o repositório.
7. **`CategoryControllerTest.java` (+1 teste) e `CategoryApiIT.java` (ampliação):** adicionadas verificações de rejeição `400 BAD_REQUEST` para `type=BOTH` e `type=expense` (case-sensitive) e ausência de vazamento de `userId`/`createdAt`/`updatedAt` na resposta JSON.

### 4. Checklist de Saída do `qa-engineer` (`T-05`)

- [x] Escrita restrita exclusivamente a `backend/src/test/` e `docs/QA-REPORT.md` (zero alterações em código de produção).
- [x] 100% do DoD da `T-05`, `CA-01`/`CA-06` (nível de domínio e categorias) e ressalvas `M-01`, `M-02` e `M-03` de `docs/REVIEW.md` cobertos por testes automatizados.
- [x] Suíte completa executada via `mvn -B -f backend/pom.xml test` com **233 testes, 0 falhas, 0 erros e 0 ignorados**.
- [x] Histórico anterior de `docs/QA-REPORT.md` (`T-01`, `T-02`, `T-03` e `T-04`) preservado integralmente.

Status: APROVADO


---

## T-06 — Registro Idempotente de Transações (`POST /api/v1/transactions`) + Rate Limit

- **Data:** 2026-12-25
- **Requisitos:** `RF-06`, `RNF-03`, `RNF-06`, `RNF-07`, `RNF-09`, `CA-04`, `CA-06` (Modo: `TDD Estrito (Red -> Green -> Refactor)`)
- **Ressalvas de `docs/REVIEW.md` validadas em testes:** `M-01` (`releaseInProgress` exigindo `reservationId` além de `userId`, `idempotency_key` e `status = 'IN_PROGRESS'`), `M-02` (`markCompleted` com fencing token `id = :reservationId` provocando rollback da transação salva em PostgreSQL real quando a reserva original foi substituída) e `M-03` (`CreateTransactionUseCase` exigindo `TransactionOperations` injetado sem fallback silencioso).

### 1. Execução da Suíte de Testes

- **Comandos executados:**
  1. `mvn -B -f backend/pom.xml test -Dtest=*Test` (baseline unitário pré-complementação QA) → `Tests run: 241, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, `16.266 s`)
  2. `mvn -B -f backend/pom.xml test-compile` (pós-complementação QA) → `BUILD SUCCESS` (`16.011 s`)
  3. `mvn -B -f backend/pom.xml test` (suíte completa pós-complementação QA, incluindo Testcontainers PostgreSQL 16) → `Tests run: 288, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, `01:28 min`)
- **Ambiente:** Java 21.0.2, Spring Boot 3.4.3, Maven Surefire 3.5.2, Testcontainers (`postgres:16-alpine`)
- **Saída real (suíte completa pós-complementação QA):**
  ```text
  [INFO] Running com.finora.application.auth.AuthenticateUserUseCaseTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.339 s -- in com.finora.application.auth.AuthenticateUserUseCaseTest
  [INFO] Running com.finora.application.auth.GetCurrentUserUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.019 s -- in com.finora.application.auth.GetCurrentUserUseCaseTest
  [INFO] Running com.finora.application.auth.LogoutUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.023 s -- in com.finora.application.auth.LogoutUseCaseTest
  [INFO] Running com.finora.application.auth.OpaqueTokenServiceTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.005 s -- in com.finora.application.auth.OpaqueTokenServiceTest
  [INFO] Running com.finora.application.auth.RefreshSessionUseCaseTest
  [INFO] Tests run: 7, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.220 s -- in com.finora.application.auth.RefreshSessionUseCaseTest
  [INFO] Running com.finora.application.auth.RegisterUserUseCaseTest
  [INFO] Tests run: 11, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.161 s -- in com.finora.application.auth.RegisterUserUseCaseTest
  [INFO] Running com.finora.application.finance.CreateTransactionUseCaseTest
  [INFO] Tests run: 16, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.830 s -- in com.finora.application.finance.CreateTransactionUseCaseTest
  [INFO] Running com.finora.application.finance.ListCategoriesUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.018 s -- in com.finora.application.finance.ListCategoriesUseCaseTest
  [INFO] Running com.finora.domain.auth.DomainAuthPurityTest
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.019 s -- in com.finora.domain.auth.DomainAuthPurityTest
  [INFO] Running com.finora.domain.auth.EmailTest
  [INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.048 s -- in com.finora.domain.auth.EmailTest
  [INFO] Running com.finora.domain.auth.RefreshTokenTest
  [INFO] Tests run: 11, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.034 s -- in com.finora.domain.auth.RefreshTokenTest
  [INFO] Running com.finora.domain.auth.UserTest
  [INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.030 s -- in com.finora.domain.auth.UserTest
  [INFO] Running com.finora.domain.finance.CategoryTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.017 s -- in com.finora.domain.finance.CategoryTest
  [INFO] Running com.finora.domain.finance.DashboardSummaryTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.022 s -- in com.finora.domain.finance.DashboardSummaryTest
  [INFO] Running com.finora.domain.finance.DomainFinancePurityTest
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.017 s -- in com.finora.domain.finance.DomainFinancePurityTest
  [INFO] Running com.finora.domain.finance.MoneyTest
  [INFO] Tests run: 29, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.073 s -- in com.finora.domain.finance.MoneyTest
  [INFO] Running com.finora.domain.finance.TransactionDateTest
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.013 s -- in com.finora.domain.finance.TransactionDateTest
  [INFO] Running com.finora.domain.finance.TransactionTest
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.005 s -- in com.finora.domain.finance.TransactionTest
  [INFO] Running com.finora.domain.idempotency.DomainIdempotencyPurityTest
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.006 s -- in com.finora.domain.idempotency.DomainIdempotencyPurityTest
  [INFO] Running com.finora.domain.idempotency.IdempotencyKeyTest
  [INFO] Tests run: 14, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.044 s -- in com.finora.domain.idempotency.IdempotencyKeyTest
  [INFO] Running com.finora.domain.idempotency.IdempotencyRecordTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.018 s -- in com.finora.domain.idempotency.IdempotencyRecordTest
  [INFO] Running com.finora.FinoraApplicationBootstrapTest
  [INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 8.446 s -- in com.finora.FinoraApplicationBootstrapTest
  [INFO] Running com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 15.57 s -- in com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO] Running com.finora.infrastructure.persistence.JdbcAuthRepositoriesIT
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 8.856 s -- in com.finora.infrastructure.persistence.JdbcAuthRepositoriesIT
  [INFO] Running com.finora.infrastructure.persistence.JdbcCategoryRepositoryTest
  [INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.134 s -- in com.finora.infrastructure.persistence.JdbcCategoryRepositoryTest
  [INFO] Running com.finora.infrastructure.persistence.JdbcIdempotencyRepositoryTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.004 s -- in com.finora.infrastructure.persistence.JdbcIdempotencyRepositoryTest
  [INFO] Running com.finora.infrastructure.security.BcryptPasswordHasherTest
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.243 s -- in com.finora.infrastructure.security.BcryptPasswordHasherTest
  [INFO] Running com.finora.infrastructure.security.CookieServiceTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.012 s -- in com.finora.infrastructure.security.CookieServiceTest
  [INFO] Running com.finora.infrastructure.security.JwtAuthenticationFilterTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.007 s -- in com.finora.infrastructure.security.JwtAuthenticationFilterTest
  [INFO] Running com.finora.infrastructure.security.JwtTokenServiceTest
  [INFO] Tests run: 16, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.047 s -- in com.finora.infrastructure.security.JwtTokenServiceTest
  [INFO] Running com.finora.infrastructure.security.RateLimitFilterTest
  [INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.045 s -- in com.finora.infrastructure.security.RateLimitFilterTest
  [INFO] Running com.finora.infrastructure.security.SecurityConfigTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.532 s -- in com.finora.infrastructure.security.SecurityConfigTest
  [INFO] Running com.finora.infrastructure.web.auth.AuthControllerTest
  [INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.985 s -- in com.finora.infrastructure.web.auth.AuthControllerTest
  [INFO] Running com.finora.infrastructure.web.auth.AuthFlowIT
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 16.55 s -- in com.finora.infrastructure.web.auth.AuthFlowIT
  [INFO] Running com.finora.infrastructure.web.finance.CategoryApiIT
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 9.716 s -- in com.finora.infrastructure.web.finance.CategoryApiIT
  [INFO] Running com.finora.infrastructure.web.finance.CategoryControllerTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.236 s -- in com.finora.infrastructure.web.finance.CategoryControllerTest
  [INFO] Running com.finora.infrastructure.web.finance.TransactionApiIT
  [INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 12.21 s -- in com.finora.infrastructure.web.finance.TransactionApiIT
  [INFO] Running com.finora.infrastructure.web.finance.TransactionControllerTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.161 s -- in com.finora.infrastructure.web.finance.TransactionControllerTest
  [INFO] Tests run: 288, Failures: 0, Errors: 0, Skipped: 0
  [INFO] BUILD SUCCESS
  [INFO] Total time:  01:28 min
  ```

### 2. Matriz de Validação do DoD (`T-06`)

| Critério do DoD / Requisito | Cobertura de Testes | Evidência / Resultado | Status |
| :--- | :--- | :--- | :--- |
| `domain/idempotency/` puro (zero Spring/Jakarta/SQL) e invariantes de `IdempotencyKey` / `IdempotencyRecord` (`RNF-07`, `RNF-10`) | `DomainIdempotencyPurityTest` (1), `IdempotencyKeyTest` (14), `IdempotencyRecordTest` (3) | Zero imports proibidos; valida UUID v4 + variante IETF (`2`) rejeitando nulo/vazio/v1/v3/v5/nil e variantes não-IETF (`0`, `6`); valida transições `IN_PROGRESS` (TTL 60 s) -> `COMPLETED` (TTL 24 h), proibição de completar duas vezes, normalização de hash SHA-256 e validações de TTL/timestamps/payloads. | **PASS** |
| Header `Idempotency-Key` (UUID v4) obrigatório em `POST /api/v1/transactions` (`RNF-07`, `CA-04`) | `CreateTransactionUseCaseTest` (16), `TransactionControllerTest` (4), `TransactionApiIT` (10) | Ausente ou inválido retorna `400 BAD_REQUEST` (`code: INVALID_IDEMPOTENCY_KEY`) em RFC 7807 sem acionar persistência; rota exige Bearer JWT (`401 UNAUTHORIZED` sem token). | **PASS** |
| Retry com mesma `Idempotency-Key` e mesmo payload retorna `201` original + `Idempotency-Replayed: true` com exatamente 1 linha no PostgreSQL (`RNF-07`, `RNF-06`, `CA-04`, `CA-06`) | `CreateTransactionUseCaseTest`, `TransactionControllerTest`, `TransactionApiIT` | Primeiro `POST` retorna `201` sem `Idempotency-Replayed` e grava `NUMERIC(19,4)` (`45.9000`); replay retorna corpo JSON idêntico + `Idempotency-Replayed: true` com `COUNT(*) == 1`; normalização canônica de espaços/caixa de UUID/descrição em branco garante replay consistente; mesma chave usada por dois usuários distintos isola escopo por `(user_id, idempotency_key)`. | **PASS** |
| Payload divergente ou chave `IN_PROGRESS` retorna `409 Conflict` (`CA-04`, `RNF-07`) | `CreateTransactionUseCaseTest`, `TransactionControllerTest`, `TransactionApiIT` | Payload diferente retorna `409` (`IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD`); chave `IN_PROGRESS` ou corrida intermediária retorna `409` (`IDEMPOTENCY_IN_PROGRESS`); chave expirada (`COMPLETED` > 24 h ou `IN_PROGRESS` > 60 s) é limpa e aceita como nova requisição. | **PASS** |
| Erro `400`/`422`/`5xx` libera chave `IN_PROGRESS` para retry e fencing token impede corrupção concorrente (`CA-04`, `M-01`, `M-02`, `M-03`) | `CreateTransactionUseCaseTest`, `JdbcIdempotencyRepositoryTest` (4), `TransactionApiIT` | Após `400` de validação ou `422` de categoria incompatível, retry com mesma chave e payload corrigido cria com `201`; falha de persistência (`RuntimeException`/`Error`) libera apenas o `reservationId` exato (`M-01`); se `markCompleted` atualiza 0 linhas por reserva substituída, lança `409` dentro da transação provocando rollback da transação no PostgreSQL real (`M-02`); `TransactionOperations` obrigatório (`M-03`). | **PASS** |
| Categoria incompatível retorna `422`, categoria privada de outro usuário é bloqueada (anti-IDOR) e mensagens exatas da seção 8.7 (`RF-06`, `CA-03`, `§8.7`) | `CreateTransactionUseCaseTest`, `TransactionControllerTest`, `TransactionApiIT` | Categoria `INCOME` em `EXPENSE` retorna `422 INCOMPATIBLE_CATEGORY_TYPE`; categoria `BOTH` (`Outros`) aceita `EXPENSE` e `INCOME`; categoria privada de Usuário B retorna `400 VALIDATION_ERROR` (`Selecione uma categoria.`) e libera chave; mensagens exatas verificadas para `amount` (`Informe um valor maior que zero.`), `categoryId` (`Selecione uma categoria.`), `occurredAt` (`Verifique a data informada.`) e `description` (`A descrição deve ter no máximo 200 caracteres.`, fronteira 200 vs 201); payload de resposta sem vazamento de `userId`/`deletedAt` e `occurredAt` em ISO-8601. | **PASS** |
| Rate limit (Bucket4j) em mutações de `/api/v1/transactions/**` por usuário autenticado (`RNF-03`, `RNF-09`) | `RateLimitFilterTest` (13), `TransactionApiIT` (10) | `POST`, `PATCH` e `DELETE` compartilham cota por `userId` e retornam `429 RATE_LIMIT_EXCEEDED` + `Retry-After` em RFC 7807 ao exceder o limite; Usuário B mantém balde isolado; `GET` e `OPTIONS` não são bloqueados; requisições não autenticadas seguem para o `401` do Spring Security. | **PASS** |
| Regressão das tarefas anteriores (`T-01`..`T-05`) | 31 classes anteriores (235 testes) | 235/235 testes anteriores permaneceram verdes sem regressões. | **PASS** |

### 3. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em `backend/src/test/`)

1. **`IdempotencyKeyTest.java` (+3 execuções):** adicionada rejeição de UUID v4 com variantes não-IETF (`0` e `6`) e validação do contrato `equals`/`hashCode`/`toString`.
2. **`IdempotencyRecordTest.java` (+1 teste abrangente):** adicionadas validações de transição inválida (`COMPLETED -> complete` -> `IllegalStateException`), TTL zero/negativo/nulo, `isExpired(null)`, `matchesRequestHash(null)` e normalização de caixa/espaços, além das invariantes de `IdempotencyReservation` e `IdempotencyCompletion`.
3. **`JdbcIdempotencyRepositoryTest.java` (+1 teste):** adicionada verificação de guarda de nulos em `markCompleted(null, ...)` e `markCompleted(..., null)` sem interação com `JdbcClient`.
4. **`CreateTransactionUseCaseTest.java` (+4 testes):** adicionados testes de equivalência canônica de hash no replay (trim, caixa de UUID, descrição em branco vs `null`), fronteira exata de descrição com 200 caracteres + categoria `BOTH` para `EXPENSE`/`INCOME`, validação de `type`/UUID/`occurredAt` malformados com mensagens exatas da §8.7 e cenário de corrida com desaparecimento do registro entre `tryReserve` e `findByUserIdAndKey`.
5. **`TransactionControllerTest.java` (+1 teste + ampliação):** adicionada cobertura de `409 IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD` e validação do contrato JSON (`occurredAt` ISO-8601, `category.iconKey`, ausência de `userId`/`deletedAt`).
6. **`RateLimitFilterTest.java` (+1 teste):** adicionada verificação de cota compartilhada de mutações em `POST`/`PATCH`/`DELETE /api/v1/transactions/**` e bypass de `OPTIONS`.
7. **`TransactionApiIT.java` (+1 teste + ampliação):** adicionado teste real em PostgreSQL de isolamento da mesma `Idempotency-Key` entre Usuário A e Usuário B, bloqueio anti-IDOR contra categoria privada de outro usuário com liberação da chave de idempotência e validação de `occurredAt`/ausência de campos internos na resposta HTTP real.

### 4. Checklist de Saída do `qa-engineer` (`T-06`)

- [x] Escrita restrita exclusivamente a `backend/src/test/` e `docs/QA-REPORT.md` (zero alterações em código de produção).
- [x] 100% do DoD da `T-06`, `CA-04`/`CA-06`, mensagens da §8.7 e ressalvas `M-01`, `M-02` e `M-03` de `docs/REVIEW.md` cobertos por testes automatizados.
- [x] Suíte completa executada via `mvn -B -f backend/pom.xml test` com **288 testes, 0 falhas, 0 erros e 0 ignorados**.
- [x] Histórico anterior de `docs/QA-REPORT.md` (`T-01`..`T-05`) preservado integralmente.

Status: APROVADO



---

## T-07 — Histórico Paginado, Edição e Soft Delete com Proteção Anti-IDOR

- **Data:** 2026-12-26
- **Requisitos:** `RF-08`, `RF-09`, `RF-10`, `RNF-02`, `RNF-03`, `RNF-08`, `CA-03`, `CA-05`, `CA-06` (Modo: `TDD Estrito (Red -> Green -> Refactor)`)
- **Ressalva de `docs/REVIEW.md` validada em testes:** `M-01` (concorrência em `PATCH` com `SELECT ... FOR UPDATE` transacional e guarda `updated_at = :expectedUpdatedAt` preservando alterações simultâneas em campos distintos e rejeitando escritas obsoletas em PostgreSQL real).

### 1. Execução da Suíte de Testes

- **Comandos executados:**
  1. `mvn -B -f backend/pom.xml test -Dtest=*Test` (baseline unitário pré-complementação QA) → `Tests run: 271, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, `19.161 s`)
  2. `mvn -B -f backend/pom.xml test -Dtest=TransactionControllerTest` (validação focada pós-ajuste) → `Tests run: 10, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, `13.372 s`)
  3. `mvn -B -f backend/pom.xml test` (suíte completa pós-complementação QA, incluindo Testcontainers PostgreSQL 16) → `Tests run: 329, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, `02:03 min`)
- **Ambiente:** Java 21.0.2, Spring Boot 3.4.3, Maven Surefire 3.5.2, Testcontainers (`postgres:16-alpine`, PostgreSQL 16.16)
- **Saída real (suíte completa pós-complementação QA):**
  ```text
  [INFO] Running com.finora.application.auth.AuthenticateUserUseCaseTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.877 s -- in com.finora.application.auth.AuthenticateUserUseCaseTest
  [INFO] Running com.finora.application.auth.GetCurrentUserUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.011 s -- in com.finora.application.auth.GetCurrentUserUseCaseTest
  [INFO] Running com.finora.application.auth.LogoutUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.017 s -- in com.finora.application.auth.LogoutUseCaseTest
  [INFO] Running com.finora.application.auth.OpaqueTokenServiceTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.008 s -- in com.finora.application.auth.OpaqueTokenServiceTest
  [INFO] Running com.finora.application.auth.RefreshSessionUseCaseTest
  [INFO] Tests run: 7, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.097 s -- in com.finora.application.auth.RefreshSessionUseCaseTest
  [INFO] Running com.finora.application.auth.RegisterUserUseCaseTest
  [INFO] Tests run: 11, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.076 s -- in com.finora.application.auth.RegisterUserUseCaseTest
  [INFO] Running com.finora.application.finance.CreateTransactionUseCaseTest
  [INFO] Tests run: 16, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.466 s -- in com.finora.application.finance.CreateTransactionUseCaseTest
  [INFO] Running com.finora.application.finance.DeleteTransactionUseCaseTest
  [INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.006 s -- in com.finora.application.finance.DeleteTransactionUseCaseTest
  [INFO] Running com.finora.application.finance.GetTransactionUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.012 s -- in com.finora.application.finance.GetTransactionUseCaseTest
  [INFO] Running com.finora.application.finance.ListCategoriesUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.011 s -- in com.finora.application.finance.ListCategoriesUseCaseTest
  [INFO] Running com.finora.application.finance.ListTransactionsUseCaseTest
  [INFO] Tests run: 8, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.021 s -- in com.finora.application.finance.ListTransactionsUseCaseTest
  [INFO] Running com.finora.application.finance.UpdateTransactionUseCaseTest
  [INFO] Tests run: 9, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.011 s -- in com.finora.application.finance.UpdateTransactionUseCaseTest
  [INFO] Running com.finora.domain.auth.DomainAuthPurityTest
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.021 s -- in com.finora.domain.auth.DomainAuthPurityTest
  [INFO] Running com.finora.domain.auth.EmailTest
  [INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.016 s -- in com.finora.domain.auth.EmailTest
  [INFO] Running com.finora.domain.auth.RefreshTokenTest
  [INFO] Tests run: 11, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.008 s -- in com.finora.domain.auth.RefreshTokenTest
  [INFO] Running com.finora.domain.auth.UserTest
  [INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.012 s -- in com.finora.domain.auth.UserTest
  [INFO] Running com.finora.domain.finance.CategoryTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.010 s -- in com.finora.domain.finance.CategoryTest
  [INFO] Running com.finora.domain.finance.DashboardSummaryTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.010 s -- in com.finora.domain.finance.DashboardSummaryTest
  [INFO] Running com.finora.domain.finance.DomainFinancePurityTest
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.017 s -- in com.finora.domain.finance.DomainFinancePurityTest
  [INFO] Running com.finora.domain.finance.MoneyTest
  [INFO] Tests run: 29, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.033 s -- in com.finora.domain.finance.MoneyTest
  [INFO] Running com.finora.domain.finance.TransactionDateTest
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.010 s -- in com.finora.domain.finance.TransactionDateTest
  [INFO] Running com.finora.domain.finance.TransactionPageTest
  [INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.006 s -- in com.finora.domain.finance.TransactionPageTest
  [INFO] Running com.finora.domain.finance.TransactionSearchCriteriaTest
  [INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.005 s -- in com.finora.domain.finance.TransactionSearchCriteriaTest
  [INFO] Running com.finora.domain.finance.TransactionTest
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.009 s -- in com.finora.domain.finance.TransactionTest
  [INFO] Running com.finora.domain.idempotency.DomainIdempotencyPurityTest
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.006 s -- in com.finora.domain.idempotency.DomainIdempotencyPurityTest
  [INFO] Running com.finora.domain.idempotency.IdempotencyKeyTest
  [INFO] Tests run: 14, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.021 s -- in com.finora.domain.idempotency.IdempotencyKeyTest
  [INFO] Running com.finora.domain.idempotency.IdempotencyRecordTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.009 s -- in com.finora.domain.idempotency.IdempotencyRecordTest
  [INFO] Running com.finora.FinoraApplicationBootstrapTest
  [INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 6.817 s -- in com.finora.FinoraApplicationBootstrapTest
  [INFO] Running com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 42.31 s -- in com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO] Running com.finora.infrastructure.persistence.JdbcAuthRepositoriesIT
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 8.551 s -- in com.finora.infrastructure.persistence.JdbcAuthRepositoriesIT
  [INFO] Running com.finora.infrastructure.persistence.JdbcCategoryRepositoryTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.276 s -- in com.finora.infrastructure.persistence.JdbcCategoryRepositoryTest
  [INFO] Running com.finora.infrastructure.persistence.JdbcIdempotencyRepositoryTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.002 s -- in com.finora.infrastructure.persistence.JdbcIdempotencyRepositoryTest
  [INFO] Running com.finora.infrastructure.security.BcryptPasswordHasherTest
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.452 s -- in com.finora.infrastructure.security.BcryptPasswordHasherTest
  [INFO] Running com.finora.infrastructure.security.CookieServiceTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.010 s -- in com.finora.infrastructure.security.CookieServiceTest
  [INFO] Running com.finora.infrastructure.security.JwtAuthenticationFilterTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.007 s -- in com.finora.infrastructure.security.JwtAuthenticationFilterTest
  [INFO] Running com.finora.infrastructure.security.JwtTokenServiceTest
  [INFO] Tests run: 16, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.048 s -- in com.finora.infrastructure.security.JwtTokenServiceTest
  [INFO] Running com.finora.infrastructure.security.RateLimitFilterTest
  [INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.056 s -- in com.finora.infrastructure.security.RateLimitFilterTest
  [INFO] Running com.finora.infrastructure.security.SecurityConfigTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.781 s -- in com.finora.infrastructure.security.SecurityConfigTest
  [INFO] Running com.finora.infrastructure.web.auth.AuthControllerTest
  [INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.882 s -- in com.finora.infrastructure.web.auth.AuthControllerTest
  [INFO] Running com.finora.infrastructure.web.auth.AuthFlowIT
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 15.19 s -- in com.finora.infrastructure.web.auth.AuthFlowIT
  [INFO] Running com.finora.infrastructure.web.finance.CategoryApiIT
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 9.659 s -- in com.finora.infrastructure.web.finance.CategoryApiIT
  [INFO] Running com.finora.infrastructure.web.finance.CategoryControllerTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.229 s -- in com.finora.infrastructure.web.finance.CategoryControllerTest
  [INFO] Running com.finora.infrastructure.web.finance.TransactionApiIT
  [INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 11.88 s -- in com.finora.infrastructure.web.finance.TransactionApiIT
  [INFO] Running com.finora.infrastructure.web.finance.TransactionControllerTest
  [INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.462 s -- in com.finora.infrastructure.web.finance.TransactionControllerTest
  [INFO] Running com.finora.infrastructure.web.finance.TransactionHistoryCrudIT
  [INFO] Tests run: 7, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 11.90 s -- in com.finora.infrastructure.web.finance.TransactionHistoryCrudIT
  [INFO] Tests run: 329, Failures: 0, Errors: 0, Skipped: 0
  [INFO] BUILD SUCCESS
  [INFO] Total time:  02:03 min
  ```

### 2. Matriz de Validação do DoD (`T-07`)

| Critério do DoD / Requisito | Cobertura de Testes | Evidência / Resultado | Status |
| :--- | :--- | :--- | :--- |
| 100% das queries filtram `user_id = :authenticatedUserId` e `deleted_at IS NULL`, sem JPA (`RNF-02`, `RNF-08`, `CA-06`) | `JdbcCategoryRepositoryTest` (4), `DomainFinancePurityTest` (1), `TransactionHistoryCrudIT` (7) | `JdbcTransactionRepository` aplica `user_id = :userId AND deleted_at IS NULL` em `findActiveByIdAndUserId`, `findActiveByIdAndUserIdForUpdate`, `findActivePage`, `updateActive` e `softDelete`; `JdbcCategoryRepository.findByIdsForUser` filtra `is_system = TRUE OR user_id = :userId`; domínio `domain/finance/` permanece 100% puro. | **PASS** |
| Proteção anti-IDOR / BOLA (`CA-03`): Usuário B recebe `404` uniforme em `GET`/`PATCH`/`DELETE` de recurso do Usuário A, listagem isolada e bloqueio de categoria privada alheia em `PATCH` (`RNF-02`, `CA-03`) | `GetTransactionUseCaseTest` (3), `UpdateTransactionUseCaseTest` (9), `DeleteTransactionUseCaseTest` (2), `TransactionHistoryCrudIT` (7) | Usuário B recebe `404 RESOURCE_NOT_FOUND` em `GET /{id}`, `PATCH /{id}` e `DELETE /{id}` sem alterar a linha de Usuário A no PostgreSQL; listagem de Usuário B retorna apenas seus lançamentos; tentativa de `PATCH` apontando `categoryId` para categoria privada de Usuário B é bloqueada com `400 VALIDATION_ERROR` (`Selecione uma categoria.`). Rotas exigem Bearer JWT (`401` sem token). | **PASS** |
| Soft delete (`CA-05`): `DELETE /{id}` grava `deleted_at IS NOT NULL`, oculta de leituras/edições e segundo `DELETE` retorna `404` (`RF-10`, `RNF-08`, `CA-05`) | `DeleteTransactionUseCaseTest` (2), `TransactionControllerTest` (10), `TransactionHistoryCrudIT` (7) | 1º `DELETE` retorna `204 No Content` e grava `deleted_at IS NOT NULL` no PostgreSQL; `GET /transactions`, `GET /{id}`, `PATCH /{id}` e 2º `DELETE /{id}` retornam lista vazia / `404 RESOURCE_NOT_FOUND`. | **PASS** |
| Histórico paginado com filtros opcionais (`from`, `to`, `categoryId`, `type`), ordenação `occurred_at DESC, created_at DESC`, validação `size <= 50`, `page >= 0` e `from <= to` (`RF-08`, `CA-06`) | `TransactionSearchCriteriaTest` (2), `TransactionPageTest` (2), `ListTransactionsUseCaseTest` (8), `TransactionControllerTest` (10), `TransactionHistoryCrudIT` (7) | Valida paginação padrão (`page=0, size=20`), fronteiras (`size=1`, `size=50`, `from == to`, página além do total), rejeição (`page=-1`, `size=0`, `size=51`, `from > to`, datas/UUID/`type` inválidos como `expense`/`BOTH`), ordenação determinística em PostgreSQL real, cálculo de `totalPages` e `offset()` em `long` sem overflow, e ausência de `userId`/`deletedAt` no JSON. | **PASS** |
| Edição parcial (`PATCH /{id}`) revalidando invariantes de domínio, compatibilidade de categoria, limpeza explícita de `description` e concorrência sem perda de atualização (`RF-09`, `M-01`) | `UpdateTransactionUseCaseTest` (9), `TransactionControllerTest` (10), `TransactionHistoryCrudIT` (7) | Distingue campos omitidos de `null` explícito (limpa `description` em `null`/`"   "`, rejeita `null` em campos obrigatórios com mensagens exatas da §8.7), aceita `{}` vazio e fronteira de 200 caracteres, bloqueia `201` chars/valor `<= 0`/data futura (`400`) e categoria incompatível (`422 INCOMPATIBLE_CATEGORY_TYPE`); valida `PATCH` concorrente preservando ambos os campos e rejeição de escrita obsoleta via `updated_at` (`M-01`). | **PASS** |
| Erros HTTP em RFC 7807 (`application/problem+json`) para UUID malformado em path, validação, conflito de categoria e recurso ausente (`RNF-03`, `RNF-09`) | `TransactionControllerTest` (10), `TransactionHistoryCrudIT` (7) | Valida `400 BAD_REQUEST` em `GET`/`PATCH`/`DELETE /api/v1/transactions/not-a-uuid`, `400 VALIDATION_ERROR`, `404 RESOURCE_NOT_FOUND` e `422 INCOMPATIBLE_CATEGORY_TYPE` em `application/problem+json`, e `IllegalStateException` quando uma transação referencia categoria ausente. | **PASS** |
| Regressão das tarefas anteriores (`T-01`..`T-06`) | 38 classes anteriores (288 testes) | 288/288 testes anteriores permaneceram verdes sem regressões. | **PASS** |

### 3. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em `backend/src/test/`)

1. **Novas classes de teste unitário de domínio:**
   - `backend/src/test/java/com/finora/domain/finance/TransactionSearchCriteriaTest.java` (+2 testes: fronteiras `size=1`/`50`, `from == to`, `offset()` em `long` sem overflow e rejeição de `userId == null`, `page < 0`, `size` fora de `[1..50]` e `from > to`).
   - `backend/src/test/java/com/finora/domain/finance/TransactionPageTest.java` (+2 testes: fronteiras de `totalPages` em `0`/`1`/`20`/`21`, cópia defensiva imutável de `items` e rejeição de metadados negativos/inválidos).
2. **Ampliação de testes existentes (`+13 testes`):**
   - `JdbcCategoryRepositoryTest.java` (+2 testes): cobertura de `findByIdsForUser` validando cláusula anti-IDOR `WHERE id IN (:ids) AND (is_system = TRUE OR user_id = :userId)` e guarda sem query para coleção nula/vazia ou `userId == null`.
   - `ListTransactionsUseCaseTest.java` (+3 testes): fronteiras `size=1`/`50`, `from == to`, trim/blank em filtros opcionais, rejeição de `type=expense`/`BOTH` e `IllegalStateException` para categoria ausente no batch lookup.
   - `GetTransactionUseCaseTest.java` (+1 teste): `IllegalStateException` quando a categoria referenciada pela transação está ausente.
   - `UpdateTransactionUseCaseTest.java` (+3 testes): limpeza de `description` em branco (`"   "`), fronteira exata de 200 caracteres com trim, preservação integral em patch vazio (`{}`), rejeição de `null` explícito em campos obrigatórios com mensagens exatas da §8.7 e bloqueio de categoria inacessível/de outro usuário.
   - `TransactionControllerTest.java` (+2 testes): mapeamento RFC 7807 para UUID malformado em path (`GET`/`PATCH`/`DELETE`), erros `400`/`404`/`422` em `GET` e `PATCH`, e verificação de contrato da listagem sem `userId`/`deletedAt`.
   - `TransactionHistoryCrudIT.java` (+1 teste + ampliação): fronteiras em PostgreSQL real para `from == to`, `size=1`, `size=50` e página além do total, bloqueio anti-IDOR em `PATCH` com categoria privada de Usuário B e suporte a `PATCH` com corpo vazio `{}`.

### 4. Checklist de Saída do `qa-engineer` (`T-07`)

- [x] Escrita restrita exclusivamente a `backend/src/test/` e `docs/QA-REPORT.md` (zero alterações em código de produção).
- [x] 100% do DoD da `T-07`, `CA-03`, `CA-05`, `CA-06` e ressalva `M-01` de `docs/REVIEW.md` cobertos por testes automatizados.
- [x] Suíte completa executada via `mvn -B -f backend/pom.xml test` com **329 testes, 0 falhas, 0 erros e 0 ignorados**.
- [x] Histórico anterior de `docs/QA-REPORT.md` (`T-01`..`T-06`) preservado integralmente.

Status: APROVADO



---

## T-08 — Painel Financeiro Mensal (`GET /api/v1/dashboard/summary`)

- **Data:** 2026-12-26
- **Requisitos:** `RF-05`, `RNF-02`, `RNF-06`, `RNF-08`, `CA-01`, `CA-03`, `CA-05`, `CA-06` (Modo: `TDD Estrito (Red -> Green -> Refactor)`)
- **Ressalva de `docs/REVIEW.md` validada em testes:** `M-01` (execução das agregações de totais e de despesas por categoria dentro do mesmo `TransactionTemplate` configurado como `readOnly = true` e `ISOLATION_REPEATABLE_READ`, validação de `month` antes de abrir transação, preservação de snapshot consistente sob escrita concorrente em PostgreSQL real e visibilidade na requisição subsequente).

### 1. Execução da Suíte de Testes

- **Comandos executados:**
  1. `mvn -B -f backend/pom.xml test -Dtest=*Test` (baseline unitário pré-complementação QA) → `Tests run: 301, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, `24.672 s`)
  2. `mvn -B -f backend/pom.xml test` (suíte completa pós-complementação QA, incluindo Testcontainers PostgreSQL 16) → `Tests run: 359, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, `02:36 min`)
- **Ambiente:** Java 21.0.2, Spring Boot 3.4.3, Maven Surefire 3.5.2, Testcontainers (`postgres:16-alpine`, PostgreSQL 16.16)
- **Saída real (suíte completa pós-complementação QA):**
  ```text
  [INFO] Running com.finora.application.auth.AuthenticateUserUseCaseTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.660 s -- in com.finora.application.auth.AuthenticateUserUseCaseTest
  [INFO] Running com.finora.application.auth.GetCurrentUserUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.019 s -- in com.finora.application.auth.GetCurrentUserUseCaseTest
  [INFO] Running com.finora.application.auth.LogoutUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.014 s -- in com.finora.application.auth.LogoutUseCaseTest
  [INFO] Running com.finora.application.auth.OpaqueTokenServiceTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.010 s -- in com.finora.application.auth.OpaqueTokenServiceTest
  [INFO] Running com.finora.application.auth.RefreshSessionUseCaseTest
  [INFO] Tests run: 7, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.227 s -- in com.finora.application.auth.RefreshSessionUseCaseTest
  [INFO] Running com.finora.application.auth.RegisterUserUseCaseTest
  [INFO] Tests run: 11, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.178 s -- in com.finora.application.auth.RegisterUserUseCaseTest
  [INFO] Running com.finora.application.finance.CreateTransactionUseCaseTest
  [INFO] Tests run: 16, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.839 s -- in com.finora.application.finance.CreateTransactionUseCaseTest
  [INFO] Running com.finora.application.finance.DeleteTransactionUseCaseTest
  [INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.011 s -- in com.finora.application.finance.DeleteTransactionUseCaseTest
  [INFO] Running com.finora.application.finance.GetDashboardSummaryUseCaseTest
  [INFO] Tests run: 19, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.152 s -- in com.finora.application.finance.GetDashboardSummaryUseCaseTest
  [INFO] Running com.finora.application.finance.GetTransactionUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.012 s -- in com.finora.application.finance.GetTransactionUseCaseTest
  [INFO] Running com.finora.application.finance.ListCategoriesUseCaseTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.010 s -- in com.finora.application.finance.ListCategoriesUseCaseTest
  [INFO] Running com.finora.application.finance.ListTransactionsUseCaseTest
  [INFO] Tests run: 8, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.034 s -- in com.finora.application.finance.ListTransactionsUseCaseTest
  [INFO] Running com.finora.application.finance.UpdateTransactionUseCaseTest
  [INFO] Tests run: 9, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.050 s -- in com.finora.application.finance.UpdateTransactionUseCaseTest
  [INFO] Running com.finora.domain.auth.DomainAuthPurityTest
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.024 s -- in com.finora.domain.auth.DomainAuthPurityTest
  [INFO] Running com.finora.domain.auth.EmailTest
  [INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.040 s -- in com.finora.domain.auth.EmailTest
  [INFO] Running com.finora.domain.auth.RefreshTokenTest
  [INFO] Tests run: 11, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.040 s -- in com.finora.domain.auth.RefreshTokenTest
  [INFO] Running com.finora.domain.auth.UserTest
  [INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.031 s -- in com.finora.domain.auth.UserTest
  [INFO] Running com.finora.domain.finance.CategoryTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.020 s -- in com.finora.domain.finance.CategoryTest
  [INFO] Running com.finora.domain.finance.DashboardSummaryTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.018 s -- in com.finora.domain.finance.DashboardSummaryTest
  [INFO] Running com.finora.domain.finance.DomainFinancePurityTest
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.034 s -- in com.finora.domain.finance.DomainFinancePurityTest
  [INFO] Running com.finora.domain.finance.MoneyTest
  [INFO] Tests run: 29, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.104 s -- in com.finora.domain.finance.MoneyTest
  [INFO] Running com.finora.domain.finance.TransactionDateTest
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.017 s -- in com.finora.domain.finance.TransactionDateTest
  [INFO] Running com.finora.domain.finance.TransactionPageTest
  [INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.021 s -- in com.finora.domain.finance.TransactionPageTest
  [INFO] Running com.finora.domain.finance.TransactionSearchCriteriaTest
  [INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.013 s -- in com.finora.domain.finance.TransactionSearchCriteriaTest
  [INFO] Running com.finora.domain.finance.TransactionTest
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.032 s -- in com.finora.domain.finance.TransactionTest
  [INFO] Running com.finora.domain.idempotency.DomainIdempotencyPurityTest
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.022 s -- in com.finora.domain.idempotency.DomainIdempotencyPurityTest
  [INFO] Running com.finora.domain.idempotency.IdempotencyKeyTest
  [INFO] Tests run: 14, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.058 s -- in com.finora.domain.idempotency.IdempotencyKeyTest
  [INFO] Running com.finora.domain.idempotency.IdempotencyRecordTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.021 s -- in com.finora.domain.idempotency.IdempotencyRecordTest
  [INFO] Running com.finora.FinoraApplicationBootstrapTest
  [INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 7.537 s -- in com.finora.FinoraApplicationBootstrapTest
  [INFO] Running com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 61.64 s -- in com.finora.infrastructure.persistence.FlywayMigrationIT
  [INFO] Running com.finora.infrastructure.persistence.JdbcAuthRepositoriesIT
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 8.274 s -- in com.finora.infrastructure.persistence.JdbcAuthRepositoriesIT
  [INFO] Running com.finora.infrastructure.persistence.JdbcCategoryRepositoryTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.151 s -- in com.finora.infrastructure.persistence.JdbcCategoryRepositoryTest
  [INFO] Running com.finora.infrastructure.persistence.JdbcIdempotencyRepositoryTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.010 s -- in com.finora.infrastructure.persistence.JdbcIdempotencyRepositoryTest
  [INFO] Running com.finora.infrastructure.security.BcryptPasswordHasherTest
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.220 s -- in com.finora.infrastructure.security.BcryptPasswordHasherTest
  [INFO] Running com.finora.infrastructure.security.CookieServiceTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.017 s -- in com.finora.infrastructure.security.CookieServiceTest
  [INFO] Running com.finora.infrastructure.security.JwtAuthenticationFilterTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.008 s -- in com.finora.infrastructure.security.JwtAuthenticationFilterTest
  [INFO] Running com.finora.infrastructure.security.JwtTokenServiceTest
  [INFO] Tests run: 16, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.036 s -- in com.finora.infrastructure.security.JwtTokenServiceTest
  [INFO] Running com.finora.infrastructure.security.RateLimitFilterTest
  [INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.033 s -- in com.finora.infrastructure.security.RateLimitFilterTest
  [INFO] Running com.finora.infrastructure.security.SecurityConfigTest
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.562 s -- in com.finora.infrastructure.security.SecurityConfigTest
  [INFO] Running com.finora.infrastructure.web.auth.AuthControllerTest
  [INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.518 s -- in com.finora.infrastructure.web.auth.AuthControllerTest
  [INFO] Running com.finora.infrastructure.web.auth.AuthFlowIT
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 16.29 s -- in com.finora.infrastructure.web.auth.AuthFlowIT
  [INFO] Running com.finora.infrastructure.web.finance.CategoryApiIT
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 9.846 s -- in com.finora.infrastructure.web.finance.CategoryApiIT
  [INFO] Running com.finora.infrastructure.web.finance.CategoryControllerTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.170 s -- in com.finora.infrastructure.web.finance.CategoryControllerTest
  [INFO] Running com.finora.infrastructure.web.finance.DashboardApiIT
  [INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 10.56 s -- in com.finora.infrastructure.web.finance.DashboardApiIT
  [INFO] Running com.finora.infrastructure.web.finance.DashboardControllerTest
  [INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.148 s -- in com.finora.infrastructure.web.finance.DashboardControllerTest
  [INFO] Running com.finora.infrastructure.web.finance.TransactionApiIT
  [INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 11.63 s -- in com.finora.infrastructure.web.finance.TransactionApiIT
  [INFO] Running com.finora.infrastructure.web.finance.TransactionControllerTest
  [INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.400 s -- in com.finora.infrastructure.web.finance.TransactionControllerTest
  [INFO] Running com.finora.infrastructure.web.finance.TransactionHistoryCrudIT
  [INFO] Tests run: 7, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 11.48 s -- in com.finora.infrastructure.web.finance.TransactionHistoryCrudIT
  [INFO] Tests run: 359, Failures: 0, Errors: 0, Skipped: 0
  [INFO] BUILD SUCCESS
  [INFO] Total time:  02:36 min
  ```

### 2. Matriz de Validação do DoD (`T-08`)

| Critério do DoD / Requisito | Cobertura de Testes | Evidência / Resultado | Status |
| :--- | :--- | :--- | :--- |
| Agrega apenas transações ativas (`deleted_at IS NULL`) do usuário autenticado dentro do intervalo exato `[primeiroDiaMes, ultimoDiaMes]` (`RF-05`, `RNF-02`, `RNF-08`, `CA-03`, `CA-05`, `CA-06`) | `GetDashboardSummaryUseCaseTest` (19), `DashboardApiIT` (6) | Inclui fronteiras `2026-04-01` e `2026-04-30`, exclui meses adjacentes (`2026-03-31`, `2026-05-01`), trata ano bissexto (`2024-02-29`), isola Usuário A e Usuário B (`CA-03`), exclui tanto `INCOME` quanto `EXPENSE` com soft delete (`CA-05`), e separa corretamente `INCOME` vs `EXPENSE` em categoria `BOTH` (`Outros`) sem somar receita em `expensesByCategory`. | **PASS** |
| Precisão decimal (`CA-01`, `RNF-06`): `balance = totalIncome - totalExpense` exato em `BigDecimal`, `expensesByCategory` com `total` e `percentage` em `RoundingMode.HALF_EVEN` | `DashboardSummaryTest` (5), `GetDashboardSummaryUseCaseTest` (19), `DashboardApiIT` (6), `DomainFinancePurityTest` (1) | Valida exatidão decimal (`3200.00 - 1450.50 = 1749.50`, `0.10 + 0.20 = 0.30`, saldo negativo `-0.30` / `-0.22` / `-150.75`), empates `HALF_EVEN` (`12.505 -> 12.50`, `12.515 -> 12.52`, `0.1050 -> 0.10`, `0.3150 -> 0.32`), ordenação `total DESC, categoryName ASC`, e zero `float`/`double` em `domain/finance/`. | **PASS** |
| Valores monetários e percentuais serializados estritamente como string decimal em JSON e padrão de mês atual em `America/Sao_Paulo` (`RF-05`, `RNF-06`) | `GetDashboardSummaryUseCaseTest` (19), `DashboardControllerTest` (5), `DashboardApiIT` (6) | Verifica `.isString()` para `totalIncome`, `totalExpense`, `balance`, `expensesByCategory[].total` e `expensesByCategory[].percentage`, ausência de `userId`, mês vazio retornando `"0.00"` e `expensesByCategory: []`, mês apenas com receita retornando `expensesByCategory: []`, e virada exata de mês em `America/Sao_Paulo` (`2026-05-01T01:30:00Z -> 2026-04` vs `2026-05-01T03:00:00Z -> 2026-05`). | **PASS** |
| Mês inválido retorna `400 VALIDATION_ERROR` em RFC 7807 sem abrir transação, autenticação obrigatória (`401`) e erro inesperado sanitizado (`500`) (`RF-05`, `RNF-09`) | `GetDashboardSummaryUseCaseTest` (19), `DashboardControllerTest` (5), `DashboardApiIT` (6) | Rejeita 11 formatos inválidos (`2026-4`, `2026-13`, `2026-00`, `26-04`, `2026/04`, `2026-04-01`, `abc`, `+2026-04`, `-2026-04`, `abcd-01`, `2026-04a`) sem interagir com `transactionManager`/`transactionRepository`; rota exige Bearer JWT (`401 UNAUTHORIZED`); exceção inesperada retorna `500 INTERNAL_SERVER_ERROR` sem stack trace nem detalhes internos. | **PASS** |
| Consistência de snapshot sob escrita concorrente (`M-01` de `docs/REVIEW.md`) | `GetDashboardSummaryUseCaseTest` (19), `DashboardApiIT` (6) | Valida `readOnly = true` + `ISOLATION_REPEATABLE_READ` no `TransactionTemplate`, rollback em exceção de repositório, snapshot consistente em PostgreSQL real quando uma escrita concorre entre `summarizeMonthlyTotals` e `summarizeMonthlyExpensesByCategory`, e consistência na requisição HTTP subsequente. | **PASS** |
| Regressão das tarefas anteriores (`T-01`..`T-07`) | 45 classes anteriores (329 testes) | 329/329 testes anteriores permaneceram verdes sem regressões. | **PASS** |

### 3. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em `backend/src/test/`)

1. **`GetDashboardSummaryUseCaseTest.java` (+7 execuções):**
   - Ampliados formatos inválidos de mês (`-2026-04`, `abcd-01`, `2026-04a`).
   - Adicionado `rollsOverToNewMonthAtExactSaoPauloMidnightBoundary` (fronteira exata `00:00:00-03:00` / `03:00:00Z`).
   - Adicionado `computesNegativeBalanceAndHalfEvenScaleFromFourDecimalTotals` (saldo negativo e `HALF_EVEN` a partir de 4 casas decimais).
   - Adicionado `rejectsNullUserIdAndNullDependenciesWithoutStartingTransaction` (guardas de nulidade sem abrir transação).
   - Adicionado `rollsBackTransactionWhenRepositoryThrowsDuringAggregation` (verificação explícita de `rollback`).
2. **`DashboardControllerTest.java` (+2 testes + asserções estritas):**
   - Adicionadas asserções explícitas `.isString()` em todos os campos monetários e percentuais.
   - Adicionados `serializesNegativeBalanceAsDecimalStringAndPassesBlankMonthToUseCase` e `mapsUnexpectedErrorTo500ProblemDetailWithoutLeakingDetails`.
3. **`DashboardApiIT.java` (+1 teste + ampliação de soft delete):**
   - Ampliado `isolatesSummaryBetweenUsersAndExcludesSoftDeletedTransactions` para cobrir soft delete de `INCOME` além de `EXPENSE`.
   - Adicionado `handlesIncomeOnlyNegativeBalanceBothCategorySeparationAndDecimalPrecision` cobrindo em PostgreSQL real: mês somente com receita, mês somente com despesa e saldo negativo + armadilha clássica IEEE-754 (`0.10 + 0.20 = 0.30`), e separação de `INCOME`/`EXPENSE` na categoria `BOTH` (`Outros`).

### 4. Checklist de Saída do `qa-engineer` (`T-08`)

- [x] Escrita restrita exclusivamente a `backend/src/test/` e `docs/QA-REPORT.md` (zero alterações em código de produção).
- [x] 100% do DoD da `T-08`, `CA-01`, `CA-03`, `CA-05`, `CA-06` e ressalva `M-01` de `docs/REVIEW.md` cobertos por testes automatizados.
- [x] Suíte completa executada via `mvn -B -f backend/pom.xml test` com **359 testes, 0 falhas, 0 erros e 0 ignorados**.
- [x] Histórico anterior de `docs/QA-REPORT.md` (`T-01`..`T-07`) preservado integralmente.

Status: APROVADO

---

## T-09 — Bootstrap do Frontend, Tokens do `DESIGN.md` e `httpClient`

- **Data:** 2026-12-26
- **Requisitos:** `RF-03`, `RNF-01`, `RNF-04`, `RNF-10`, `CA-09`, `CA-10` (Modo: `Teste Pós-Implementação`)
- **Ressalvas de `docs/REVIEW.md` validadas em testes:** `M-01` (refresh concorrente repetido após falha bloqueado quando `tokenStore` já foi limpo e sem refresh em andamento), reutilização de token recém-renovado em `401` atrasado, retry único após refresh em `401` persistente, `Retry-After` em segundos e HTTP-date (futuro/passado/inválido), conversão de falha de leitura do corpo em `NetworkError` e JSON inválido em `ApiError`, e armadilha/recuperação/restauração de foco no `Dialog`.

### 1. Execução da Suíte de Testes e Qualidade

- **Comandos executados:**
  1. `npm --prefix frontend run typecheck` (`tsc --noEmit`) → **0 erros**
  2. `npm --prefix frontend run lint` (`eslint .`) → **0 erros, 0 warnings**
  3. `npm --prefix frontend test` (`vitest run`) → **Baseline:** 21/21; **Final pós-complementação QA:** 33/33 (**0 falhas, 0 ignorados**)
  4. `npm --prefix frontend run build` (`tsc --noEmit && vite build`) → **BUILD SUCCESS** (`2.68s`)
- **Ambiente:** Node / Vite 6.4.6, TypeScript 5.8.3 (`strict`, `noImplicitAny`, `noUncheckedIndexedAccess`), ESLint 9 (`strictTypeChecked` + `jsx-a11y`), Vitest 3.2.7, Testing Library, `vitest-axe`
- **Saída real (pós-complementação QA):**
  ```text
  > finora-frontend@0.1.0 typecheck
  > tsc --noEmit

  > finora-frontend@0.1.0 lint
  > eslint .

  > finora-frontend@0.1.0 test
  > vitest run

   RUN  v3.2.7 D:/Workspace/Projects/finora/frontend

   ✓ src/shared/api/httpClient.test.ts (20 tests) 26ms
   ✓ src/app/App.test.tsx (4 tests) 527ms
   ✓ src/shared/components/BaseComponents.test.tsx (9 tests) 1146ms
     ✓ Accessible base UI components > traps focus inside Dialog including when focus escapes outside, and restores focus on close  323ms

   Test Files  3 passed (3)
        Tests  33 passed (33)
     Start at  16:32:38
     Duration  4.65s (transform 180ms, setup 720ms, collect 2.89s, tests 1.70s, environment 3.54s, prepare 874ms)

  > finora-frontend@0.1.0 build
  > tsc --noEmit && vite build

  vite v6.4.6 building for production...
  transforming...
  ✓ 1649 modules transformed.
  rendering chunks...
  computing gzip size...
  dist/index.html                   0.70 kB │ gzip:  0.40 kB
  dist/assets/index-BHjH9Yjb.css   15.31 kB │ gzip:  4.06 kB
  dist/assets/index-B6YOu50B.js   276.61 kB │ gzip: 87.33 kB
  ✓ built in 2.68s
  ```

### 2. Matriz de Validação do DoD (`T-09`)

| Critério do DoD / Requisito | Cobertura de Testes / Evidência | Resultado | Status |
| :--- | :--- | :--- | :--- |
| `tsc --noEmit`, lint (`eslint .`), `vitest` e `vite build` passam sem erros e sem `any` (`CA-10`, `RNF-10`) | Execução real de `typecheck`, `lint`, `test` e `build`; `tsconfig.json` (`strict: true`, `noImplicitAny: true`, `noUncheckedIndexedAccess: true`); `eslint.config.js` (`@typescript-eslint/no-explicit-any: "error"`) | 0 erros de tipo, 0 erros/warnings de lint, 33/33 testes passando, bundle de produção gerado sem erros. | **PASS** |
| Zero `VITE_*` sensíveis, zero `dangerouslySetInnerHTML`/`innerHTML`/`eval` e zero tokens em `localStorage`/`sessionStorage` (`RNF-01`, `CA-10`) | Inspeção estática em `frontend/src/` + `httpClient.test.ts` (`never stores access tokens in localStorage or sessionStorage and does not log them`) | Única variável pública é `VITE_API_BASE_URL` (URL base pública); zero `dangerouslySetInnerHTML`/`innerHTML`/`eval`/`@ts-ignore`; `tokenStore` mantém access token estritamente em memória sem gravação em `Storage` nem vazamento em `console.*`. | **PASS** |
| `httpClient` envia `credentials: "include"`, `X-Requested-With: finora-web` e enfileira retries com single-flight refresh em `401` (`RF-03`, `RNF-01`, `M-01`) | `src/shared/api/httpClient.test.ts` (20 testes) | Valida envio de `credentials: "include"`, imposição imutável de `X-Requested-With: finora-web`, preservação de headers custom (`Idempotency-Key`), `Content-Type: application/json`, deduplicação de 3 requisições concorrentes em 1 único `/auth/refresh`, reuso de token em `401` atrasado, bloqueio de refresh duplicado após falha (`M-01`), limite de 1 retry em `401` persistente, bypass de refresh em rotas `/api/v1/auth/*` e `skipAuthRefresh`, tratamento de `204 No Content`, propagação de `AbortError`, fallback para erro não-JSON (`502`), `Retry-After` (segundos/HTTP-date/fronteiras), `NetworkError` em falha de rede/leitura de stream e `ApiError` em contrato Zod/JSON inválido. | **PASS** |
| Componentes base acessíveis (`Button`, `Input`, `Dialog`, `Alert`) com alvos `>= 48x48 dp`, foco visível e zero violações `vitest-axe` (`RNF-04`, `CA-09`) | `src/shared/components/BaseComponents.test.tsx` (9 testes) | Valida todas as variantes de `Button` (`primary`, `secondary`, `danger`, `ghost`), `type="button"` padrão, `min-h-12`/`min-w-12` (`48x48 dp`), `aria-busy="true"` e bloqueio de clique em `disabled`/`isLoading`; `Input` com e sem erro/helper (`aria-invalid`, `aria-describedby`, `role="alert"`); `Alert` (`error` assertive vs `success`/`warning`/`info` polite); `Dialog` bloqueando clique no backdrop por padrão, fechamento opt-in no backdrop, `Escape`, `role="alertdialog"`, `showCloseButton={false}`, foco em painel sem focáveis, focus trap com recuperação de escape e restauração ao disparador; `vitest-axe` 0 violações. | **PASS** |
| Shell `src/app/` (`AppRouter`, `AppLayout` mobile-first, `ErrorBoundary`) e tokens de `docs/DESIGN.md` (`RNF-04`, `CA-09`) | `src/app/App.test.tsx` (4 testes) + `src/app/tokens.css` | Valida navegação entre `/` (`Painel financeiro`) e `/transactions` (`Movimentações`), redirecionamento de rota desconhecida (`*` -> `/`), skip link `#main-content`, landmarks `Navegação principal` e `Navegação inferior`, saudação + botão `Sair`, `ErrorBoundary` sem stack trace com recuperação via `Tentar novamente`, e `vitest-axe` 0 violações em todos os estados. | **PASS** |

### 3. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em arquivos de teste do frontend)

1. **`frontend/src/shared/api/httpClient.test.ts` (+7 testes, total 20):**
   - Adicionado teste para `204 No Content` sem parsing JSON.
   - Adicionado teste de propagação direta de `AbortError` sem encapsulamento em `NetworkError`.
   - Adicionado teste de bypass de refresh em `401` para `/api/v1/auth/register`, `/api/v1/auth/refresh`, `/api/v1/auth/logout` e `skipAuthRefresh: true`.
   - Adicionado teste de fallback para `ApiError` genérico quando resposta de erro retorna HTML não-JSON (`502`).
   - Adicionado teste de preservação de `Idempotency-Key`, imposição não sobrescrevível de `X-Requested-With: finora-web`, `Content-Type: application/json` e omissão de `Authorization` com `skipAuth: true`.
   - Adicionado teste de limpeza de token e notificação `sessionExpired` quando `/auth/refresh` falha por erro de rede ou contrato inválido (`accessToken: ""`).
   - Adicionado teste de fronteiras para `parseRetryAfterHeader` (`null`, `""`, `"   "`, `"0"`, `"-10"`, `"  15  "`) e `buildFieldErrorMap` (`undefined`, `[]`, campo duplicado preservando primeira mensagem).
2. **`frontend/src/shared/components/BaseComponents.test.tsx` (+4 testes, total 9):**
   - Adicionado teste de `Button` validando `type="button"`, classes de toque `min-h-12`/`min-w-12`, variantes `danger`/`ghost`, `fullWidth`, bloqueio de clique em `disabled`/`isLoading` e `vitest-axe`.
   - Adicionado teste de `Input` sem erro (`aria-invalid` ausente, sem `role="alert"`) e apenas com `helperText` + `vitest-axe`.
   - Adicionado teste de `Alert` variantes `warning` e `info` com `role="status"` + `aria-live="polite"` + `vitest-axe`.
   - Adicionado teste de `Dialog` para `open={false}`, `role="alertdialog"`, `showCloseButton={false}`, `closeOnBackdropClick={true}`, clique interno sem fechar e `Tab` em painel sem elementos focáveis + `vitest-axe`.
3. **`frontend/src/app/App.test.tsx` (+1 teste + ampliação de `ErrorBoundary`, total 4):**
   - Ampliado teste do `ErrorBoundary` para validar `vitest-axe` no estado de erro e recuperação real da renderização ao clicar em `"Tentar novamente"` com chamada a `onReset`.
   - Adicionado teste de redirecionamento de rota desconhecida (`*` -> `/`), skip link (`#main-content`) e landmarks de navegação desktop/mobile + `vitest-axe`.

### 4. Checklist de Saída do `qa-engineer` (`T-09`)

- [x] Escrita restrita exclusivamente a arquivos de teste (`*.test.ts`/`*.test.tsx`) e `docs/QA-REPORT.md` (zero alterações em código de produção).
- [x] 100% do DoD da `T-09`, `CA-09`, `CA-10` e pontos de `docs/REVIEW.md` cobertos por testes automatizados.
- [x] Suíte completa executada (`typecheck`, `lint`, `vitest run` com `vitest-axe`, `vite build`) com **33 testes, 0 falhas, 0 erros e 0 ignorados**.
- [x] Histórico anterior de `docs/QA-REPORT.md` (`T-01`..`T-08`) preservado integralmente.

Status: APROVADO

---

## T-10 — Fluxo de Autenticação no Frontend (Login, Cadastro e Sessão em Memória)

- **Data:** 2026-12-27
- **Requisitos:** `RF-01`, `RF-02`, `RF-03`, `RNF-01`, `RNF-04`, `RNF-10`, `CA-09` (Modo: `TDD Estrito (Red -> Green -> Refactor)`)
- **Ressalvas de `docs/REVIEW.md` validadas em testes:** `M-01` (`mapAuthSubmitError` usando exclusivamente mensagens fixas seguras por fluxo e allowlist de campos em `400`/`422`, sem repassar `title`, `detail` ou mensagens livres do `ProblemDetail`) e `M-02` (`AuthProvider` usando `sessionVersionRef` monotônico para ignorar resolução ou falha tardias do refresh de boot após `login`, `register`, `logout` ou expiração de sessão).

### 1. Execução da Suíte de Testes e Qualidade

- **Comandos executados:**
  1. `npm --prefix frontend run typecheck` (`tsc --noEmit`) → **0 erros**
  2. `npm --prefix frontend run lint` (`eslint .`) → **0 erros, 0 warnings**
  3. `npm --prefix frontend test` (`vitest run`) → **Baseline:** 65/65 (10 arquivos); **Final pós-complementação QA:** **80/80** (10 arquivos, **0 falhas, 0 ignorados**)
  4. `npm --prefix frontend run build` (`tsc --noEmit && vite build`) → **BUILD SUCCESS** (`8.88s`)
- **Ambiente:** Node / Vite 6.3.5, TypeScript 5.8.3 (`strict`, `noImplicitAny`, `noUncheckedIndexedAccess`), ESLint 9 (`strictTypeChecked` + `jsx-a11y`), Vitest 3.2.7, Testing Library, `vitest-axe`
- **Saída real (pós-complementação QA):**
  ```text
  > finora-frontend@0.1.0 lint
  > eslint .

  > finora-frontend@0.1.0 test
  > vitest run

   RUN  v3.2.7 D:/Workspace/Projects/finora/frontend

   ✓ src/features/auth/model/authError.test.ts (6 tests) 23ms
   ✓ src/features/auth/model/authSchemas.test.ts (9 tests) 28ms
   ✓ src/shared/api/httpClient.test.ts (20 tests) 96ms
   ✓ src/features/auth/api/authApi.test.ts (6 tests) 41ms
   ✓ src/features/auth/hooks/useAuth.test.tsx (9 tests) 745ms
   ✓ src/features/auth/components/ProtectedRoute.test.tsx (3 tests) 372ms
   ✓ src/app/App.test.tsx (4 tests) 693ms
   ✓ src/shared/components/BaseComponents.test.tsx (9 tests) 1147ms
   ✓ src/features/auth/components/LoginPage.test.tsx (8 tests) 3751ms
   ✓ src/features/auth/components/RegisterPage.test.tsx (6 tests) 4259ms

   Test Files  10 passed (10)
        Tests  80 passed (80)
     Start at  09:59:14
     Duration  15.04s

  > finora-frontend@0.1.0 build
  > tsc --noEmit && vite build

  vite v6.4.6 building for production...
  transforming...
  ✓ 1673 modules transformed.
  rendering chunks...
  computing gzip size...
  dist/index.html                   0.72 kB │ gzip:   0.41 kB
  dist/assets/index-D3mgqmej.css   15.99 kB │ gzip:   4.15 kB
  dist/assets/index-QookjtIE.js   347.06 kB │ gzip: 104.27 kB
  ✓ built in 8.88s
  ```

### 2. Matriz de Validação do DoD (`T-10`)

| Critério do DoD / Requisito | Cobertura de Testes / Evidência | Resultado | Status |
| :--- | :--- | :--- | :--- |
| Schemas Zod validam nome, e-mail e senha com normalização e fronteiras; erros inline vinculados via `aria-invalid="true"` + `aria-describedby` preservando campos (`RF-01`, `RF-02`, `RNF-04`) | `authSchemas.test.ts` (9), `LoginPage.test.tsx` (8), `RegisterPage.test.tsx` (6) | Valida fronteiras de `name` (`2..100` pós-trim, rejeição de whitespace-only e `1`/`101`), `email` (trim + lowercase, fronteira `255` vs `256`), `password` (`8..128`, letra + número), `authResponseSchema` (`expiresIn > 0` inteiro, `accessToken`/`user` obrigatórios); formulários exibem erros inline com `aria-invalid="true"` e `aria-describedby` preservando dados digitados. | **PASS** |
| Access token armazenado exclusivamente em memória (zero `localStorage`); reidratação no boot via `POST /api/v1/auth/refresh` e `X-Requested-With: finora-web` (`RF-03`, `RNF-01`) | `authApi.test.ts` (6), `useAuth.test.tsx` (9), `LoginPage.test.tsx`, `RegisterPage.test.tsx` + varredura estática em `frontend/src/features/auth/` | Zero ocorrências de `localStorage`, `dangerouslySetInnerHTML`, `innerHTML`, `eval`, `@ts-ignore` ou `any` em produção; `login`/`register`/`refresh` omitem `Authorization` e enviam `credentials: "include"` + `X-Requested-With: finora-web`; `getMe` envia `Bearer` em memória; `localStorage.length === 0` confirmado em boot, login, cadastro e logout. | **PASS** |
| Logout revoga no backend (`POST /api/v1/auth/logout`) e limpa estado em memória + `sessionStorage` mesmo em falha de rede (`RF-03`, `RNF-01`) | `authApi.test.ts` (6), `useAuth.test.tsx` (9) | Valida chamada a `/api/v1/auth/logout` (204), limpeza de `tokenStore`, limpeza de `sessionStorage` (rascunhos) e transição para `unauthenticated` tanto em sucesso quanto quando a requisição remota falha. | **PASS** |
| Estados `loading` / `error` tratados, proteção contra open redirect e ressalvas `M-01`/`M-02` de `docs/REVIEW.md` (`RF-01`, `RF-02`, `RF-03`, `RNF-04`) | `authError.test.ts` (6), `useAuth.test.tsx` (9), `LoginPage.test.tsx` (8), `RegisterPage.test.tsx` (6), `ProtectedRoute.test.tsx` (3) | Valida `loading` (`Verificando sua sessão...` com `aria-busy="true"`, botões `"Entrando..."` / `"Criando conta..."` desabilitados), retry em erro de rede, `401` genérico no login, `409` no cadastro, `429` com e sem `Retry-After` válido, allowlist de campos por fluxo em `400`/`422` sem vazar `detail`/`title` (`M-01`), guarda monotônica `sessionVersionRef` ignorando refresh de boot tardio após login/cadastro/logout (`M-02`), bloqueio de open-redirect (`//evil.example/phish` -> `/`) e preservação de `pathname + search` em `ProtectedRoute`. | **PASS** |
| Testes Testing Library (queries acessíveis) + `vitest-axe` 100% verdes e regressão `T-09` preservada (`CA-09`, `RNF-04`, `RNF-10`) | 10 arquivos de teste (80 testes: 47 em `features/auth/` + 33 de `T-09`) | Todas as páginas e estados (`LoginPage`, `RegisterPage`, `ProtectedRoute`, erro de validação, `401`, `409`, `422`, `429`, toggle de senha) passam `vitest-axe` com 0 violações; 33/33 testes anteriores de `T-09` sem regressões. | **PASS** |

### 3. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em arquivos de teste do frontend)

1. **`frontend/src/features/auth/model/authSchemas.test.ts` (+1 teste + ampliação de fronteiras, total 9):**
   - Adicionadas fronteiras de e-mail (`255` vs `256` caracteres), nome (`2`, `100`, `101`, whitespace-only, `"  A  "`), senha (`8`, `128`, `129` caracteres) e `authResponseSchema`/`authUserSchema` (`expiresIn` `0`, `-60`, `12.5`, `id`/`name` vazios).
2. **`frontend/src/features/auth/model/authError.test.ts` (+3 testes, total 6):**
   - Adicionada cobertura de `422` com isolamento de allowlist por fluxo (`name` filtrado em `login`), isolamento de `401`/`409` por fluxo, fallback de `429` para `retryAfterSeconds` `undefined`/`0`/`-5`/`1.5`, erro genérico desconhecido sem vazamento de mensagem e testes diretos de `extractZodFieldErrors` (primeira mensagem por campo e descarte de paths não-string).
3. **`frontend/src/features/auth/api/authApi.test.ts` (+2 testes, total 6):**
   - Adicionados testes para `getMe()` (`GET /api/v1/auth/me` com `Bearer` + validação Zod) e garantia de omissão do header `Authorization` em `register` e `refresh` mesmo com token pré-existente em memória.
4. **`frontend/src/features/auth/hooks/useAuth.test.tsx` (+3 testes, total 9):**
   - Adicionados testes para `useAuth()` fora de `AuthProvider` (erro descritivo), limpeza local de sessão e `sessionStorage` em `logout()` quando a chamada remota falha, e descarte de refresh de boot tardio após `logout()` (`M-02`).
5. **`frontend/src/features/auth/components/LoginPage.test.tsx` (+3 testes, total 8):**
   - Adicionados testes para bloqueio de open-redirect (`//evil.example/phish` -> `/`), redirecionamento automático quando já autenticado, erros de campo sanitizados em `400` e alerta `429` sem botão de retry + `vitest-axe`.
6. **`frontend/src/features/auth/components/RegisterPage.test.tsx` (+3 testes, total 6):**
   - Adicionados testes para estado `loading` (`Criando conta...` com `disabled` + `aria-busy="true"`), erros inline sanitizados em `422` + `vitest-axe`, e redirecionamento automático quando já autenticado.
7. **`frontend/src/features/auth/components/ProtectedRoute.test.tsx` (ampliação, total 3):**
   - Ampliado teste de redirecionamento para validar preservação exata de `pathname + search` (`/transactions?type=EXPENSE&page=1`) em `location.state.from`.

### 4. Observação Não Bloqueante Identificada no QA

- **Foco em campo inválido após erro `400`/`422` do servidor (`LoginPage.tsx` e `RegisterPage.tsx`):** `focusFirstInvalidField(feedback.fieldErrors)` é chamado dentro do bloco `catch` antes do `finally { setIsSubmitting(false) }` reabilitar os campos (`disabled={isSubmitting}`). Como `.focus()` em `<input disabled>` é ignorado pelo DOM, o foco programático funciona na validação client-side (Zod), mas não é aplicado após erro `400`/`422` vindo do servidor. Não bloqueia o DoD de `T-10` (`aria-invalid`, `aria-describedby`, alertas e `vitest-axe` funcionam normalmente); recomenda-se ajustar em refatoração futura (ex.: mover o foco para após `setIsSubmitting(false)` / `useEffect` ou `queueMicrotask`).

### 5. Checklist de Saída do `qa-engineer` (`T-10`)

- [x] Escrita restrita exclusivamente a arquivos de teste (`*.test.ts`/`*.test.tsx`) e `docs/QA-REPORT.md` (zero alterações em código de produção).
- [x] 100% do DoD da `T-10`, `CA-09` e ressalvas `M-01` e `M-02` de `docs/REVIEW.md` cobertos por testes automatizados.
- [x] Suíte completa executada (`typecheck`, `lint`, `vitest run` com `vitest-axe`, `vite build`) com **80 testes, 0 falhas, 0 erros e 0 ignorados**.
- [x] Histórico anterior de `docs/QA-REPORT.md` (`T-01`..`T-09`) preservado integralmente.

Status: APROVADO


---

## T-11 — Painel Financeiro Mensal no Frontend

- **Data:** 2026-12-27
- **Requisitos:** `RF-05`, `RNF-04`, `RNF-05`, `RNF-06`, `RNF-10`, `CA-09` (Modo: `TDD Estrito (Red -> Green -> Refactor)`)
- **Ressalvas de `docs/REVIEW.md` validadas em testes:** `M-01` (`useDashboardSummary` retornando `loading` e `summary: null` no próprio render ao trocar `month`, descartando respostas ou erros tardios fora de ordem via guarda `isActive` e cancelando requisições anteriores com `AbortController`).

### 1. Execução da Suíte de Testes e Qualidade

- **Comandos executados:**
  1. **Baseline (no terminal da sessão):** `npm --prefix frontend run typecheck`, `npm --prefix frontend run lint`, `npm --prefix frontend test` → **0 erros de tipo, 0 erros/warnings de lint, 109/109 testes passando** (16 arquivos, 0 falhas, 0 ignorados).
  2. **Validação final pós-complementação QA (PowerShell externo do usuário, após travamento da execução em segundo plano no sandbox):** `npm --prefix frontend run typecheck`, `npm --prefix frontend run lint` (0 erros), `npm --prefix frontend test` (**115/115 testes passando** em 16 arquivos, 0 falhas, 0 ignorados) e `npm --prefix frontend run build` (`vite build` com sucesso).
- **Saída real (Baseline registrada na sessão — pré-complementação QA):**
  ```text
  > finora-frontend@0.1.0 typecheck
  > tsc --noEmit

  > finora-frontend@0.1.0 lint
  > eslint .

  > finora-frontend@0.1.0 test
  > vitest run

   RUN  v3.2.7 D:/Workspace/Projects/finora/frontend

   ✓ src/features/dashboard/api/dashboardApi.test.ts (4 tests) 24ms
   ✓ src/shared/api/httpClient.test.ts (20 tests) 63ms
   ✓ src/features/dashboard/hooks/useDashboardSummary.test.ts (4 tests) 507ms
   ✓ src/features/auth/hooks/useAuth.test.tsx (9 tests) 761ms
   ✓ src/features/auth/api/authApi.test.ts (6 tests) 20ms
   ✓ src/features/auth/model/authSchemas.test.ts (9 tests) 15ms
   ✓ src/features/auth/components/ProtectedRoute.test.tsx (3 tests) 332ms
   ✓ src/features/dashboard/components/CategorySummaryList.test.tsx (2 tests) 415ms
   ✓ src/features/dashboard/model/dashboardSchemas.test.ts (6 tests) 7ms
   ✓ src/shared/formatters/currency.test.ts (8 tests) 5ms
   ✓ src/shared/components/BaseComponents.test.tsx (9 tests) 1381ms
   ✓ src/features/dashboard/components/DashboardPage.test.tsx (5 tests) 934ms
   ✓ src/app/App.test.tsx (4 tests) 876ms
   ✓ src/features/auth/model/authError.test.ts (6 tests) 5ms
   ✓ src/features/auth/components/LoginPage.test.tsx (8 tests) 4022ms
   ✓ src/features/auth/components/RegisterPage.test.tsx (6 tests) 4537ms

   Test Files  16 passed (16)
        Tests  109 passed (109)
  ```
- **Validação final pós-complementação QA (PowerShell externo):** `typecheck` (0 erros), `lint` (0 erros), `vitest` (16/16 arquivos, 115/115 testes aprovados, 0 falhas, 0 ignorados) e `vite build` (sucesso).

### 2. Matriz de Validação do DoD (`T-11`)

| Critério do DoD / Requisito | Cobertura de Testes / Evidência | Resultado | Status |
| :--- | :--- | :--- | :--- |
| Formatador BRL (`src/shared/formatters/currency.ts`) opera sobre string decimal com `Intl.NumberFormat("pt-BR", BRL)` e zero aritmética `float` (`RNF-06`) | `currency.test.ts` (8) + varredura estática em `src/shared/formatters/` e `src/features/dashboard/` | Usa `BigInt` + arredondamento `HALF_EVEN` sem `parseFloat`/`Number` sobre valores monetários; preserva precisão acima de `Number.MAX_SAFE_INTEGER` (`9007199254740993.99`); valida fronteiras `-0.0049` -> `R$ 0,00`, `-0.0051` -> `-R$ 0,01`, `+12.5`, percentuais `HALF_EVEN`, rejeição de strings inválidas (`""`, `"1e5"`, `"NaN"`, `"10,50"`, `"10."`, `".50"`) e fallback seguro de `formatMonthLabelPtBr`. | **PASS** |
| Contrato da API validado com Zod (`dashboardSchemas.ts`, `dashboardApi.ts`) (`RNF-06`, `RNF-10`) | `dashboardSchemas.test.ts` (7), `dashboardApi.test.ts` (4) | Rejeita números float no payload, moeda não-`BRL`, meses inválidos (`2026-13`, `2026-00`, `2026-4`, `""`, `2026-04-01`) antes de disparar HTTP, > 4 casas decimais, valores negativos em `totalIncome`/`totalExpense`/`total`/`percentage` e `categoryId` não-UUID; valida envio de `Bearer`, `X-Requested-With: finora-web`, `credentials: "include"` e repasse de `AbortSignal`. | **PASS** |
| Exibe saldo, receitas (`+`), despesas (`-`) com rótulo textual + ícone sem dependência exclusiva de cor (WCAG 1.4.1) e resumo por categoria com percentual textual (`RF-05`, `RNF-04`, `CA-09`) | `DashboardPage.test.tsx` (7), `CategorySummaryList.test.tsx` (3) | Valida rótulos `"Saldo do mês"`, `"Receitas"` (`+ R$ ...` + ícone `ArrowDown`), `"Despesas"` (`- R$ ...` + ícone `ArrowUp`), saldo negativo explícito (`-R$ ...`), mês somente com receita exibindo `"Nenhuma despesa registrada neste mês."`, todos os `iconKey` + fallback com `aria-hidden="true"`, percentuais textuais `(42,74%)` e `role="progressbar"` com `aria-label`, `aria-valuemin="0"`, `aria-valuemax="100"` e `aria-valuenow`. | **PASS** |
| CTA em destaque `"Adicionar despesa"` com alvo de toque `>= 48x48 dp` (`RNF-04`, `RNF-05`, `CA-09`) | `DashboardPage.test.tsx` (7) | Verifica classe `min-h-12` (`48dp`) e disparo do callback `onAddExpense` tanto no estado `success` quanto no estado `empty`. | **PASS** |
| 4 estados obrigatórios (`loading` com `aria-busy="true"`, `empty`, `error` + `"Tentar novamente"`, `success`) e ressalva `M-01` de `docs/REVIEW.md` (`RF-05`, `RNF-04`) | `useDashboardSummary.test.ts` (6), `DashboardPage.test.tsx` (7) | Valida skeleton `aria-busy="true"`, estado vazio, estado de erro com recuperação via `"Tentar novamente"`, transição imediata para `loading` (`summary: null`) na troca de `month`, descarte de respostas e erros tardios fora de ordem (`M-01`) e cancelamento via `AbortController` na troca de mês e unmount. | **PASS** |
| Zero violações `vitest-axe`, segurança estática e regressão `T-09`/`T-10` preservada (`CA-09`, `RNF-10`) | 16 arquivos de teste (115 testes: 35 em `T-11` + 80 de `T-09`/`T-10`) + varredura estática | Zero violações `vitest-axe` em todos os estados (`loading`, `success`, saldo negativo, somente receita, `empty`, `error`, `CategorySummaryList` populado/vazio/todos ícones); zero ocorrências de `any`, `dangerouslySetInnerHTML`, `innerHTML`, `eval`, `@ts-ignore`, `localStorage`, `parseFloat` ou `Number(` em produção. | **PASS** |

### 3. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em arquivos de teste do frontend)

1. **`frontend/src/shared/formatters/currency.test.ts` (ampliação de fronteiras, 8 testes):**
   - Adicionadas fronteiras de arredondamento negativo (`-0.0049` -> `R$ 0,00`, `-0.0051` -> `-R$ 0,01`), sinal `+` com espaços (`"  +12.5  "`), rejeição de notação científica (`"1e5"`), `"NaN"`, `"10."`, `".50"`, percentuais negativos e `HALF_EVEN`, e fallback de `formatMonthLabelPtBr` para meses inválidos.
2. **`frontend/src/features/dashboard/model/dashboardSchemas.test.ts` (+1 teste + ampliação de fronteiras, total 7):**
   - Adicionadas validações de fronteira para 4 vs 5 casas decimais, `categoryId` não-UUID, `categoryName` vazio, `totalExpense`/`percentage` negativos, meses inválidos (`2026-00`, `2026-4`), `isDashboardEmpty` em mês somente com receita, e fronteiras `.49`/`.50`/negativo/inválido em `parsePercentageProgressValue`.
3. **`frontend/src/features/dashboard/api/dashboardApi.test.ts` (ampliação de asserções, 4 testes):**
   - Adicionadas asserções explícitas de `Authorization: Bearer ...`, `X-Requested-With: finora-web`, repasse de `AbortSignal` e bateria de formatos de mês inválidos rejeitados antes da chamada HTTP.
4. **`frontend/src/features/dashboard/hooks/useDashboardSummary.test.ts` (+2 testes, total 6):**
   - Adicionado teste de descarte de erro tardio fora de ordem de mês anterior (`M-01`).
   - Adicionado teste de abort de requisições em voo via `AbortController` na troca de mês e no unmount sem transicionar para estado `error`.
5. **`frontend/src/features/dashboard/components/CategorySummaryList.test.tsx` (+1 teste, total 3):**
   - Adicionado teste cobrindo todos os `iconKey` restantes (`home`, `heart-pulse`, `film`, `book-open`, `wallet`) + ícone fallback desconhecido, `aria-label`/`aria-valuemin`/`aria-valuemax` dos `progressbar` e `vitest-axe`.
6. **`frontend/src/features/dashboard/components/DashboardPage.test.tsx` (+2 testes + ampliação, total 7):**
   - Adicionado teste de mês somente com receita (exibe métricas + mensagem vazia em `CategorySummaryList`, sem acionar estado vazio global) + `vitest-axe`.
   - Adicionado teste de repasse explícito da prop `month` para `dashboardApi.getSummary`.
   - Ampliados testes de saldo negativo (`vitest-axe` + sinais `+`/`-`) e estado vazio (`min-h-12` e clique no CTA `"Adicionar despesa"`).

### 4. Checklist de Saída do `qa-engineer` (`T-11`)

- [x] Escrita restrita exclusivamente a arquivos de teste (`*.test.ts`/`*.test.tsx`) e `docs/QA-REPORT.md` (zero alterações em código de produção).
- [x] 100% do DoD da `T-11`, `CA-09` e ressalva `M-01` de `docs/REVIEW.md` cobertos por testes automatizados.
- [x] Suíte completa validada (`typecheck`, `lint`, `vitest` + `vitest-axe`, `vite build`) com **0 falhas e 0 ignorados**.
- [x] Histórico anterior de `docs/QA-REPORT.md` (`T-01`..`T-10`) preservado integralmente.

Status: APROVADO



---

## T-12 — Modal de Registro de Despesa/Receita (Rascunho, Idempotência, Retry e Cancelamento Seguro)

- **Data:** 2026-12-27
- **Requisitos:** `RF-04`, `RF-06`, `RF-07`, `RNF-04`, `RNF-05`, `RNF-06`, `RNF-07`, `CA-07`, `CA-08`, `CA-09` (Modo: `TDD Estrito (Red -> Green -> Refactor)`)
- **Ressalva de `docs/REVIEW.md` validada em testes:** `M-01` (`useCreateTransaction` associando a `Idempotency-Key` à impressão serializada do payload — reutilizando a mesma chave em retries idênticos, gerando nova chave quando o usuário revisa/altera campos após falha e reutilizando a nova chave em retries subsequentes).

### 1. Execução da Suíte de Testes e Qualidade

- **Comandos executados:**
  1. **Baseline (pré-complementação QA):** `npm --prefix frontend run typecheck`, `npm --prefix frontend run lint`, `npm --prefix frontend test` → **0 erros de tipo, 0 erros/warnings de lint, 143/143 testes passando** (23 arquivos, 0 falhas, 0 ignorados).
  2. **Final (pós-complementação QA):**
     - `npm --prefix frontend run typecheck` (`tsc --noEmit`) → **0 erros** (exit code `0`)
     - `npm --prefix frontend run lint` (`eslint .`) → **0 erros, 0 warnings** (exit code `0`)
     - `npm --prefix frontend run build` (`tsc --noEmit && vite build`) → **BUILD SUCCESS** (`1687 modules transformed`, `built in 4.16s`)
     - `npm --prefix frontend test` (`vitest run`) → **159/159 testes passando** (24 arquivos, **0 falhas, 0 ignorados**)
- **Saída real (pós-complementação QA):**
  ```text
  > finora-frontend@0.1.0 typecheck
  > tsc --noEmit

  > finora-frontend@0.1.0 lint
  > eslint .

  > finora-frontend@0.1.0 build
  > tsc --noEmit && vite build

  vite v6.4.6 building for production...
  transforming...
  ✓ 1687 modules transformed.
  rendering chunks...
  computing gzip size...
  dist/index.html                   0.72 kB │ gzip:   0.41 kB
  dist/assets/index-C1fFY470.css   18.23 kB │ gzip:   4.55 kB
  dist/assets/index-BMUx5cRY.js   375.67 kB │ gzip: 111.96 kB
  ✓ built in 4.16s

  > finora-frontend@0.1.0 test
  > vitest run

   RUN  v3.2.7 D:/Workspace/Projects/finora/frontend

   ✓ src/features/dashboard/hooks/useDashboardSummary.test.ts (6 tests) 703ms
   ✓ src/features/auth/hooks/useAuth.test.tsx (9 tests) 1530ms
   ✓ src/features/dashboard/components/CategorySummaryList.test.tsx (3 tests) 1575ms
   ✓ src/features/auth/components/ProtectedRoute.test.tsx (3 tests) 900ms
   ✓ src/features/transactions/components/DiscardDraftDialog.test.tsx (2 tests) 1007ms
   ✓ src/shared/components/BaseComponents.test.tsx (9 tests) 3179ms
   ✓ src/app/App.test.tsx (4 tests) 2564ms
   ✓ src/shared/api/httpClient.test.ts (20 tests) 130ms
   ✓ src/features/dashboard/components/DashboardPage.test.tsx (9 tests) 5434ms
   ✓ src/features/transactions/hooks/useCreateTransaction.test.ts (6 tests) 134ms
   ✓ src/features/auth/components/LoginPage.test.tsx (8 tests) 7070ms
   ✓ src/features/transactions/components/TransactionModal.test.tsx (9 tests) 7901ms
   ✓ src/features/auth/components/RegisterPage.test.tsx (6 tests) 8272ms
   ✓ src/features/dashboard/api/dashboardApi.test.ts (4 tests) 56ms
   ✓ src/features/auth/api/authApi.test.ts (6 tests) 53ms
   ✓ src/features/transactions/hooks/useTransactionDraft.test.ts (6 tests) 115ms
   ✓ src/features/transactions/api/categoriesApi.test.ts (3 tests) 50ms
   ✓ src/features/auth/model/authSchemas.test.ts (9 tests) 30ms
   ✓ src/features/transactions/model/transactionSchemas.test.ts (10 tests) 22ms
   ✓ src/features/transactions/api/transactionsApi.test.ts (2 tests) 28ms
   ✓ src/shared/formatters/currency.test.ts (8 tests) 12ms
   ✓ src/features/auth/model/authError.test.ts (6 tests) 12ms
   ✓ src/features/dashboard/model/dashboardSchemas.test.ts (7 tests) 17ms
   ✓ src/features/transactions/hooks/useCategories.test.ts (4 tests) 182ms

   Test Files  24 passed (24)
        Tests  159 passed (159)
     Start at  11:09:26
     Duration  35.37s
  ```

### 2. Matriz de Validação do DoD (`T-12`)

| Critério do DoD / Requisito | Cobertura de Testes / Evidência | Resultado | Status |
| :--- | :--- | :--- | :--- |
| `"Adicionar despesa"` abre modal com `EXPENSE` pré-selecionado e data de hoje (`America/Sao_Paulo`); alternância para `INCOME` recarrega categorias compatíveis (`RF-04`, `RF-06`, `CA-07`) | `transactionSchemas.test.ts` (10), `useCategories.test.ts` (4), `categoriesApi.test.ts` (3), `TransactionModal.test.tsx` (9), `DashboardPage.test.tsx` (9) | Valida pré-seleção de `EXPENSE`, fuso `America/Sao_Paulo` (ex.: `2026-04-13T01:30:00Z` -> `2026-04-12`), alternância para `INCOME` recarregando categorias compatíveis, cancelamento de requisições anteriores com `AbortController`, descarte de respostas fora de ordem e recuperação de erro no carregamento de categorias via `"Tentar novamente"`. | **PASS** |
| Clique no backdrop não fecha nem limpa; rascunho persiste em `sessionStorage`; cancelar com dados exibe `"Descartar o preenchimento?"`; cancelar limpo fecha direto (`RF-07`, `CA-07`) | `useTransactionDraft.test.ts` (6), `DiscardDraftDialog.test.tsx` (2), `TransactionModal.test.tsx` (9) | Valida persistência e restauração via `sessionStorage` (`finora_transaction_draft_v1`), fallback seguro para JSON corrompido ou schema inválido, bloqueio de fechamento via backdrop, diálogo `alertdialog` `"Descartar o preenchimento?"` com foco inicial em `"Continuar preenchendo"` (preservando dados), limpeza ao confirmar `"Descartar"` e fechamento direto quando o formulário está limpo. | **PASS** |
| Validação exibe mensagens exatas da seção 8.7 preservando demais campos e sem aritmética `float` (`RF-06`, `RNF-06`, `CA-08`) | `transactionSchemas.test.ts` (10), `TransactionModal.test.tsx` (9) | Valida normalização monetária via `BigInt` acima de `Number.MAX_SAFE_INTEGER` (`9007199254740993,99`), fronteira mínima `0,01`, rejeição de `0`, negativos, `+10,00`, `> 2` casas, notação científica e agrupamento inválido; datas de fronteira (`2000-01-01`, bissexto `2024-02-29` vs `2026-02-29`, futuras); descrição `200` vs `201` chars; mensagens exatas (`"Informe um valor maior que zero."`, `"Selecione uma categoria."`, `"Verifique a data informada."`, `"A descrição deve ter no máximo 200 caracteres."`) com `aria-invalid="true"` preservando os demais campos, tanto client-side quanto em `422` do servidor. | **PASS** |
| Envio desabilita botão com `"Salvando..."`, bloqueia duplo submit e reutiliza `Idempotency-Key` UUID v4 em retries; revisão de payload gera nova chave (`M-01`) (`RNF-05`, `RNF-07`, `CA-08`) | `transactionsApi.test.ts` (2), `useCreateTransaction.test.ts` (6), `TransactionModal.test.tsx` (9) | Valida `POST /api/v1/transactions` com `Idempotency-Key`, `Authorization: Bearer`, `X-Requested-With: finora-web`, `credentials: "include"` e `AbortSignal`; botão `"Salvando..."` desabilitado com `aria-busy="true"` bloqueando duplo clique concorrente; reuso da mesma chave em retries idênticos; geração de nova chave ao editar payload após erro (`M-01`) e reuso da nova chave; diferenciação entre `resetError` (mantém chave) e `resetIntent` (descarta chave). | **PASS** |
| Falha oferece `"Tentar novamente"`, `"Revisar dados"` e `"Cancelar"`; sucesso limpa rascunho, anuncia `"Despesa salva"` / `"Receita salva"` via `aria-live` e atualiza Painel (`RF-06`, `RNF-04`, `CA-08`) | `useCreateTransaction.test.ts` (6), `TransactionModal.test.tsx` (9), `DashboardPage.test.tsx` (9) | Valida mapeamento de falhas de rede, `409`, `429` (com e sem `Retry-After`) e `500` como retryables preservando os dados, ações `"Tentar novamente"`, `"Revisar dados"` e `"Cancelar"` (abrindo `DiscardDraftDialog`), limpeza do `sessionStorage` no sucesso, anúncio via `role="status"` (`"Despesa salva"` e `"Receita salva"`) e recarga automática do `DashboardPage`. | **PASS** |
| Acessibilidade WCAG 2.2 AA (`vitest-axe` 0 violações, alvos `>= 48x48 dp`, ícones + rótulos textuais), segurança estática e regressão `T-09`..`T-11` (`RNF-04`, `RNF-10`, `CA-09`) | 24 arquivos (159 testes: 44 em `T-12` + 115 de `T-09`..`T-11`) + varredura estática em `frontend/src/features/transactions/` | Zero violações `vitest-axe` em `TransactionModal` (padrão, erro de categorias, erro `422`), `DiscardDraftDialog` e `DashboardPage`; alvos `min-h-12` (`48dp`) verificados nos controles interativos; zero ocorrências de `any`, `dangerouslySetInnerHTML`, `innerHTML`, `eval`, `@ts-ignore`, `localStorage`, `parseFloat` ou `Number(` em produção; 115/115 testes anteriores sem regressão. | **PASS** |

### 3. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em arquivos de teste do frontend)

1. **`frontend/src/features/transactions/hooks/useCategories.test.ts` (novo arquivo — +4 testes):**
   - Criada suíte unitária dedicada para `useCategories`: estado `idle` quando `enabled: false`, recuperação de erro via `reload()`, transição imediata para `loading` na troca de `type` com abort via `AbortController` e descarte de respostas tardias fora de ordem, e abort seguro no unmount.
2. **`frontend/src/features/transactions/model/transactionSchemas.test.ts` (+1 teste + ampliação de fronteiras, total 10):**
   - Adicionadas fronteiras `BigInt` (`9007199254740993,99`), mínimo `0,01`, zeros à esquerda, rejeição de `+10,00`, `R$ 0,00`, agrupamento inválido (`1.25,00`, `1,250.50`), notação científica (`1e5`), anos bissextos (`2024-02-29` vs `2026-02-29`), meses `00`/`13`, fronteira exata de `200` caracteres em `description` pós-trim, `categoryId` não-UUID e rejeição de float/moeda não-`BRL` em `transactionResponseSchema`.
3. **`frontend/src/features/transactions/api/categoriesApi.test.ts` (+1 teste, total 3):**
   - Adicionado teste de `listCategories()` sem parâmetro `type` (`/api/v1/categories`) verificando repasse de `AbortSignal`, `Authorization: Bearer` e `X-Requested-With: finora-web`.
4. **`frontend/src/features/transactions/api/transactionsApi.test.ts` (+1 teste + ampliação, total 2):**
   - Adicionada asserção de `credentials: "include"` e teste de repasse de `AbortSignal` + rejeição de resposta malformada via contrato Zod.
5. **`frontend/src/features/transactions/hooks/useTransactionDraft.test.ts` (+2 testes, total 6):**
   - Adicionados testes para fallback seguro quando `sessionStorage` contém JSON válido com schema inválido e preservação de `categoryId` ao chamar `setType` com o mesmo tipo já ativo.
6. **`frontend/src/features/transactions/hooks/useCreateTransaction.test.ts` (+2 testes, total 6):**
   - Adicionados testes para mapeamento retryable de `409`, `429` (com e sem `Retry-After`) e `500`, e comportamento distinto entre `resetError()` (preserva `Idempotency-Key`) e `resetIntent()` (descarta chave).
7. **`frontend/src/features/transactions/components/TransactionModal.test.tsx` (+4 testes, total 9):**
   - Adicionados testes para fechamento direto sem `DiscardDraftDialog` quando o formulário está limpo, recuperação de erro ao carregar categorias (`"Tentar novamente"` + `vitest-axe`), exibição inline de erros `422` do servidor preservando campos (`vitest-axe`), e acionamento do `"Cancelar"` dentro do alerta de erro retryable + verificação de alvos `>= 48dp` (`min-h-12`).
8. **`frontend/src/features/dashboard/components/DashboardPage.test.tsx` (+1 teste, total 9):**
   - Adicionado teste ponta a ponta de salvamento de receita (`INCOME`) validando anúncio `"Receita salva"` via `role="status"` e recarga do resumo mensal.

### 4. Checklist de Saída do `qa-engineer` (`T-12`)

- [x] Escrita restrita exclusivamente a arquivos de teste (`*.test.ts`/`*.test.tsx`) e `docs/QA-REPORT.md` (zero alterações em código de produção).
- [x] 100% do DoD da `T-12`, `CA-07`, `CA-08`, `CA-09` e ressalva `M-01` de `docs/REVIEW.md` cobertos por testes automatizados.
- [x] Suíte completa validada (`typecheck`, `lint`, `vitest` + `vitest-axe`, `vite build`) com **159 testes, 0 falhas e 0 ignorados**.
- [x] Histórico anterior de `docs/QA-REPORT.md` (`T-01`..`T-11`) preservado integralmente.

Status: APROVADO

---

## T-13 — Histórico de Movimentações (Filtros, Paginação, Edição e Exclusão Segura)

- **Data:** 2026-12-28
- **Requisitos:** `RF-04`, `RF-08`, `RF-09`, `RF-10`, `RNF-04`, `RNF-06`, `CA-09` (Modo: `Teste Pós-Implementação`)
- **Ressalva de `docs/REVIEW.md` validada em testes:** `M-01` (`useEditTransactionDraft` isolando rascunho de edição em `sessionStorage` sob `finora:transaction-draft:edit:<id>`, sem afetar `finora_transaction_draft_v1`, restaurando após remontagem, limpando ao reverter ao baseline/descartar/salvar `PATCH` e isolando trocas dinâmicas de `transactionId`).

### 1. Execução da Suíte de Testes e Qualidade

- **Restrição operacional (Windows):** Conforme instrução explícita do usuário, nenhum comando `npm`, `npx`, `tsc`, `eslint`, `vitest` ou `build` foi executado nesta sessão.
- **Comandos pendentes de execução no PowerShell externo do usuário:**
  ```powershell
  npm --prefix frontend run typecheck
  npm --prefix frontend run lint
  npm --prefix frontend test
  npm --prefix frontend run build
  ```
- **Varredura estática executada:** `Select-String` em `frontend/src/features/transactions/` (excluindo `*.test.*`) confirmou **0 ocorrências** de `any`, `dangerouslySetInnerHTML`, `innerHTML`, `eval(`, `@ts-ignore`, `localStorage`, `parseFloat` ou `Number(`.

### 2. Matriz de Validação do DoD (`T-13`), `SPEC.md` e `M-01`

| Critério do DoD / Requisito | Cobertura de Testes / Evidência | Resultado (Análise Estática + Cobertura de Testes) | Status |
| :--- | :--- | :--- | :--- |
| Listagem paginada ordenada por data/criação com os 4 estados (`loading` com `aria-busy="true"`, `empty`, `error` + `"Tentar novamente"`, `success`) (`RF-08`, `RNF-04`) | `transactionHistoryModel.test.ts` (6), `transactionsApi.test.ts` (7), `useTransactionsList.test.ts` (8), `TransactionsHistoryPage.test.tsx` (8) | Valida contrato paginado 0-based (`page`, `size`, `totalElements`, `totalPages`), agrupamento por `Hoje`/`Ontem` (virada de mês, ano bissexto e virada de ano)/`dd/MM/yyyy` preservando ordem da API, skeleton `aria-busy="true"`, empty state sem filtros e com filtros ativos, recuperação de erro via `"Tentar novamente"`, paginação `Anterior`/`Próxima` e recuo automático ao excluir último item de página `> 0`. | **COBERTO (aguardando execução)** |
| Filtros por período (`from`/`to`), categoria (`categoryId`), tipo (`EXPENSE`/`INCOME`) e busca local sem inventar parâmetros de API (`RF-04`, `RF-08`) | `transactionHistoryModel.test.ts` (6), `TransactionFilters.test.tsx` (4), `TransactionsHistoryPage.test.tsx` (8) | Valida `from > to` exibindo `DATE_RANGE_ERROR_MESSAGE` inline (`aria-invalid="true"`) sem disparar `GET`, filtro por tipo (`Todas`/`Receitas (+)`/`Despesas (-)`), filtro por categoria com reset para `page: 0`, estados `loading`/`error` de categorias com retry, busca local acento-insensível e limpeza completa via `"Limpar filtros"`. | **COBERTO (aguardando execução)** |
| Prevenção de race conditions e estados obsoletos em listagem, edição e exclusão (`RF-08`, `RF-09`, `RF-10`) | `useTransactionsList.test.ts` (8), `useUpdateTransaction.test.ts` (3), `useDeleteTransaction.test.ts` (3) | Valida cancelamento via `AbortController` na troca rápida de filtros, na transição `enabled: true -> false` e no unmount; descarte de respostas e erros tardios fora de ordem (`NetworkError` de requisição substituída); bloqueio de chamadas concorrentes duplicadas (`inFlightRef`) em `PATCH` e `DELETE`. | **COBERTO (aguardando execução)** |
| Edição via `PATCH /api/v1/transactions/{id}` preservando validações, `description: null` explícito e resolução de **`M-01`** (`RF-07`, `RF-09`, `RNF-06`) | `useTransactionDraft.test.ts` (10), `useUpdateTransaction.test.ts` (3), `TransactionModal.test.tsx` (13), `TransactionsHistoryPage.test.tsx` (8) | Valida isolamento de `sessionStorage` por `finora:transaction-draft:edit:<id>` sem interferir em `finora_transaction_draft_v1`, restauração pós-remontagem, troca dinâmica de `transactionId`, limpeza ao reverter/descartar/salvar, `setType` em edição (`Editar receita`), envio explícito de `description: null`, recuperação de `NetworkError` via `"Tentar novamente"`, erro `404`/`422` e anúncio `"Lançamento atualizado"`. | **COBERTO (aguardando execução)** |
| Exclusão segura via `DELETE /api/v1/transactions/{id}` exigindo diálogo `"Excluir lançamento?"`, feedback `"Lançamento excluído"` e tratamento de falhas (`RF-10`) | `DeleteConfirmDialog.test.tsx` (3), `useDeleteTransaction.test.ts` (3), `TransactionsHistoryPage.test.tsx` (8) | Valida `alertdialog` com foco inicial em `"Cancelar"`, bloqueio de backdrop e `Escape` durante exclusão (`isDeleting`), resumo formatado para despesa e receita sem descrição, manutenção do diálogo aberto com alerta inline em erro de `DELETE` (permitindo retry), anúncio `"Lançamento excluído"` e recarga da lista. | **COBERTO (aguardando execução)** |
| Acessibilidade WCAG 2.2 AA (`vitest-axe` 0 violações, sinais `+`/`-` + rótulos textuais, alvos `>= 48x48 dp`, zero `float`) (`RNF-04`, `RNF-06`, `CA-09`) | `DeleteConfirmDialog.test.tsx`, `TransactionFilters.test.tsx`, `TransactionModal.test.tsx`, `TransactionsHistoryPage.test.tsx`, `transactionHistoryModel.test.ts` | Valida `vitest-axe` em todos os estados (`success`, `empty`, `empty` filtrado, `error`, edição, exclusão com erro, filtros em `loading`/`error`/inválido); verifica alvos `min-h-12`/`min-w-12` (`>= 48dp`) em ações de linha, filtros e diálogos; confirma formatação decimal sem float acima de `Number.MAX_SAFE_INTEGER`. | **COBERTO (aguardando execução)** |

### 3. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em arquivos de teste do frontend)

1. **`frontend/src/features/transactions/model/transactionHistoryModel.test.ts` (ampliação de fronteiras):**
   - Adicionadas fronteiras de ano bissexto (`2024-02-29` -> `"Ontem"`), virada de ano (`2025-12-31` -> `"Ontem"`), fallback para datas malformadas, coleção vazia em `groupTransactionsByDate`, busca com espaços externos/acentos/sem correspondência, todos os campos de `hasActiveFilters` e formatação decimal acima de `Number.MAX_SAFE_INTEGER` (`9007199254740993.99` -> `9007199254740993,99`).
2. **`frontend/src/features/transactions/api/transactionsApi.test.ts` (+2 testes + ampliação, total 7):**
   - Adicionados testes para `listTransactions()` sem query params / objeto vazio com validação de headers (`Authorization`, `X-Requested-With`, `credentials: "include"`), repasse de `AbortSignal` em `DELETE`/`PATCH`, e rejeição de respostas paginadas e `PATCH` malformadas via contrato Zod.
3. **`frontend/src/features/transactions/hooks/useTransactionsList.test.ts` (+3 testes, total 8):**
   - Adicionados testes para descarte de `NetworkError` tardio fora de ordem de requisição substituída (race condition), transição `enabled: true -> false -> true` com abort imediato, e mapeamento de erros `422` vs `500` sem vazamento de detalhes internos.
4. **`frontend/src/features/transactions/hooks/useUpdateTransaction.test.ts` (+1 teste + ampliação, total 3):**
   - Adicionado teste cobrindo `400` com `detail` vazio, `429` sem `retryAfterSeconds`, `500` retryable, flags `isRetryable` e `resetError()`.
5. **`frontend/src/features/transactions/hooks/useDeleteTransaction.test.ts` (+1 teste, total 3):**
   - Adicionado teste cobrindo `429` sem `retryAfterSeconds`, `500` fallback e `resetError()`.
6. **`frontend/src/features/transactions/hooks/useTransactionDraft.test.ts` (+1 teste + ampliação em `useEditTransactionDraft` / `M-01`, total 10):**
   - Adicionado teste de `setType` em edição, troca dinâmica de `transactionId` via `rerender` garantindo isolamento total entre transações e fechamento (`null`), além de fallback para schema inválido em `sessionStorage`.
7. **`frontend/src/features/transactions/components/DeleteConfirmDialog.test.tsx` (+1 teste, total 3):**
   - Adicionado teste para receita sem descrição (`+ R$` + fallback de categoria), bloqueio de clique no backdrop, alvos `>= 48dp` (`min-h-12`), `vitest-axe` e desmontagem quando `open={false}`.
8. **`frontend/src/features/transactions/components/TransactionFilters.test.tsx` (+1 teste + ampliação, total 4):**
   - Adicionado `vitest-axe` no estado `categoriesStatus="error"` e novo teste cobrindo `categoriesStatus="loading"`, alvos `>= 48dp` (`min-h-12`) nos pills e select, e `vitest-axe`.
9. **`frontend/src/features/transactions/components/TransactionModal.test.tsx` (+2 testes de edição, total 13):**
   - Adicionados testes para fechamento imediato sem `DiscardDraftDialog` quando modal de edição está intocado, envio explícito de `description: null` ao limpar descrição no `PATCH`, alternância de tipo em edição (`Editar receita`), recuperação de `NetworkError` via `"Tentar novamente"`, erro `404` e `vitest-axe`.
10. **`frontend/src/features/transactions/components/TransactionsHistoryPage.test.tsx` (+2 testes, total 8):**
    - Adicionados testes para reset de `page: 0` ao filtrar por categoria, empty state filtrado com `"Limpar filtros"`, alvos `>= 48x48 dp` (`min-h-12 min-w-12`) nas ações de linha, fallback de título para transação sem descrição, falha de `DELETE` mantendo diálogo aberto com retry + `vitest-axe`, e criação de nova despesa a partir da tela de Movimentações.

### 4. Checklist de Saída do `qa-engineer` (`T-13`)

- [x] Escrita restrita exclusivamente a arquivos de teste (`*.test.ts`/`*.test.tsx`) e `docs/QA-REPORT.md` (zero alterações em código de produção).
- [x] 100% dos critérios do DoD da `T-13`, `SPEC.md` (`RF-04`, `RF-08`..`RF-10`, `RNF-04`, `RNF-06`, `CA-09`) e achado `M-01` de `docs/REVIEW.md` mapeados para testes automatizados.
- [ ] Execução da suíte completa no PowerShell do usuário (`typecheck`, `lint`, `vitest`, `build`) confirmando **0 falhas e 0 ignorados** para encerramento final.
- [x] Histórico anterior de `docs/QA-REPORT.md` (`T-01`..`T-12`) preservado integralmente.

Status: PENDENTE (aguardando execução da suíte no PowerShell pelo usuário)

---

## T-14 — Pipeline CI Enxuto (Build + Testes + SAST/Lint)

- **Data:** 2026-12-28
- **Requisitos:** `RNF-10`, `CA-10` (Modo: `Teste Pós-Implementação`)
- **Ressalvas de `docs/REVIEW.md` validadas:** `M-01` (scan de segredos incluindo `docs/` e `scripts/tests/`, excluindo apenas `package-lock.json`) e `M-02` (comentários TypeScript não provocam falsos positivos nas regras frontend, enquanto diretivas `@ts-ignore`/`@ts-nocheck` seguem bloqueadas).

### 1. Execução da Suíte de Guardrails e Validação Estática

- **Comandos executados nesta sessão:**
  1. `python -m unittest discover -s scripts/tests -v`
  2. `python scripts/ci_guardrails.py`
  3. Verificação estrutural/whitespace de `.github/workflows/ci.yml` (UTF-8, 0 tabs, 0 espaços à direita, 0 linhas com indentação ímpar) e existência de `frontend/package-lock.json` (`True`).
- **Saída real (`scripts/tests` + guardrails):**
  ```text
  test_backend_domain_purity_covers_all_forbidden_prefixes_and_ignores_infra (test_ci_guardrails.CiGuardrailsTest.test_backend_domain_purity_covers_all_forbidden_prefixes_and_ignores_infra) ... ok
  test_backend_pom_covers_missing_file_xml_comments_and_all_forbidden_tokens (test_ci_guardrails.CiGuardrailsTest.test_backend_pom_covers_missing_file_xml_comments_and_all_forbidden_tokens) ... ok
  test_blocks_forbidden_frontend_patterns (test_ci_guardrails.CiGuardrailsTest.test_blocks_forbidden_frontend_patterns) ... ok
  test_blocks_jpa_in_pom_but_allows_banned_dependencies_rule (test_ci_guardrails.CiGuardrailsTest.test_blocks_jpa_in_pom_but_allows_banned_dependencies_rule) ... ok
  test_blocks_leaked_secrets_and_sensitive_vite_vars (test_ci_guardrails.CiGuardrailsTest.test_blocks_leaked_secrets_and_sensitive_vite_vars) ... ok
  test_blocks_leaked_secrets_in_docs_and_scripts_tests (test_ci_guardrails.CiGuardrailsTest.test_blocks_leaked_secrets_in_docs_and_scripts_tests) ... ok
  test_blocks_spring_import_in_domain_package (test_ci_guardrails.CiGuardrailsTest.test_blocks_spring_import_in_domain_package) ... ok
  test_blocks_tracked_sensitive_files (test_ci_guardrails.CiGuardrailsTest.test_blocks_tracked_sensitive_files) ... ok
  test_clean_repository_passes_with_zero_violations (test_ci_guardrails.CiGuardrailsTest.test_clean_repository_passes_with_zero_violations) ... ok
  test_frontend_guardrails_covers_any_variants_block_directives_test_files_and_safe_names (test_ci_guardrails.CiGuardrailsTest.test_frontend_guardrails_covers_any_variants_block_directives_test_files_and_safe_names) ... ok
  test_ignores_forbidden_code_words_inside_ts_comments_while_blocking_directives (test_ci_guardrails.CiGuardrailsTest.test_ignores_forbidden_code_words_inside_ts_comments_while_blocking_directives) ... ok
  test_run_all_checks_aggregates_violations_across_all_categories (test_ci_guardrails.CiGuardrailsTest.test_run_all_checks_aggregates_violations_across_all_categories) ... ok
  test_secret_scan_covers_all_patterns_boundaries_lockfile_skip_and_binary_or_missing (test_ci_guardrails.CiGuardrailsTest.test_secret_scan_covers_all_patterns_boundaries_lockfile_skip_and_binary_or_missing) ... ok
  test_strip_ts_comments_preserves_strings_templates_and_escapes (test_ci_guardrails.CiGuardrailsTest.test_strip_ts_comments_preserves_strings_templates_and_escapes) ... ok
  test_tracked_sensitive_files_covers_empty_nested_extensions_and_case_boundaries (test_ci_guardrails.CiGuardrailsTest.test_tracked_sensitive_files_covers_empty_nested_extensions_and_case_boundaries) ... ok

  ----------------------------------------------------------------------
  Ran 15 tests in 0.108s

  OK
  CI guardrails PASSED (0 violations).
  ```
- **Restrição operacional (Windows):** Conforme instrução explícita do usuário, nenhum comando `npm`, `npx`, `tsc`, `eslint`, `vitest` ou `build` foi executado nesta sessão. Os comandos finais abaixo ficam pendentes para execução no PowerShell externo do usuário:
  ```powershell
  python -m unittest discover -s scripts/tests -v
  python scripts/ci_guardrails.py
  mvn -B -f backend/pom.xml verify
  npm --prefix frontend run typecheck
  npm --prefix frontend run lint
  npm --prefix frontend test
  npm --prefix frontend run build
  ```

### 2. Auditoria Manual de `.github/workflows/ci.yml` (Sintaxe, Indentação e Contrato)

- **Integridade de arquivo:** 89 linhas, UTF-8, **0 tabs (`\t`)**, **0 espaços à direita**, **0 linhas com indentação ímpar** (2 espaços consistentes em toda a hierarquia YAML).
- **Chaves de topo e segurança:** `name`, `on` (`push` em `main` e `"feat/**"` devidamente entre aspas por conter `*`; `pull_request` em `main`), `permissions: contents: read` (menor privilégio), `concurrency` com `cancel-in-progress: true`, e `timeout-minutes` definidos nos 3 jobs (`guardrails: 5`, `backend: 15`, `frontend: 10`).
- **Ações e versões:** `actions/checkout@v4`, `actions/setup-python@v5` (`"3.12"`), `actions/setup-java@v4` (`temurin`, `"21"`, `cache: maven`, `cache-dependency-path: backend/pom.xml`), `actions/setup-node@v4` (`"22"`, `cache: npm`, `cache-dependency-path: frontend/package-lock.json` — lockfile verificado presente).
- **Alinhamento de comandos:**
  - `guardrails`: `python3 -m unittest discover -s scripts/tests -v` e `python3 scripts/ci_guardrails.py`.
  - `backend`: `mvn -B -f backend/pom.xml verify` (aciona `maven-enforcer-plugin` + compilação Java 21 + Surefire com `*Test`/`*Tests`/`*IT` via Testcontainers).
  - `frontend` (`defaults.run.working-directory: frontend`): `npm ci`, `npm run typecheck` (`tsc --noEmit`), `npm run lint` (`eslint .`), `npm test` (`vitest run`) e `npm run build` (`tsc --noEmit && vite build`) — todos os 4 scripts confirmados em `frontend/package.json`.

### 3. Matriz de Validação do DoD (`T-14`), `SPEC.md` (`RNF-10`, `CA-10`) e `REVIEW.md`

| Critério do DoD / Requisito / Achado | Evidência / Cobertura de Testes | Resultado | Status |
| :--- | :--- | :--- | :--- |
| Workflow `.github/workflows/ci.yml` com jobs separados (`guardrails`, `backend`, `frontend`), sintaxe/indentação YAML válidas e menor privilégio (`T-14`) | Auditoria manual linha a linha + checagem de indentação/tabs + conferência de `backend/pom.xml` e `frontend/package.json`/`package-lock.json` | 89 linhas, indentação estritamente de 2 espaços, 0 tabs, comandos alinhados aos scripts do repositório. | **PASS** |
| Backend: `maven-enforcer-plugin` bloqueando JPA/Hibernate e exigindo Java 21 / Maven >= 3.9 + `JdbcClient` sem JPA (`RNF-10`, `CA-10`) | `backend/pom.xml` (`enforce-stack-and-environment`) + `test_blocks_jpa_in_pom_but_allows_banned_dependencies_rule`, `test_backend_pom_covers_missing_file_xml_comments_and_all_forbidden_tokens`, `test_backend_domain_purity_covers_all_forbidden_prefixes_and_ignores_infra` | Regras de `bannedDependencies` (`spring-boot-starter-data-jpa`, `org.hibernate*`, `jakarta.persistence`, `javax.persistence`) e pureza de `domain/` verificadas estaticamente e por testes; execução de `mvn -B -f backend/pom.xml verify` pendente no PowerShell do usuário. | **COBERTO (aguardando `mvn verify`)** |
| Frontend: `strict: true`, `noUncheckedIndexedAccess: true`, `noImplicitAny: true`, ESLint bloqueando `any`/`@ts-ignore`/`@ts-nocheck`/`eval`/`innerHTML`/`dangerouslySetInnerHTML`/`localStorage` (`RNF-10`, `CA-10`) | `frontend/tsconfig.json`, `frontend/eslint.config.js` + `test_blocks_forbidden_frontend_patterns`, `test_frontend_guardrails_covers_any_variants_block_directives_test_files_and_safe_names` | Configurações e regras de lint/guardrails confirmadas; execução de `typecheck`, `lint`, `test` e `build` pendente no PowerShell do usuário (restrição Windows). | **COBERTO (aguardando suíte frontend)** |
| **Achado `M-01` (`docs/REVIEW.md`):** Scan de segredos cobre `docs/` e `scripts/tests/`, excluindo apenas `package-lock.json` | `scripts/ci_guardrails.py` (`SKIP_SECRET_SCAN_BASENAMES = frozenset({"package-lock.json"})`) + `test_blocks_leaked_secrets_in_docs_and_scripts_tests` + `test_secret_scan_covers_all_patterns_boundaries_lockfile_skip_and_binary_or_missing` | Confirmado: vazamentos em `docs/` e `scripts/tests/` geram violações; `package-lock.json`, binários (`\x00`) e arquivos ausentes são ignorados com segurança; todos os padrões (`private-key`, `aws-access-key`, `github-token` `ghp_`/`github_pat_`, `google-api-key`, `slack-token`, `sensitive-vite-env`) e fronteiras de comprimento validados. | **PASS** |
| **Achado `M-02` (`docs/REVIEW.md`):** Comentários TypeScript não geram falsos positivos e diretivas `@ts-ignore`/`@ts-nocheck` seguem bloqueadas | `scripts/ci_guardrails.py` (`strip_ts_comments` + `FRONTEND_COMMENT_DIRECTIVES`) + `test_ignores_forbidden_code_words_inside_ts_comments_while_blocking_directives` + `test_strip_ts_comments_preserves_strings_templates_and_escapes` + `test_frontend_guardrails_covers_any_variants_block_directives_test_files_and_safe_names` | Confirmado: comentários `//` e `/* */` (inclusive multilinha) são removidos antes das regras de código preservando strings/templates/escapes, enquanto `// @ts-ignore`, `/* @ts-ignore */`, `// @ts-nocheck` e `/* @ts-nocheck */` permanecem bloqueados. | **PASS** |
| Execução dos guardrails no repositório real com 0 violações (`T-14`) | `python -m unittest discover -s scripts/tests -v` (`15/15`, 0 falhas, 0 ignorados) + `python scripts/ci_guardrails.py` (`0 violations`) | Aprovado em 0.108s com 0 violações no repositório atual. | **PASS** |

### 4. Melhorias Aplicadas pelo `qa-engineer` (Exclusivamente em `scripts/tests/test_ci_guardrails.py`)

Ampliação de **8 para 15 testes unitários** (+7 testes de fronteira e segurança, 0 alterações em código de produção):
1. `test_tracked_sensitive_files_covers_empty_nested_extensions_and_case_boundaries` — lista vazia, `token.json` raiz/aninhado, `subdir/.env*`, `.envrc` (permitido), `.key`/`.p12`/`.jks` e extensões maiúsculas (`.PEM`, `.KEY`).
2. `test_secret_scan_covers_all_patterns_boundaries_lockfile_skip_and_binary_or_missing` — cobertura de `github_pat_`, `AIza` (Google API key), `xoxb-` (Slack), cabeçalho PEM genérico de chave privada, variantes `VITE_*` sensíveis vs `VITE_API_BASE_URL`, fronteiras de tamanho (`AKIA` 15 chars, `ghp_` 35 chars), skip de `package-lock.json`, arquivo binário (`\x00`) e arquivo ausente.
3. `test_backend_pom_covers_missing_file_xml_comments_and_all_forbidden_tokens` — `pom.xml` ausente, tokens proibidos dentro de comentário XML `<!-- ... -->` (permitidos) e bloqueio explícito de `org.hibernate`, `jakarta.persistence` e `javax.persistence`.
4. `test_backend_domain_purity_covers_all_forbidden_prefixes_and_ignores_infra` — diretório `domain/` ausente, prefixos `jakarta.*`, `java.sql.*`, `javax.sql.*` com verificação de `path:linha`, e permissão em `infrastructure/`.
5. `test_frontend_guardrails_covers_any_variants_block_directives_test_files_and_safe_names` — diretório `frontend/src/` ausente, variantes `as any`, `<any>`, `el . innerHTML`, diretivas em bloco `/* @ts-ignore */`/`/* @ts-nocheck */`, identificadores seguros (`company`, `anything`, `many`, `outerHTML`) e regra diferenciada para arquivos de teste (`localStorage` permitido, mas `any` continua bloqueado).
6. `test_strip_ts_comments_preserves_strings_templates_and_escapes` — preservação de `//` e `/* */` dentro de strings com escape (`\'`) e template literals, com remoção limpa de comentários multilinha.
7. `test_run_all_checks_aggregates_violations_across_all_categories` — agregação simultânea de violações das 5 categorias em `run_all_checks`.

### 5. Checklist de Saída do `qa-engineer` (`T-14`)

- [x] Escrita restrita exclusivamente a `scripts/tests/test_ci_guardrails.py` e `docs/QA-REPORT.md` (zero alterações em código de produção).
- [x] Sintaxe, indentação e contrato de `.github/workflows/ci.yml` revisados manualmente sem defeitos.
- [x] Resolução dos achados `M-01` e `M-02` de `docs/REVIEW.md` confirmada por inspeção e testes automatizados.
- [x] Suíte de guardrails executada (`15/15` testes passando, `0` falhas, `0` ignorados; `scripts/ci_guardrails.py` com `0` violações).
- [ ] Execução final no PowerShell do usuário (`mvn -B -f backend/pom.xml verify` + `typecheck`, `lint`, `test`, `build` no frontend) confirmando código de saída `0` para fechamento definitivo de `CA-10`.
- [x] Histórico anterior de `docs/QA-REPORT.md` (`T-01`..`T-13`) preservado integralmente.

Status: PENDENTE (aguardando execução da validação final de backend e frontend no PowerShell pelo usuário)


---

## T-15 — Validação Ponta a Ponta (`CA-01` a `CA-10`), QA Report e Gate Final do MVP

- **Data:** 2026-12-28
- **Agente:** `qa-engineer` (validação ponta a ponta)
- **Requisitos:** `RF-01`..`RF-10`, `RNF-01`..`RNF-10`, `CA-01`..`CA-10` (Modo: `Teste Pós-Implementação`)
- **Escopo:** consolidação integral das suítes de backend, frontend e guardrails de CI, auditoria de cobertura de fronteiras/regressão para 100% dos critérios `CA-01` a `CA-10` e confirmação de zero testes pulados (`@Disabled`, `test.skip`, `it.skip`, `xit`, `*.only`).

### 1. Evidências Executadas Nesta Sessão

1. **Guardrails de CI e Segurança (`scripts/ci_guardrails.py` + `scripts/tests/`):**
   - `python -m unittest discover -s scripts/tests -v` → **15 testes, 0 falhas, 0 erros, 0 ignorados** (`0.417 s`, `OK`).
   - `python scripts/ci_guardrails.py` → **`CI guardrails PASSED (0 violations)`** (exit code `0`).
2. **Backend — Compilação, Maven Enforcer (`ADR-001` / Java 21) e Suíte Unitária (`*Test`):**
   - `mvn -B -f backend/pom.xml test-compile` → **`BUILD SUCCESS`** (`7.277 s`), com `maven-enforcer-plugin` validando `RequireJavaVersion` (Java 21), `RequireMavenVersion` (>= 3.9.0) e `BannedDependencies` (zero JPA/Hibernate).
   - `mvn -B -f backend/pom.xml test -Dtest=*Test` → **`Tests run: 310, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`, `39.565 s`).
3. **Auditorias Estáticas Automatizadas (Backend + Frontend):**
   - Testes pulados/focados (`@Disabled`, `Assumptions.assume`, `.skip(`, `.only(`, `xit`, `xdescribe`): **0 ocorrências** em todo o repositório.
   - Pureza de `backend/src/main/java/com/finora/domain/`: **0 imports** de `org.springframework.*`, `jakarta.*`, `java.sql.*`, `javax.sql.*` e **0 ocorrências** de `float`/`double`/`Float`/`Double`.
   - Frontend produção (`frontend/src/`, excluindo `*.test.*` e `src/test/`): **0 ocorrências** de `any`, `@ts-ignore`, `@ts-nocheck`, `dangerouslySetInnerHTML`, `innerHTML`, `localStorage`, `parseFloat(`, `eval(`, `console.*` ou cores hexadecimais hardcoded (`bg-[#...]`, `text-[#...]`, `border-[#...]`).
   - Inventário total de testes mapeados no repositório:
     - **Backend Unitários (`*Test.java`):** `310` testes executados e aprovados nesta sessão (`0` ignorados).
     - **Backend Integração PostgreSQL/Testcontainers (`*IT.java`):** `7` classes (`56` métodos `@Test`/`@ParameterizedTest`: `FlywayMigrationIT` 13, `JdbcAuthRepositoriesIT` 6, `AuthFlowIT` 7, `CategoryApiIT` 4, `DashboardApiIT` 7, `TransactionApiIT` 11, `TransactionHistoryCrudIT` 8).
     - **Frontend (`*.test.ts` / `*.test.tsx`, Vitest + Testing Library + `vitest-axe`):** `31` arquivos, `212` casos de teste (`0` ignorados).
     - **Guardrails CI (`scripts/tests/test_ci_guardrails.py`):** `15` testes executados e aprovados nesta sessão (`0` ignorados).

4. **Validação Completa Executada no PowerShell Externo (Ambiente Local — 2026-12-28):**
   Todos os 7 gates de CI/qualidade foram executados pelo usuário no PowerShell externo e **aprovados com 0 falhas e 0 testes ignorados**:
   - `python -m unittest discover -s scripts/tests -v` → **PASS (0 falhas)**
   - `python scripts/ci_guardrails.py` → **PASS (0 violações)**
   - `mvn -B -f backend/pom.xml verify` (incluindo `maven-enforcer-plugin`, unitários `*Test` e integração `*IT` com Testcontainers PostgreSQL 16) → **PASS (0 falhas)**
   - `npm --prefix frontend run typecheck` (`tsc --noEmit`) → **PASS (0 erros)**
   - `npm --prefix frontend run lint` (`eslint .`) → **PASS (0 erros)**
   - `npm --prefix frontend test` (`vitest run` + `vitest-axe`) → **PASS (0 falhas)**
   - `npm --prefix frontend run build` (`tsc --noEmit && vite build`) → **PASS (0 erros)**

### 2. Matriz Ponta a Ponta de Critérios de Aceite (`CA-01` a `CA-10`)

| Critério | Escopo (`docs/SPEC.md` §12) | Suítes de Teste / Evidência Consolidada | Status |
| :--- | :--- | :--- | :--- |
| **CA-01** | `Money` rejeita `0`, negativos e `> 2` casas decimais; `TransactionDate` rejeita datas futuras além da tolerância (`UTC+1d`); `DashboardSummary` calcula `balance = totalIncome - totalExpense` exato em `BigDecimal` (`HALF_EVEN`). | `MoneyTest` (29), `TransactionDateTest` (6), `DashboardSummaryTest` (5), `GetDashboardSummaryUseCaseTest`, `DashboardApiIT` (7), `currency.test.ts` (8), `transactionSchemas.test.ts` (10). | **PASS** |
| **CA-02** | `/register` persiste hash BCrypt (custo >= 12) e rejeita duplicidade com `409`; `/login` falha com `401` genérico (com equalização de tempo); `/refresh` rotaciona token opaco SHA-256, exige `X-Requested-With: finora-web` e revoga toda `family_id` em reuso. | `BcryptPasswordHasherTest` (6), `JwtTokenServiceTest` (16), `RegisterUserUseCaseTest` (11), `AuthenticateUserUseCaseTest` (5), `RefreshSessionUseCaseTest` (7), `LogoutUseCaseTest` (3), `AuthControllerTest`, `RateLimitFilterTest`, `JdbcAuthRepositoriesIT` (6), `AuthFlowIT` (7). | **PASS** |
| **CA-03** | Anti-IDOR / BOLA: Usuário B recebe `404` uniforme em `GET`/`PATCH`/`DELETE /api/v1/transactions/{idDoUsuarioA}`; `GET /transactions` e `GET /dashboard/summary` retornam exclusivamente dados do usuário autenticado (`SecurityContext`). | `GetTransactionUseCaseTest`, `UpdateTransactionUseCaseTest`, `DeleteTransactionUseCaseTest`, `ListTransactionsUseCaseTest`, `TransactionControllerTest`, `DashboardControllerTest`, `TransactionHistoryCrudIT` (8), `DashboardApiIT` (7). | **PASS** |
| **CA-04** | Idempotência em `POST /transactions`: replay com mesma `Idempotency-Key` e payload retorna `201` + `Idempotency-Replayed: true` com 1 linha no DB; payload divergente ou chave `IN_PROGRESS` retorna `409`; após erro `400`/`422`, retry com mesma chave e payload corrigido cria com `201`. | `IdempotencyKeyTest`, `IdempotencyRecordTest`, `JdbcIdempotencyRepositoryTest`, `CreateTransactionUseCaseTest`, `TransactionControllerTest`, `TransactionApiIT` (11 — inclui teste de rollback transacional com fencing token). | **PASS** |
| **CA-05** | Soft delete (`deleted_at IS NOT NULL`) em `DELETE /transactions/{id}`, ausência imediata em `GET /transactions` e `GET /dashboard/summary`, e `404` no segundo `DELETE`; filtros (`from`, `to`, `categoryId`, `type`) e paginação (`size <= 50`). | `DeleteTransactionUseCaseTest`, `ListTransactionsUseCaseTest`, `TransactionSearchCriteriaTest`, `TransactionPageTest`, `TransactionHistoryCrudIT` (8), `DashboardApiIT` (7), `TransactionsHistoryPage.test.tsx` (8). | **PASS** |
| **CA-06** | Migrations Flyway (`V1` e `V2`), constraints `CHECK`/`UNIQUE`/`FK` verificadas por nome exato (`PSQLException`), 8 índices compostos/parciais e repositórios `JdbcClient` contra PostgreSQL 16 real (Testcontainers). | `FlywayMigrationIT` (13), `JdbcAuthRepositoriesIT` (6), `AuthFlowIT` (7), `CategoryApiIT` (4), `TransactionApiIT` (11), `TransactionHistoryCrudIT` (8), `DashboardApiIT` (7) — aprovados via `mvn -B -f backend/pom.xml verify`. | **PASS** |
| **CA-07** | Fluxo de despesa (`EXPENSE` pré-selecionado + data de hoje `America/Sao_Paulo`), backdrop bloqueado, rascunho persistido em `sessionStorage` (com isolamento `finora_transaction_draft_v1` vs `finora:transaction-draft:edit:<id>`), descarte seguro `"Descartar o preenchimento?"` e limpeza no logout. | `useTransactionDraft.test.ts` (10), `DiscardDraftDialog.test.tsx` (2), `TransactionModal.test.tsx` (13), `DashboardPage.test.tsx` (9), `useAuth.test.tsx` (9) — aprovados via `npm --prefix frontend test`. | **PASS** |
| **CA-08** | Validação inline com mensagens exatas da §8.7 preservando demais campos; botão `"Salvando..."` desabilitado contra duplo submit; recuperação de erro mantendo dados e reutilizando `Idempotency-Key` no retry (gerando nova chave se payload for editado). | `transactionSchemas.test.ts` (10), `useCreateTransaction.test.ts` (6), `transactionsApi.test.ts` (7), `TransactionModal.test.tsx` (13) — aprovados via `npm --prefix frontend test`. | **PASS** |
| **CA-09** | WCAG 2.2 AA: `vitest-axe` zero violações nos fluxos principais; diferenciação de receitas/despesas por rótulo textual + sinal (`+`/`-`) + ícone (SC 1.4.1); alvos `>= 48x48 dp` (`min-h-12`/`min-w-12`); foco visível (`:focus-visible`); `aria-live` / `aria-invalid` / `aria-describedby`; tokens 100% alinhados a `docs/DESIGN.md` v2.0.0. | `BaseComponents.test.tsx` (9), `App.test.tsx` (4), `LoginPage.test.tsx` (8), `RegisterPage.test.tsx` (6), `DashboardPage.test.tsx` (9), `CategorySummaryList.test.tsx` (3), `TransactionModal.test.tsx` (13), `DiscardDraftDialog.test.tsx` (2), `TransactionsHistoryPage.test.tsx` (8), `TransactionFilters.test.tsx` (4), `DeleteConfirmDialog.test.tsx` (3) — aprovados via `npm --prefix frontend test` + auditoria estática de `tokens.css` e `.tsx`. | **PASS** |
| **CA-10** | Build e qualidade: `maven-enforcer-plugin` + `mvn verify` (backend), `tsc --noEmit` + `eslint` + `vitest` + `vite build` (frontend), `scripts/ci_guardrails.py` e `.github/workflows/ci.yml` com zero erros e zero `any`. | `.github/workflows/ci.yml`, `backend/pom.xml`, `frontend/eslint.config.js`, `frontend/tsconfig.json`, `scripts/ci_guardrails.py` (**PASS**), `scripts/tests/test_ci_guardrails.py` (**15/15 PASS**), `mvn -B -f backend/pom.xml verify` (**PASS**), `typecheck` / `lint` / `test` / `build` no frontend (**PASS**). | **PASS** |

### 3. Checklist Final de Saída do `qa-engineer` (`T-15`)

- [x] Zero alterações em código de produção durante a auditoria de `T-15`.
- [x] 100% dos requisitos `RF-01`..`RF-10`, `RNF-01`..`RNF-10` e critérios `CA-01`..`CA-10` rastreados e validados por testes automatizados.
- [x] Zero testes ignorados (`@Disabled` / `.skip` / `xit`) ou focados (`.only`) em todo o repositório.
- [x] Guardrails (`python -m unittest discover -s scripts/tests -v` e `python scripts/ci_guardrails.py`) aprovados com `0` falhas e `0` violações.
- [x] Suítes completas executadas no PowerShell externo com `0` falhas: `mvn -B -f backend/pom.xml verify` (incluindo `*IT` com Testcontainers PostgreSQL) e frontend (`typecheck`, `lint`, `test`, `build`).

Status: APROVADO
