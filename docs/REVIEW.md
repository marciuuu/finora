# REVIEW — Tarefa `T-01` (Bootstrap Spring + Health + Logs)

- **Revisor:** `code-reviewer` (somente leitura no código; escrita apenas neste arquivo)
- **Referências:** `docs/SPEC.md` (RNF-09, RNF-10), `docs/TASKS.md` (T-01), `standards/01, 04, 05`, `standards/stacks/stack-backend.md`
- **Escopo auditado:** `backend/pom.xml`, `FinoraApplication`, `infrastructure/security/SecurityConfig`, `infrastructure/web/{CorrelationIdFilter, GlobalExceptionHandler, ProblemDetailFactory, FieldErrorDetail}`, `application.yml`, `logback-spring.xml`, `application-test.yml`, `FinoraApplicationBootstrapTest`, `docker-compose.yml`, `.env.example`
- **Evidência executada:** `mvn -o test` → `FinoraApplicationBootstrapTest`: **8 testes, 0 falhas, 0 erros**. A inspeção de `dependency:tree` não foi possível offline (plugin não disponível em cache); a ausência de JPA foi verificada por `pom.xml` e pelo teste em runtime (ver abaixo).

---

## Veredito: ✅ `APROVADO` (com ressalvas Médias a tratar antes/durante T-02 e T-03)

Nenhum achado `Crítico`. Os itens `Médio` não bloqueiam T-01, mas **M-01 deve ser resolvido no início de T-02** para não quebrar o Testcontainers.

---

## Checklist de foco

| Ponto solicitado | Resultado | Evidência |
| :--- | :--- | :--- |
| Ausência de Spring Data JPA/Hibernate | ✅ OK | `pom.xml` declara só `starter-jdbc`, flyway, postgresql, testcontainers; nenhum desses puxa `jakarta.persistence`/Hibernate. O teste `contextLoadsWithoutJpaOrHibernateOnClasspath` valida em runtime (classpath de teste, incluindo transitivas) e passou. |
| Sanitização/limite do `X-Correlation-Id` | ✅ OK | Allow-list `^[a-zA-Z0-9._-]{1,64}$` com `matcher().matches()` (CR/LF, espaços, aspas e Unicode rejeitados); valor inválido ou ausente → UUID gerado. MDC limpo em `finally`. Apenas o valor sanitizado é ecoado no header, no `ProblemDetail` e nos logs. |
| `SecurityConfig` | ✅ OK | `STATELESS`, CSRF/form/basic desativados, `permitAll` somente em `/actuator/health` e `/actuator/health/**`, `anyRequest().authenticated()`. 401/403 via `ProblemDetail` com texto genérico, sem `exception.getMessage()`. Rota inexistente sem token retorna 401 (sem enumeração de rotas). `management.endpoints.web.exposure.include: health` e `show-details/components: never`. |
| `docker-compose.yml` / `.env.example` | ⚠️ OK com ressalva | Sem segredos de produção; `.env.example` usa placeholder `change_me_local_only`; `.env` ignorado pelo `.gitignore`. Ressalvas em M-03 e S-02. |
| Isolamento do `application-test.yml` | ⚠️ Ressalva | Ver M-01. |

Pontos extras verificados: `server.error.*` sem stack/mensagem/exceção; `LogstashEncoder` inclui apenas a chave MDC `correlationId` (sem vazamento de MDC arbitrário); `credentials.json`, `token.json`, `.gtasks-sync.json` estão no `.gitignore` e não rastreados (`git ls-files` vazio).

---

## 🔴 Crítico

Nenhum.

## 🟠 Médio

### M-01 — [RESOLVIDO] `application-test.yml` desliga DataSource/Flyway para todo o perfil `test` e pode quebrar o Testcontainers da T-02
- **Local:** `backend/src/test/resources/application-test.yml`
- **Problema:** o perfil `test` exclui `DataSourceAutoConfiguration`, `JdbcClient/JdbcTemplate`, transaction manager e `FlywayAutoConfiguration`. Qualquer teste da T-02 que use `@ActiveProfiles("test")` (convenção natural) ou herde essa config terá DataSource/Flyway inexistentes, e `@ServiceConnection`/`@DynamicPropertySource` não terão efeito. A exclusão não é "isolada": está num arquivo compartilhado de `src/test/resources`.
- **Recomendação:** mover essa configuração para o teste que precisa dela (`@SpringBootTest(properties = "spring.autoconfigure.exclude=...")` em `FinoraApplicationBootstrapTest`) ou renomear o perfil para algo explícito (`web-only`), e deixar `test` livre para a T-02. Documentar no teste de integração da T-02 que ele não deve ativar o perfil de web-only.
- **Nota:** `application.yml` já exclui `UserDetailsServiceAutoConfiguration` e o `application-test.yml` redeclara a lista (lista de propriedades é substituída, não mesclada), portanto a duplicação é correta, mas frágil.

### M-02 — [RESOLVIDO] Handler `@ExceptionHandler(Exception.class)` com `HIGHEST_PRECEDENCE` mascara erros HTTP/segurança como 500
- **Local:** `GlobalExceptionHandler.java` (handler `handleUnexpected`)
- **Problema:** exceções que deveriam gerar 4xx e não estão mapeadas caem no catch-all e viram **500**: `HttpMediaTypeNotSupportedException` (deveria ser 415), `HttpMediaTypeNotAcceptableException` (406), `MissingServletRequestPartException`, etc. Pior para a T-03: `AccessDeniedException`/`AuthenticationException` lançadas em camada de método (`@PreAuthorize`) ou fora do filter chain seriam convertidas em 500 em vez de 403/401, quebrando o contrato anti-IDOR/auth.
- **Recomendação:** mapear 415/406 explicitamente (ou estender `ResponseEntityExceptionHandler`) e re-lançar `AccessDeniedException`/`AuthenticationException` (ou tratá-las como 403/401) antes do catch-all. Adicionar teste para `Content-Type` inválido → 415.

### M-03 — [RESOLVIDO] Credenciais de banco "fail-open" com fallback fixo em `application.yml` e `docker-compose.yml`, inconsistentes com `.env.example`
- **Local:** `application.yml` (`password: ${SPRING_DATASOURCE_PASSWORD:finora_local_dev}`), `docker-compose.yml` (`${POSTGRES_PASSWORD:-finora_local_dev}`), `.env.example` (`change_me_local_only`)
- **Problema:** se a variável não for definida em produção, a aplicação sobe silenciosamente com senha conhecida/versionada. A TASKS exige "sem senhas hardcoded de produção". Os valores default divergem do `.env.example` (confuso: quem copiar `.env.example` obtém senha diferente do default).
- **Recomendação:** remover o default de senha em `application.yml` (variável obrigatória; usar perfil `dev` para fallback local) e, no compose, usar `${POSTGRES_PASSWORD:?defina POSTGRES_PASSWORD no .env}`. Alinhar o valor do `.env.example` ao fluxo documentado. Documentar no README/`.env.example` que o valor é apenas para desenvolvimento.

## 🟡 Sugestão

- **S-01 — Testes de borda do `X-Correlation-Id`:** hoje só testa valor válido, ausente e `"bad value with spaces/../../"`. Adicionar casos: 64 vs 65 caracteres, `%0d%0a`/CRLF, aspas/JSON, string vazia e múltiplos headers.
- **S-02 — [RESOLVIDO] Postgres exposto em todas as interfaces:** `ports: "${POSTGRES_PORT:-5432}:5432"`. Preferir `127.0.0.1:${POSTGRES_PORT:-5432}:5432` para evitar exposição em rede local. Considerar fixar a imagem por digest/patch (`postgres:16.x-alpine`).
- **S-03 — Sem teste de 403:** o `accessDeniedHandler` está implementado mas não coberto. Adicionar teste (ex.: `@WithMockUser` em rota com `hasRole`) quando houver rota protegida (T-03).
- **S-04 — `ConstraintViolationException`:** `propertyPath` pode expor nomes de método/argumento (`validate.arg0`) em `errors[].field`. Normalizar para o nome do parâmetro/campo público.
- **S-05 — Logs de exceção não tratada:** `LOGGER.error(..., ex)` grava a stack completa em JSON. Correto para o servidor, mas exceções de driver SQL podem conter valores de parâmetros/PII. Avaliar sanitizar/limitar na T-02 (quando houver acesso a dados) e garantir mascaramento de `email`/`Authorization` conforme SPEC (STRIDE — Information Disclosure).
- **S-06 — Correlação duplicada:** `ProblemDetailFactory.resolveCorrelationId` gera UUID de fallback próprio; centralizar a geração/validação em um único componente para evitar divergência de regras.
- **S-07 — Dependências:** `logstash-logback-encoder` e Spring Boot 3.4.3 fixos; incluir verificação periódica de CVEs (ex.: `dependency-check`/Dependabot) no pipeline (T-posterior de CI).
- **S-08 — Cobertura do `/actuator/health` em produção:** o teste valida ausência de `components/details`, mas o perfil `test` exclui DataSource; quando o DB estiver ativo (T-02), validar que o health com DB continua sem detalhes.

---

## Conformidade com `docs/TASKS.md` (T-01) e DoD

| Item de escopo/DoD | Status |
| :--- | :--- |
| Maven Java 21 + Spring Boot 3 enxuto, sem JPA/Hibernate | ✅ |
| `docker-compose.yml` PostgreSQL 16 com variáveis configuráveis | ✅ (ver M-03/S-02) |
| `application.yml` (datasource, Flyway, health sem detalhes, logs JSON sem PII) | ✅ |
| `CorrelationIdFilter` (lê/gera, MDC, eco no header) | ✅ |
| `GlobalExceptionHandler` só `ProblemDetail`, sem stack/SQL | ✅ (ver M-02) |
| `mvn test` passa; health → `200 {"status":"UP"}`; eco de correlation id; `application/problem+json` em rota inexistente/inválida | ✅ (8/8 testes) |
| Sem scope creep (`Won't Have`) | ✅ |

## Ações exigidas antes de seguir

1. **T-02 (início):** resolver **M-01** (isolar exclusões do perfil `test`).
2. **T-03 (antes de métodos protegidos):** resolver **M-02**.
3. **Antes de qualquer deploy:** resolver **M-03**.

---

## Reavaliação dos ajustes (2026-12-24)

Reavaliados apenas M-01, M-02, M-03 e o bind `127.0.0.1` (S-02). Evidência: leitura dos arquivos alterados e `mvn -o test` → **10 testes, 0 falhas, 0 erros** (`FinoraApplicationBootstrapTest`).

| Item | Status | Evidência |
| :--- | :--- | :--- |
| **M-01** | ✅ RESOLVIDO | `application-test.yml` removido; exclusões de DataSource/JDBC/Flyway movidas para o perfil dedicado `bootstrap-test` (`application-bootstrap-test.yml`), usado só por `FinoraApplicationBootstrapTest` (`@ActiveProfiles("bootstrap-test")`). O perfil `test` fica livre para o Testcontainers da T-02. A exclusão de `UserDetailsServiceAutoConfiguration` permanece em `application.yml`. |
| **M-02** | ✅ RESOLVIDO | `GlobalExceptionHandler` agora estende `ResponseEntityExceptionHandler`; `AccessDeniedException`/`AuthenticationException` são relançadas (handler dedicado) antes do catch-all; `ErrorResponse` (ex.: 415/406) mantém o status HTTP correto em `ProblemDetail` sem vazar detalhes. Novos testes: `unsupportedMediaTypeReturns415ProblemDetail` e `accessDeniedReturns403ProblemDetail`. |
| **M-03** | ✅ RESOLVIDO | `application.yml`: `password: ${SPRING_DATASOURCE_PASSWORD}` sem fallback. `docker-compose.yml`: `POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:?POSTGRES_PASSWORD is required}` (falha explícita). `.env.example` com placeholder único `change_me_local_only`, coerente entre as variáveis. |
| **S-02 (bind)** | ✅ RESOLVIDO | `ports: "127.0.0.1:${POSTGRES_PORT:-5432}:5432"`. (A sugestão de fixar a imagem por patch/digest permanece opcional.) |

**Observação residual (Sugestão, não bloqueante):** o `mvn test` agora exige que o contexto não dependa de `SPRING_DATASOURCE_PASSWORD`; isso só funciona por causa do perfil `bootstrap-test` (DataSource excluído). Na T-02, o Testcontainers deve fornecer a senha via `@ServiceConnection`/`@DynamicPropertySource`.

**Veredito final mantido: ✅ `APROVADO`.**


---

---

# REVIEW — Tarefa `T-02` (Migrations Flyway `V1`/`V2` + Teste de Integração Testcontainers)

- **Revisor:** `code-reviewer` (somente leitura no código; escrita apenas neste arquivo)
- **Referências:** `docs/SPEC.md` (§7.1–7.2), `docs/TASKS.md` (T-02), `standards/01, 04, 05`, `standards/stacks/stack-backend.md`
- **Escopo auditado:** `backend/src/main/resources/db/migration/V1__init_schema.sql`, `V2__seed_system_categories.sql`, `backend/src/test/java/com/finora/infrastructure/persistence/FlywayMigrationIT.java`, `backend/src/test/resources/docker-java.properties`, alteração em `backend/pom.xml` (`<includes>` do Surefire)
- **Evidência:** análise estática completa contra a SPEC. **Não foi possível executar `mvn test`/IT neste ambiente** (binário `docker` ausente no PATH); a aprovação do DoD ("100% verde") deve ser confirmada pelo `developer`/CI com Docker disponível. Encoding do `V2` verificado: UTF-8 sem BOM, acentos íntegros (Flyway lê UTF-8 por padrão).

---

## Veredito: ✅ `APROVADO` (com ressalvas Médias)

Nenhum achado `Crítico`. O schema e o seed são fiéis à SPEC §7.2; as ressalvas Médias afetam a robustez dos testes e a portabilidade para CI (T-14) e não bloqueiam T-02.

---

## Checklist de foco

| Ponto solicitado | Resultado | Evidência |
| :--- | :--- | :--- |
| Fidelidade `V1` (tabelas/colunas/tipos) | ✅ OK | 5 tabelas com PK `UUID`, `created_at`/`updated_at` `TIMESTAMPTZ NOT NULL DEFAULT now()`; tamanhos de `VARCHAR`/`CHAR(64)`/`CHAR(3)` idênticos ao DER §7.1; `transactions.amount NUMERIC(19,4)`, `deleted_at TIMESTAMPTZ NULL`; `response_body JSONB`, `response_status SMALLINT`. Sem colunas derivadas (3FN preservada; saldo calculado por agregação). |
| Políticas `ON DELETE` (6) | ✅ OK | `refresh_tokens.user_id` CASCADE; `replaced_by_token_id` SET NULL; `categories.user_id` CASCADE; `transactions.user_id` CASCADE; `transactions.category_id` RESTRICT; `idempotency_keys.user_id` CASCADE. |
| `CHECK`/`UNIQUE` | ✅ OK | `uq_users_email`, `uq_refresh_tokens_token_hash`, `uq_idempotency_user_key`, checks de `type`/`status`/`amount > 0`/`currency = 'BRL'`/`chk_categories_system_owner` exatamente como a SPEC. |
| 8 índices | ✅ OK | `idx_refresh_tokens_family`, `idx_refresh_tokens_user_active` (parcial `revoked_at IS NULL`), 3× `idx_tx_*` (parciais `deleted_at IS NULL`, `DESC` corretos), `idx_idempotency_expires_at`, `uq_categories_system_slug` (parcial `user_id IS NULL`), `uq_categories_user_slug` (parcial `user_id IS NOT NULL`). |
| Seed `V2` — determinismo | ✅ OK | UUIDs fixos `10000000-0000-4000-8000-00000000000N`; 8 linhas com `name/slug/type/icon_key` idênticos à SPEC; `user_id NULL`, `is_system TRUE` (satisfaz `chk_categories_system_owner`). |
| Seed `V2` — `ON CONFLICT` | ✅ OK (ver S-01) | `ON CONFLICT DO NOTHING` **sem alvo** cobre qualquer violação de unicidade, incluindo PK e o índice único **parcial** `uq_categories_system_slug`. Funciona; a ressalva é de estratégia (S-01). Importante: um alvo `(slug)` sem predicado **não** casaria com o índice parcial — se for especificar alvo, deve ser `ON CONFLICT (slug) WHERE user_id IS NULL` ou `(id)`. |
| `FlywayMigrationIT` — apenas `JdbcClient` | ✅ OK | Nenhum `JdbcTemplate`/EntityManager/JPA; SQL 100% parametrizado nomeado; `countRowsForUser` usa `switch` com allow-list (sem concatenação de identificador). |
| `FlywayMigrationIT` — isolamento | ✅ OK (ver S-05) | Sem `@ActiveProfiles` (não herda o perfil `test` que desliga DataSource — M-01 da T-01 respeitado); `@AfterEach` remove `users` (CASCADE limpa tokens/tx/idempotência/categorias custom) e preserva o seed; e-mails únicos por teste. |
| `docker-java.properties` / `<includes>` p/ CI | ⚠️ Ressalva | Ver M-01 e S-04. |

---

## 🔴 Crítico

Nenhum.

## 🟠 Médio

### M-01 — `api.version=1.44` fixo é um *workaround* global que mascara a causa e pode quebrar a CI (T-14)
- **Local:** `backend/src/test/resources/docker-java.properties`
- **Problema:** o pin força toda execução de teste a falar API 1.44. Em `ubuntu-latest` do GitHub Actions (Docker 28.x, API ≥ 1.49, mínimo 1.24) funciona, mas: (a) falha em engines com API máxima < 1.44 (Docker < 25, runners self-hosted/WSL antigos); (b) o motivo real é a incompatibilidade do Testcontainers 1.20.x (gerenciado pelo Boot 3.4.3) com Docker Engine 29+ (que eleva a API mínima); o pin esconde isso em vez de corrigi-lo; (c) quando a CI for atualizada, o arquivo pode ficar defasado sem sinalização.
- **Recomendação:** preferir atualizar o Testcontainers (`<testcontainers.version>` ≥ 1.21.x, que corrige a negociação de versão com Docker 29, ou 2.x) e remover o arquivo; se mantido, documentar no `README`/T-14 e registrar uma tarefa para removê-lo. Alternativa sem alterar código: `DOCKER_API_VERSION` via env no workflow, mantendo o repo livre do pin.

### M-02 — Asserções genéricas (`DataIntegrityViolationException`) permitem falso-positivo de constraint
- **Local:** `FlywayMigrationIT` (todos os `assertThatThrownBy`)
- **Problema:** FK, NOT NULL, tipo/tamanho ou qualquer `CHECK`/`UNIQUE` produzem a mesma exceção. Ex.: se `chk_transactions_currency` fosse removida, o caso `"USD"` ainda poderia falhar por outro motivo (ex.: futura coluna NOT NULL) e o teste continuaria verde. O DoD pede "rejeição de violações de `CHECK`/`UNIQUE`" — a cobertura real fica não comprovada.
- **Recomendação:** assertar o nome da constraint, p.ex. `.hasMessageContaining("chk_transactions_currency")` ou extrair `PSQLException.getServerErrorMessage().getConstraint()` e comparar (`uq_users_email`, `chk_categories_type`, `chk_categories_system_owner` ×2, `uq_categories_system_slug`, `uq_categories_user_slug`, `chk_transactions_*`, `uq_idempotency_user_key`, `chk_idempotency_status`, `uq_refresh_tokens_token_hash`). Um helper `assertConstraintViolation(Runnable, String constraintName)` resolve em um ponto.

### M-03 — Teste de índices valida só o **nome**, não a definição (parcial/ordem/DESC)
- **Local:** `expectedCompositeAndPartialIndexesExist`
- **Problema:** um índice com o mesmo nome, mas sem o predicado parcial ou com colunas trocadas passaria. Os predicados (`deleted_at IS NULL`, `revoked_at IS NULL`, `user_id IS [NOT] NULL`) são o que sustenta anti-IDOR/performance e a unicidade de slug de sistema.
- **Recomendação:** consultar `pg_indexes.indexdef` e assertar fragmentos (`WHERE (deleted_at IS NULL)`, `(user_id, occurred_at DESC, created_at DESC)`, `UNIQUE`...). O comportamento de `uq_categories_*` já é coberto indiretamente pelos testes de duplicidade; os 5 índices não-únicos não são.

## 🟡 Sugestão

- **S-01 — Estratégia de `ON CONFLICT`:** `DO NOTHING` sem alvo engole *qualquer* conflito, inclusive um `slug` igual com `id` diferente (deriva silenciosa se alguém já tiver criado o slug de sistema manualmente). Considerar `ON CONFLICT (id) DO NOTHING` para que conflito de slug com id distinto falhe alto. A SPEC/TASKS pedem apenas `ON CONFLICT DO NOTHING`, então a forma atual é conforme; a mudança exigiria atualizar a SPEC.
- **S-02 — E-mail em lowercase só por convenção:** SPEC diz "sempre salvo em lowercase", mas o banco não impõe. Considerar `CONSTRAINT chk_users_email_lowercase CHECK (email = lower(email))` (defesa em profundidade para T-03/T-04) — exigiria atualizar a SPEC.
- **S-03 — Índices de FK ausentes:** `refresh_tokens.replaced_by_token_id` (varredura sequencial no `SET NULL`) e `transactions.category_id` isolado (checagem do `RESTRICT` ao excluir categoria; os índices compostos começam por `user_id`). Irrelevante no volume MVP; registrar como dívida.
- **S-04 — `<includes>` do Surefire:** a lista explícita substitui os padrões default e **remove** `**/Test*.java` e `**/*TestCase.java`. Adicionar `**/Test*.java` ou remover os dois `include`s redundantes (`*Test`, `*Tests`) mantendo só o que acrescenta (`**/*IT.java`). Para a T-14: `*IT` rodando no `test` (Surefire) satisfaz o DoD ("`mvn test` sobe PostgreSQL"), mas o runner precisa de Docker; o ideal é separar via Failsafe/`verify` quando a suíte crescer, mantendo unitários rápidos.
- **S-05 — Escalabilidade do teste:** cada futura IT (T-03+) criaria um contêiner novo. Extrair uma base abstrata/`@TestConfiguration` com contêiner singleton (`@ServiceConnection`) e mover o `@DynamicPropertySource` da senha para lá. Além disso, `containsExactly` no seed é frágil quando migrações futuras adicionarem categorias de sistema; filtrar pelos 8 IDs fixos.
- **S-06 — Lacunas de cobertura:** `ON DELETE CASCADE` de `categories.user_id`; mesma `idempotency_key` para usuários distintos (deve ser permitida); `chk_categories_type` já coberto, mas `idempotency_keys.response_*` nulos/JSONB não exercitados; idempotência do `V2` (reexecutar o INSERT e verificar `count = 8`) não é testada diretamente — apenas o resultado final.
- **S-07 — `updated_at`:** sem *trigger*, o valor depende de cada `UPDATE` do repositório (T-03+). Documentar o contrato na T-03.

---

## Conclusão

`V1` e `V2` estão **fiéis à SPEC §7.2** (6 `ON DELETE`, todos os `CHECK`/`UNIQUE`, 8 índices, `NUMERIC(19,4)`, `deleted_at`) e o seed é determinístico e idempotente. A IT usa exclusivamente `JdbcClient` e cobre as principais constraints, mas com asserções pouco específicas (M-02/M-03). Tratar M-01 antes da T-14. **Confirmar execução verde com Docker** (não executável aqui).


---

# REVIEW — Tarefa `T-03` (Domínio Auth + Persistência JDBC + JWT + Security)

**Revisor:** `code-reviewer` · **Data:** 2026-12-24 · **Branch:** `feat/t03-dominio-de-auth-persistencia-jdbc` (alterações ainda não commitadas)
**Escopo auditado:** `domain/auth/*`, `infrastructure/persistence/Jdbc{User,RefreshToken}Repository`, `infrastructure/security/*` (`SecurityConfig`, `JwtTokenService`, `JwtAuthenticationFilter`, `JwtProperties`, `CorsProperties`, `BcryptPasswordHasher`), `application.yml` e testes associados.
**Evidência de testes:** `mvn test` executado localmente (Testcontainers) — 0 falhas/erros: `EmailTest` 17, `RefreshTokenTest` 9, `UserTest` 8, `DomainAuthPurityTest` 1, `BcryptPasswordHasherTest` 6, `JwtTokenServiceTest` 10, `JwtAuthenticationFilterTest` 2, `SecurityConfigTest` 4, `JdbcAuthRepositoriesIT` 3, `FlywayMigrationIT` 12, `FinoraApplicationBootstrapTest` 13.

## Veredito: ✅ `APROVADO` (0 Crítico, 0 Médio pendente — ver Reavaliação abaixo)

## Conformidade com `docs/TASKS.md` (T-03) e DoD

| Item do DoD | Status | Observação |
| :--- | :--- | :--- |
| `domain/auth/` sem Spring/Jakarta/SQL | ✅ | Apenas `java.*`; protegido por `DomainAuthPurityTest`. |
| `Email` normaliza lowercase | ✅ | `trim` + `toLowerCase(Locale.ROOT)` + regex + limite 255. |
| BCrypt custo ≥ 12 | ✅ | `BcryptPasswordHasher` rejeita strength < 12 (testado). |
| JWT valida assinatura/alg (rejeita `none`), `exp`, `iss`, `aud`, TTL ≤ 15 min | ✅ | Allowlist `HS256`, `MessageDigest.isEqual` (tempo constante), TTL ≤ 900 s validado em `JwtProperties`, segredo ≥ 32 bytes. |
| `SessionCreationPolicy.STATELESS` | ✅ | Coberto em `SecurityConfigTest`. |
| SQL parametrizado / zero JPA | ✅ | `JdbcClient` com parâmetros nomeados; sem concatenação de input. |
| Segredo sem fallback (fail-closed) | ✅ | `${FINORA_JWT_SECRET}` sem default; CORS rejeita `*`. |
| Testes unitários TDD + Testcontainers 100% | ✅ | Ver evidência acima. |
| Operacional (app sobe via compose/`.env.example`) | ✅ | M-01 resolvido na reavaliação. |

## 🔴 Crítico

Nenhum.

## 🟠 Médio

- **[Médio] ✅ RESOLVIDO** `.env.example` / `docker-compose.yml` — **Regra violada:** `stack-backend` (config via ambiente) / `05-review-and-security` §Credenciais; consistência já exigida em T-01/M-03
  - **Problema:** `application.yml` passou a exigir `FINORA_JWT_SECRET` (sem default), mas a variável (e `FINORA_JWT_ISSUER/AUDIENCE/ACCESS_TTL_SECONDS/CORS_ALLOWED_ORIGIN`) não consta em `.env.example` nem é repassada pelo `docker-compose.yml`.
  - **Impacto:** a aplicação não sobe pelo fluxo documentado (falha de binding); desenvolvedores tendem a improvisar um segredo fraco/commitado.
  - **Correção:** documentar as variáveis em `.env.example` (placeholder explícito, ex.: `FINORA_JWT_SECRET=change-me-min-32-bytes`, com instrução de gerar via `openssl rand -base64 48`), repassar no serviço `backend` do compose e citar no README.

- **[Médio] ✅ RESOLVIDO** `JwtProperties.java:7`, `User.java:6` — **Regra violada:** `05-review-and-security` §6 (exposição de segredos em objetos de retorno/logs) e §2.10
  - **Problema:** `record` gera `toString()` com todos os componentes: `JwtProperties` imprime o `secret` JWT e `User` imprime `passwordHash` (e `RefreshToken` o `tokenHash`). Qualquer `log.info("{}", user)`, mensagem de erro de binding ou falha de asserção vaza o segredo/hash.
  - **Impacto:** vazamento do segredo de assinatura (forja de qualquer access token) ou de hashes de senha em logs/erros.
  - **Correção:** sobrescrever `toString()` nesses records omitindo `secret`, `passwordHash` e `tokenHash` (ex.: `"JwtProperties[issuer=..., audience=..., secret=***]"`), com teste que asserta a ausência dos valores sensíveis.

- **[Médio] ✅ RESOLVIDO** `JdbcRefreshTokenRepository.java:64-79` (`markRevoked`) / `RefreshTokenRepository.java:13` — **Regra violada:** `05-review-and-security` §2.7 (concorrência/estado) e CA-02 (rotação com detecção de reuso)
  - **Problema:** o `UPDATE ... WHERE revoked_at IS NULL` é condicional, porém o método é `void` e ignora o nº de linhas afetadas. Duas requisições concorrentes de `/refresh` com o mesmo token passam ambas pela checagem `isActive` e ambas "rotacionam" com sucesso (o segundo update é silenciosamente no-op), emitindo dois refresh tokens válidos da mesma família — burlando a detecção de reuso exigida pela T-04.
  - **Impacto:** *replay* de refresh token roubado dentro da janela de concorrência sem revogar a `family_id`.
  - **Correção:** alterar o contrato para `boolean markRevoked(...)` (ou `int`) retornando `update() == 1`; o caso de uso da T-04 deve tratar `false` como reuso (revogar a família). Cobrir no IT: segunda chamada em token já revogado retorna `false` e não altera `revoked_at`/`replaced_by_token_id`.

## 🟡 Sugestão

- **[Sugestão]** `JwtTokenService.java` — JWT implementado manualmente (HMAC + Jackson). A implementação está correta e bem testada, mas reimplementar criptografia aumenta a superfície de erro (ex.: `aud` como array e `nbf` não são suportados; `email` (PII) vai no payload). Avaliar `spring-security-oauth2-jose`/Nimbus (já gerenciados pelo Boot) e remover `email` do token se não for estritamente necessário (a T-04 `/me` pode consultar o banco).
- **[Sugestão]** `JwtTokenServiceTest` — acrescentar casos: `iat` no futuro além do *skew*, `exp`/`iat` ausentes ou não numéricos, `sub` não-UUID, e token com `typ`/`alg` em caixa diferente (`hs256`).
- **[Sugestão]** `JdbcAuthRepositoriesIT.java:93` — `isInstanceOf(DataIntegrityViolationException)` genérico; assertar `uq_users_email` (mesmo ponto M-02 da T-02). Também testar FK de `refresh_tokens.user_id` e `ON DELETE CASCADE` (o `@AfterEach` já depende disso).
- **[Sugestão]** `BcryptPasswordHasher.java:26` — BCrypt trunca em 72 bytes; a validação de tamanho máximo da senha (ex.: ≤ 72 bytes/128 chars) deve ser garantida na T-04 (DTO de registro/login) para evitar colisões silenciosas e DoS.
- **[Sugestão]** `JwtAuthenticationFilter.java:34` — prefixo `Bearer ` é case-sensitive (RFC 7235 define esquema case-insensitive). Aceitar `equalsIgnoreCase` evita 401 espúrio em clientes não padrão.
- **[Sugestão]** `JwtAuthenticationFilter.java:47` — token inválido é descartado em silêncio; registrar evento estruturado de segurança (sem o token, apenas motivo genérico + `correlationId`) para monitoramento (§2.12).
- **[Sugestão]** `SecurityConfig.java` — `/api/v1/auth/logout` está como `permitAll`; adequado dado o cookie de refresh, mas registrar na T-04 que a proteção CSRF dependerá de `X-Requested-With` + `SameSite` (CSRF está desabilitado globalmente).
- **[Sugestão]** `JdbcAuthRepositoriesIT` / `FlywayMigrationIT` — cada IT sobe um contêiner próprio (ver S-05 da T-02); extrair base com contêiner singleton antes da T-04.

## Ações exigidas antes de seguir

1. Resolver **M-01** (variáveis em `.env.example`/compose/README).
2. Resolver **M-02** (`toString()` seguro em `JwtProperties`, `User`, `RefreshToken`) com teste.
3. Resolver **M-03** (`markRevoked` retornando sucesso/falha) com teste de IT.
4. Solicitar nova revisão; as Sugestões não bloqueiam.


## Reavaliação dos ajustes (2026-12-24)

Escopo: apenas as correções de M-01, M-02 e M-03. Suíte completa informada: 88/88.

| Achado | Status | Evidência |
| :--- | :--- | :--- |
| **M-01** variáveis JWT/CORS ausentes | ✅ RESOLVIDO | `.env.example` inclui `FINORA_JWT_SECRET` (placeholder + instrução `openssl rand -base64 48`), `ISSUER`, `AUDIENCE`, `ACCESS_TTL_SECONDS` e `CORS_ALLOWED_ORIGIN`; `docker-compose.yml` documenta o uso (compose sobe somente o PostgreSQL; o backend roda localmente e lê o `.env`). Placeholder tem ≥ 32 bytes e não é segredo real. |
| **M-02** `toString()` vazando segredos | ✅ RESOLVIDO | `toString()` com `[REDACTED]` em `JwtProperties` (secret), `User` (passwordHash) e `RefreshToken` (tokenHash); testes `jwtPropertiesToStringRedactsSecret`, `toStringRedactsPasswordHash`, `toStringRedactsTokenHash`. |
| **M-03** `markRevoked` ignorava linhas afetadas | ✅ RESOLVIDO | Contrato `boolean markRevoked(...)` retorna `rowsAffected == 1`; `UPDATE ... WHERE revoked_at IS NULL` mantido. IT em `JdbcAuthRepositoriesIT` assevera `true` na 1ª revogação, `false` na 2ª, e que `revoked_at`/`replaced_by_token_id` permanecem inalterados. |

**Observação (não bloqueante):** a T-04 deve tratar `markRevoked == false` como reuso (revogar a `family_id`). As Sugestões originais seguem como dívida opcional.

### Auditoria dos testes adicionados pelo QA (2026-12-24)

Suíte reportada em `docs/QA-REPORT.md`: 99 testes, 0 falhas, `BUILD SUCCESS`. Testes revisados (somente leitura): `JwtTokenServiceTest` (16), `JwtAuthenticationFilterTest` (4), `UserTest`, `RefreshTokenTest`, `JdbcAuthRepositoriesIT`.

- ✅ Asserções reais, sem mocks que mascarem a lógica; relógio fixo (`Clock.fixed`) elimina flakiness.
- ✅ Cobrem fronteiras de `exp` (±1 s) e *skew* de `iat` (+30 s/+31 s), `alg: HS512`/`hs256`/`none`, `exp`/`iat` ausentes ou não numéricos, `sub` não-UUID, esquema `Basic`, token expirado, redação de `toString()` e `markRevoked` idempotente.
- ✅ Atendem a várias Sugestões da revisão original (casos adicionais de JWT, esquema não-Bearer); as demais (JWT via biblioteca, `email` no payload, limite de 72 bytes do BCrypt, nome da constraint na IT) seguem como dívida opcional não bloqueante.
- Nenhum arquivo de código-fonte foi alterado por esta reauditoria.

Veredito: APROVADO

---

---

---

# REVIEW — Tarefa `T-04` (Endpoints Auth + Refresh + Rate Limit)

- **Revisor:** `code-reviewer` (somente leitura no código; escrita apenas neste arquivo)
- **Referências:** `docs/SPEC.md` (RF-01..03, RNF-01, RNF-03, RNF-09, CA-02), `docs/TASKS.md` (T-04), `standards/01, 04, 05`, `standards/stacks/stack-backend.md`
- **Escopo auditado (estático):** `application/auth/*` (Register/Authenticate/Refresh/Logout/GetCurrentUser, `SessionIssuer`, `OpaqueTokenService`), `infrastructure/web/auth/*` (`AuthController`, DTOs), `CookieService`, `AuthCookieProperties`, `RateLimitFilter`, `RateLimitProperties`, `SecurityConfig`, `GlobalExceptionHandler` (diff), `JwtTokenService` (diff), `JdbcRefreshTokenRepository`, `application.yml`, `pom.xml`.
- **Evidência:** informada pelo usuário — `mvn -f backend/pom.xml test` → 133 testes, BUILD SUCCESS. **Não reexecutado** nesta revisão; a cobertura dos testes não foi auditada caso a caso.
- **Observação de processo:** as alterações de T-04 estão **não commitadas** (working tree); a revisão foi feita sobre working tree + arquivos novos, não sobre `main...HEAD`.

## Conformidade (pontos verificados sem achados)

| Área | Resultado |
| :--- | :--- |
| Zero JPA/Hibernate; SQL parametrizado via `JdbcClient` | OK — sem concatenação de SQL. |
| Refresh token opaco | OK — 32 bytes de `SecureRandom`, Base64url; **apenas SHA-256 é persistido**; `RefreshToken.toString()` redige o hash. |
| Rotação e detecção de reuso | OK — `markRevoked ... WHERE id=:id AND revoked_at IS NULL` é atômico (retorno `rowsAffected == 1`); token já revogado ou perda da corrida dispara `revokeFamily` e `401`; `noRollbackFor = InvalidRefreshTokenException` preserva a revogação da família. Reuso após logout também revoga a família (postura segura). |
| Anti-CSRF | OK — `/refresh` e `/logout` exigem `X-Requested-With: finora-web` (comparação exata); header custom força preflight CORS, e as origens permitidas são uma allowlist (sem `*` com credentials); cookie `HttpOnly; Secure (default true); SameSite=Lax; Path=/api/v1/auth`. |
| Login sem enumeração | OK — mesma exceção/`401` para e-mail inexistente, e-mail malformado e senha errada; hash dummy (BCrypt custo 12, formato válido de 60 chars) equaliza o tempo. |
| RFC 7807 | OK — todos os novos erros passam por `ProblemDetailFactory` (`application/problem+json`, `code`, `correlationId`); `429` inclui `Retry-After`; `handleUnexpected` não vaza stack trace. |
| Segredos / logs | OK — nenhum segredo hardcoded; `toString()` de `RegisterRequest`/`LoginRequest` redige e-mail e senha; o log de reuso grava só `familyId`/`userId`/contagem. |
| Sessão | OK — `STATELESS`, CSRF do Spring desabilitado de forma justificada (token no header + cookie com header custom). |

## Achados

### Crítico
Nenhum.

### Médio

**M-01 — `RegisterUserUseCase`: e-mail aceito pelo Bean Validation mas rejeitado pelo domínio gera `500`.** ✅ **RESOLVIDO** — `GlobalExceptionHandler.handleDomainValidation` mapeia `IllegalArgumentException` para `400` (RFC 7807, sem vazar a mensagem interna) e `RegisterRequest` ganhou `@Pattern` de e-mail adicional (ver S-08).
`RegisterRequest` usa `@Email` do Jakarta (aceita, por exemplo, `user@localhost`), enquanto `domain/auth/Email` exige domínio com ponto e lança `IllegalArgumentException`. `GlobalExceptionHandler` não tem handler para `IllegalArgumentException`, então a requisição cai em `handleUnexpected` e retorna `500` com `LOGGER.error` (ruído e falso alerta). O mesmo vale para `validatePassword`, que lança `IllegalArgumentException` caso o DTO seja contornado. Esperado: `400` com `errors[]` (RFC 7807). *Correção sugerida:* alinhar o DTO ao domínio (`@Pattern` equivalente) e/ou mapear a exceção de validação de domínio para `400`. Adicionar teste de `/register` com `a@b`.

**M-02 — `RateLimitFilter`: o limite pode ser reiniciado pelo atacante e a chave quebra atrás de proxy.** ✅ **RESOLVIDO** — o `clear()` total foi substituído por mapa LRU limitado (`LinkedHashMap` access-order + `removeEldestEntry`, acesso sincronizado); a chave agora é `IP:path` (baldes por rota); `server.forward-headers-strategy` ficou configurável (`SERVER_FORWARD_HEADERS_STRATEGY`, default `none`) e documentado. Limite por conta permanece como evolução futura.
- `resolveAuthBucket` executa `authBuckets.clear()` ao atingir 10 000 chaves. Um atacante com muitos IPs de origem (ou IPv6) pode inundar o mapa e **zerar os baldes de todos**, anulando o limite do IP que ele realmente usa para força bruta. Use cache com expiração e tamanho máximo (Caffeine, `expireAfterAccess`) em vez de `clear()` total.
- A chave é `request.getRemoteAddr()`. Atrás de proxy/LB, sem `server.forward-headers-strategy`/`RemoteIpFilter` configurado, todos os usuários compartilham um único balde (auto-DoS do login). Na configuração direta o comportamento é correto, mas o requisito de deploy precisa ser documentado. **Não** confie em `X-Forwarded-For` sem proxy confiável.
- O balde único cobre `/register`, `/login`, `/refresh` e `/logout` (10 req/min/IP). Há risco de um usuário legítimo receber `429` ao renovar sessão (`/refresh` concorrente + navegação). Considere baldes distintos por rota (login/register mais restritos, refresh mais folgado) e uma dimensão por conta (e-mail normalizado) para mitigar credential stuffing distribuído. Não é bloqueante para o MVP, mas deve entrar no backlog.

**M-03 — Senha com mais de 72 *bytes* é truncada silenciosamente pelo BCrypt.** ✅ **RESOLVIDO** — nova constraint `@MaxUtf8Bytes(72)` (`MaxUtf8BytesValidator`) em `RegisterRequest.password` e checagem de 72 bytes UTF-8 também em `RegisterUserUseCase.validatePassword`.
A validação limita a 72 *caracteres* (`@Size`/`MAX_PASSWORD_LENGTH`), mas o BCrypt usa 72 *bytes* UTF-8. Uma senha com caracteres multibyte (acentos, emoji) passa na validação e tem o final ignorado, reduzindo a entropia efetiva sem aviso. *Correção sugerida:* validar `getBytes(UTF_8).length <= 72` (mensagem em RFC 7807 por campo) ou aplicar pré-hash determinístico (SHA-256 + Base64) no `PasswordHasher`.

### Sugestão

- **S-01 — Dependência de framework na camada `application`:** os use cases importam `@Service`, `@Transactional` e `DataIntegrityViolationException` (Spring). É aceitável para casos de uso, mas converter a violação de unicidade em uma exceção de domínio/porta no repositório (`UserRepository.save` lançando `EmailAlreadyRegisteredException`) mantém a `application` livre de Spring DAO e facilita testes.
- **S-02 — `RegisterUserUseCase` verifica `existsByEmail` antes de calcular o hash:** o `409` responde mais rápido que o `201` (canal de tempo para enumeração). O `409` é exigido pela spec, portanto o risco é aceito; o rate limit mitiga. Registrar a decisão no ADR/SPEC.
- **S-03 — Login CSRF / `X-Requested-With`:** `/login` e `/register` não exigem o header custom. Como não há estado privilegiado pré-existente e o cookie é `SameSite=Lax`, o risco é baixo; exigir o header em todas as rotas `POST /auth/*` daria defesa em profundidade uniforme.
- **S-04 — Configuração duplicada de TTL:** `finora.security.refresh-token.ttl-seconds` e `finora.security.cookie.max-age-seconds` são variáveis independentes (ambas `604800`). Divergência causaria cookie vivo com token expirado, ou o inverso. Derivar `maxAge` do TTL do refresh token.
- **S-05 — `BcryptPasswordHasher.matches` retorna `false` imediatamente para senha em branco**, antes de executar o BCrypt. Em `AuthenticateUserUseCase` isso já é filtrado antes, então não há vazamento hoje, mas o comportamento deve permanecer coberto por teste.
- **S-06 — `LoginRequest` sem `@Size(max=...)`** para e-mail/senha. O corpo é limitado pelo contêiner e o BCrypt só lê 72 bytes, mas um limite explícito (ex.: 255/128) reduz a superfície de abuso.
- **S-08 — (nova, pós-correção) Handler amplo de `IllegalArgumentException`:** o `400` genérico pode mascarar bugs reais que lancem `IllegalArgumentException` (ex.: `CookieService`, construtores de domínio) sem log. Preferir uma exceção de validação dedicada ou, no mínimo, `LOGGER.debug/warn` sem PII. Além disso, o `@Pattern` de e-mail do DTO (`^[^@\s]+@[^@\s]+\.[^@\s]+$`) ainda é mais permissivo que `domain/auth/Email` (ex.: `a..b@x.com`); agora resulta em `400` e não mais `500`, mas o ideal é uma única fonte de verdade.
- **S-07 — Higiene de processo:** commitar T-04 em um commit dedicado (`feat(backend): ... (T-04)`) antes de iniciar T-05 para viabilizar `git diff main...HEAD` nas próximas revisões.

## Critérios de Aceite e DoD (T-04)

| Item do DoD | Status (análise estática) |
| :--- | :--- |
| `/register` → `201` + cookie `HttpOnly`; `409` duplicado | Atende (M-01 pendente para entrada inválida). |
| `/login` → `401` genérico sem enumerar contas | Atende. |
| `/refresh` rotaciona, exige `X-Requested-With`, revoga `family_id` no reuso | Atende. |
| `/logout` revoga e limpa cookie | Atende (idempotente; sempre `204` + cookie expirado). |
| Rate limit `429` + `Retry-After` | Atende (ver M-02 sobre robustez). |
| Zero PII/tokens em logs | Atende. |
| `mvn test` 100% | Informado pelo usuário (133 testes, BUILD SUCCESS); não reexecutado. |
| CA-02 | Atendido no nível de código; M-01..M-03 não o violam, mas M-02 enfraquece a proteção contra força bruta. |

## Re-verificação das correções M-01, M-02 e M-03

Checagem estática apenas do diff das correções (sem executar Maven; suíte completa informada como verde pelo usuário). M-01, M-02 e M-03 estão **RESOLVIDOS**, sem regressão de segurança identificada; foi adicionada somente a sugestão S-08.

Veredito: APROVADO

Nenhum achado `Crítico`. Recomenda-se tratar **M-01** (500 em e-mail inválido) e **M-02** (reset do balde) ainda no ciclo de T-04/T-05, e **M-03** antes do gate final (T-15).


---

# REVIEW — Tarefa `T-05` (Domínio Financeiro Puro + `GET /api/v1/categories`)

- **Revisor:** `code-reviewer` (somente leitura no código; escrita apenas neste arquivo)
- **Referências:** `docs/SPEC.md` (RF-04, RF-06, RNF-06, RNF-10, CA-01, CA-06, §8.3), `docs/TASKS.md` (T-05), `standards/01, 04, 05`, `standards/stacks/stack-backend.md`
- **Escopo auditado (estático):** `domain/finance/*` (`Money`, `TransactionDate`, `Transaction`, `Category`, `CategoryType`, `DashboardSummary`, ports etc.), `application/finance/ListCategoriesUseCase`, `infrastructure/persistence/JdbcCategoryRepository`, `infrastructure/web/finance/*`, `GlobalExceptionHandler` (tratamento de `IllegalArgumentException`/type mismatch), `SecurityConfig`, migrations V1/V2, diff de `pom.xml`.
- **Evidência:** informada pelo usuário — `mvn -B -f backend/pom.xml test` → 205 testes, BUILD SUCCESS. **Não reexecutado**; a cobertura dos testes foi apenas amostrada (nomes dos cenários de `CategoryControllerTest`/`CategoryApiIT`).
- **Observação de processo:** alterações **não commitadas** (`git diff main...HEAD` vazio); revisão feita sobre working tree + arquivos novos. `.agent/workflows/dev.md` e `qa.md` aparecem modificados (fora do escopo de T-05, não auditados).

## Conformidade (pontos verificados sem achados)

| Área | Resultado |
| :--- | :--- |
| Pureza de `domain/finance/` | OK — grep por `float\|double\|springframework\|java.sql\|jakarta\|slf4j` retorna **zero** ocorrências; só `java.math`, `java.time`, `java.util`. |
| `BigDecimal` / `HALF_EVEN` | OK — `Money.ROUNDING_MODE = HALF_EVEN` é a única fonte (reutilizada em `DashboardSummary`); escala interna 4 (`NUMERIC(19,4)`), input ≤ 2 casas **rejeitado** (nunca arredondado silenciosamente); `new BigDecimal(String)` (sem `double`); `equals` via `compareTo` com `hashCode` consistente (`stripTrailingZeros`). |
| Invariantes `Money` | OK — `null`, `<= 0`, `> 2` casas, moeda única `BRL`, `add` valida moeda; `fromPersistence` valida positivo e precisão ≤ 4. |
| Invariantes `TransactionDate` | OK — `>= 2000-01-01` e `<= hoje(UTC)+1d` com `Clock` injetável (testável), conforme ADR-005. |
| Invariantes `Transaction`/`Category` | OK — ids/userId/categoria/tipo/valor/data não nulos; descrição normalizada (≤ 200); compatibilidade categoria×tipo em `create`/`update`; `update`/`softDelete` exigem dono e transação ativa (anti-IDOR no domínio); `Category` garante `isSystem ⇔ userId == null` (espelha `chk_categories_system_owner`). |
| SQL / `JdbcCategoryRepository` | OK — `JdbcClient` com parâmetros nomeados; fragmentos concatenados são **constantes**; sem JPA; sem entrada do usuário no SQL; `type` vem de enum (`type.name()`). Retorna apenas `is_system = TRUE`. |
| Arquitetura em camadas | OK — domínio define o port; infra implementa; use case depende só do port; controller depende só do use case. |
| Contrato `GET /api/v1/categories` | OK — corpo `{ items: [...] }` idêntico a SPEC §8.3; `EXPENSE` → `EXPENSE`+`BOTH`; `type` inválido (inclusive `BOTH`/minúsculas) → `400` via enum binding; `401` sem token (`anyRequest().authenticated()`). |
| RFC 7807 | OK — `MethodArgumentTypeMismatchException` → `400` `application/problem+json` via `ProblemDetailFactory` (`code`, `correlationId`), sem eco do valor recebido nem stack trace. |
| Segurança geral | OK — sem segredos; sem PII em logs; resposta não expõe `userId`/timestamps; endpoint somente leitura de dados globais (sem IDOR possível). |

## Achados

### Crítico
Nenhum.

### Médio

- **M-01 — `Money.of(String)` sem limite superior nem de expoente (DoS e overflow de coluna).** `new BigDecimal("1E+999999999")` é aceito por `compareTo > 0` e `scale()` (negativo), e em seguida `setScale(4)` tenta materializar ~10⁹ dígitos (CPU/memória). Valores como `1E+20` ou `99999999999999999999.99` passam na validação e estouram `NUMERIC(19,4)` (máx. 15 dígitos inteiros) → `DataIntegrityViolation` → `500` em T-06. Corrigir: validar `input.precision() - input.scale() <= 15` **antes** de `setScale` (rejeitar expoentes absurdos), e/ou teto de negócio; adicionar teste de fronteira. Deve ser resolvido antes de expor `POST /transactions` (T-06).
- **M-02 — `@ExceptionHandler(IllegalArgumentException)` global mapeia tudo para `400 VALIDATION_ERROR`.** Os construtores do domínio (`Category`, `Money.fromPersistence`, `CategoryType.valueOf`) lançam `IllegalArgumentException`; se uma linha lida do banco for inválida (dado corrompido/migração), `GET /categories` responde **400** (culpa do cliente) em vez de **500**, mascarando incidente de integridade e sem log de erro. Corrigir: exceção de domínio dedicada (`DomainValidationException`) para entrada do usuário, e/ou envolver o mapeamento de linhas na infra em exceção de persistência (→ `500` logado com `correlationId`).
- **M-03 — `CategoryRepository.findById(UUID)` sem escopo de dono (anti-IDOR latente).** O SQL `WHERE id = :id` devolve categorias de **qualquer** usuário (`is_system = FALSE`). Hoje só há categorias de sistema e o método não é exposto por endpoint, mas T-06 validará `categoryId` com ele. Corrigir antes de T-06: `findVisibleById(id, userId)` com `WHERE id = :id AND (is_system = TRUE OR user_id = :userId)` (ou restringir a `is_system`), com teste de categoria de outro usuário → `422/404`.

### Sugestão

- **S-01 —** `Money.of(new BigDecimal("10.500"))` é rejeitado (escala 3, apesar de numericamente válido). Decisão defensável (input estrito), porém documentar ou aplicar `stripTrailingZeros()` na checagem de escala; `Money.of("1e1")` (escala −1) é aceito — confirmar que é desejado.
- **S-02 —** `400` por `type` inválido não traz `errors[]` (`FieldErrorDetail` com `field: "type"`), diferente do padrão de validação do restante da API; útil para o frontend.
- **S-03 —** `DashboardSummary`: percentuais arredondados por categoria podem não somar 100,00 (aceitável, mas registrar); o construtor canônico não valida a identidade `balance == totalIncome − totalExpense` nem a escala (só `of(...)` garante).
- **S-04 —** `Transaction` é `record` com construtor canônico público: permite construir transação com categoria incompatível sem passar por `create`/`update`. Considerar classe com construtor restrito / `restore(...)` para persistência. Além disso, o `toString()` do record inclui `description` (texto livre do usuário) — redigir antes que seja logado (RNF de logs).
- **S-05 —** `ORDER BY ... name ASC` depende da *collation* do banco (acentos podem ordenar de forma diferente entre ambientes); considerar `COLLATE "pt-BR-x-icu"` ou ordenação determinística por `slug`.
- **S-06 —** `pom.xml`: `-javaagent:${net.bytebuddy:byte-buddy-agent:jar}` + `-Xshare:off` no surefire depende do `dependency:properties` (frágil se o plugin/propriedade falhar ou se o `argLine` for sobrescrito por JaCoCo). Manter, mas validar no CI e comentar o motivo (JDK 21+ e agente dinâmico).
- **S-07 —** `ListCategoriesUseCase` poderia ser `@Transactional(readOnly = true)` e o controller poderia mapear de um DTO de aplicação em vez de `Category` do domínio (acoplamento menor). Opcional: `Cache-Control: private, max-age` para dados quase estáticos.
- **S-08 —** Commitar a tarefa isolada (sem `.agent/workflows/*`) para permitir revisão por `git diff main...HEAD`.

## Critérios de Aceite e DoD (T-05)

| Critério | Situação |
| :--- | :--- |
| Zero imports Spring/SQL e zero `float`/`double` em `domain/finance/` | Atende (grep verificado). |
| `Money` rejeita `<= 0` e `> 2` casas; `HALF_EVEN` | Atende (ver M-01 para limite superior). |
| `TransactionDate` rejeita `> UTC+1d` e `< 2000-01-01` | Atende. |
| `GET /api/v1/categories?type=EXPENSE` → `EXPENSE` + `BOTH`, ordenadas | Atende (SQL e contrato conferidos). |
| Testes de fronteira de `Money`/`TransactionDate` e IT Testcontainers de categorias | Presentes por nome (`CategoryApiIT`, `CategoryControllerTest`, `CategoryTest`); conteúdo dos testes de `Money`/`TransactionDate` não auditado caso a caso. |
| `mvn test` 100% | Informado pelo usuário (205 testes, BUILD SUCCESS); não reexecutado. |
| CA-01 / CA-06 (nível de domínio) | Atendidos no código; M-01 deve ser tratado antes de T-06/T-08. |

Veredito: APROVADO

Nenhum achado `Crítico`. Recomenda-se tratar **M-01** e **M-03** antes de iniciar T-06 (primeira superfície que aceita valores e `categoryId` do cliente) e **M-02** até o gate final.

---

# REVIEW — Tarefa `T-06` (Registro Idempotente de Transações)

- **Revisor:** `code-reviewer` (auditoria estática; escrita apenas nesta seção do arquivo)
- **Referências:** `docs/SPEC.md` (RF-06, RNF-02, RNF-06, RNF-07, RNF-09, CA-01, CA-03, CA-04, §8.5 e §10.1), `docs/TASKS.md` (T-06)
- **Escopo:** alterações locais da T-06 em `backend/src/main/` e `backend/src/test/`; verificação das correções M-01, M-02 e M-03.
- **Evidência:** revisão estática do código e do teste PostgreSQL `TransactionApiIT.rollsBackSavedTransactionWhenOriginalReservationWasReplacedBeforeMarkCompleted`. Suíte Maven completa informada como aprovada pelo usuário; não executada nesta revisão.

## Achados

### Crítico

Nenhum.

### Médio

- **M-01 — [RESOLVIDO]** `releaseInProgress` agora exige `reservationId`, além de `userId`, chave e estado `IN_PROGRESS`, impedindo uma requisição antiga de apagar uma reserva substituta.
- **M-02 — [RESOLVIDO]** O TTL curto de `IN_PROGRESS` não permite mais que uma requisição antiga confirme a transação depois que sua reserva expirou e foi substituída: `markCompleted` usa o fencing token `id = :reservationId`; se nenhuma linha for atualizada, o use case lança `IdempotencyConflictException` dentro da mesma transação do `save`, provocando rollback. O teste real em PostgreSQL confirma que a transação é revertida e a reserva nova permanece intacta.
- **M-03 — [RESOLVIDO]** O use case exige `TransactionOperations` injetado; foi removido o fallback `withoutTransaction`, garantindo que gravação da transação e conclusão da idempotência dependam de transação configurada.

Veredito: APROVADO

M-01, M-02 e M-03 resolvidos. Nenhum achado Crítico ou Médio remanescente identificado no escopo desta revisão.

---

# REVIEW — Tarefa `T-07` (Histórico, Edição e Soft Delete Anti-IDOR)

- **Escopo:** diff local de T-07 em `backend/src/main/` e `backend/src/test/`, incluindo o teste PostgreSQL de concorrência. Revisão estática; Maven não executado.
- **Evidência:** suíte Maven completa informada pelo usuário como aprovada; não reexecutada nesta revisão.

## Achados

### Crítico

Nenhum.

### Médio

- **M-01 — [RESOLVIDO]** PATCHes concorrentes não perdem mais atualizações: `UpdateTransactionUseCase` executa em transação e lê a linha com `SELECT ... FOR UPDATE`; `updateActive` também exige `updated_at = :expectedUpdatedAt`. O teste de integração concorrente verifica atualização simultânea de campos distintos e rejeita escrita obsoleta.

Veredito: APROVADO

---

## T-08

- **Escopo:** diff local do dashboard mensal e da correção de consistência concorrente; revisão estática. Maven não executado.
- **Evidência:** suíte completa (349 testes) informada pelo usuário como aprovada; não reexecutada.

### Achados

- **M-01 — [RESOLVIDO]** As agregações de totais e categorias agora executam dentro do mesmo `TransactionTemplate`, configurado como `readOnly` e `ISOLATION_REPEATABLE_READ`. O mês é validado antes de abrir a transação. O teste de integração força uma escrita concorrente entre as consultas e verifica que ambas continuam refletindo o mesmo snapshot; a requisição seguinte observa a escrita confirmada.

Veredito: APROVADO

---

---

# REVIEW — Tarefa `T-09` (revisão do diff de correção)

- **Escopo:** somente as alterações locais da correção em `frontend/` relacionadas aos achados da auditoria anterior. Como `frontend/` permanece untracked, o Git não apresenta seu conteúdo em `git diff`; a comparação foi feita contra os pontos registrados na revisão anterior e o estado atual dos arquivos/testes.
- **Execução:** análise estática. Nenhum teste, build ou comando npm foi executado.

## Achados

### Crítico

Nenhum.

### Médio

- **M-01 — [RESOLVIDO] Refresh concorrente repetido após falha.** `frontend/src/shared/api/httpClient.ts:180` — **Regra violada:** Playbook 05 §1 (corretude/casos de borda) e §3 (lacuna de caso de borda). A guarda agora detecta que o token enviado foi limpo após falha; se não houver outro refresh em andamento, retorna `null` sem iniciar nova chamada. Se o refresh ainda estiver em andamento, aguarda a promessa existente. O teste adicionado cobre um `401` atrasado após a falha, verifica que o número de chamadas de refresh continua em um e que a notificação de sessão expirada ocorre uma vez. **Impacto:** a condição identificada não gera mais refresh redundante nesse cenário.

## Correções reavaliadas

- Refresh após resposta `401` atrasada reutiliza o token renovado; foi adicionado teste específico.
- O retry após refresh continua limitado a uma tentativa; foi adicionado teste para resposta `401` persistente.
- `Retry-After` aceita segundos e data HTTP; há teste para datas futuras, passadas e inválidas.
- Falha ao ler o corpo de resposta é convertida em `NetworkError`, e JSON inválido em `ApiError`; há teste correspondente.
- O diálogo agora recupera o foco quando este escapa e restaura o foco ao disparador; foi adicionado teste de teclado. A inspeção estática confirma o fluxo, sem execução dos testes.

Veredito: APROVADO

M-01 resolvido. O usuário informou que typecheck, lint, vitest e build passaram; esses comandos não foram executados nesta revisão. `frontend/` continua untracked, então seu conteúdo não aparece em `git diff`; a reavaliação foi estática sobre a guarda e o teste atuais, restrita ao achado M-01. Nenhum achado Crítico ou Médio aberto identificado nesse escopo.

---

## T-10 — Autenticação UI (Login/Cadastro/Sessão)

- **Escopo:** somente as correções dos achados médios anteriores em `authError.ts` e `AuthProvider.tsx`, incluindo os testes novos em `authError.test.ts` e `useAuth.test.tsx`. Revisão estática; npm, typecheck, lint, build e testes não foram executados nesta revisão. A validação informada pelo usuário (65/65 testes, typecheck, lint e build aprovados) não foi reexecutada.

### Achados

- **M-01 — [RESOLVIDO]** `mapAuthSubmitError` não repassa mais `title`, `detail` ou mensagens livres de campo do `ProblemDetail`. Mensagens são fixas e apropriadas ao fluxo; erros 400/422 só apontam campos permitidos pela allowlist, e status não mapeados recebem mensagem genérica. `authError.test.ts` cobre conteúdo interno simulado, campo desconhecido e status mapeados.
- **M-02 — [RESOLVIDO]** `AuthProvider` usa `sessionVersionRef` monotônico para ignorar sucesso ou falha tardios do refresh de boot após uma operação de login/cadastro/logout ou expiração de sessão. `useAuth.test.tsx` cobre refresh de boot tardio resolvendo após login e cadastro, além do caminho normal e logout.

Veredito: APROVADO

---

## T-11

- **Escopo:** correção do estado de `useDashboardSummary` vinculada ao mês e testes adicionados para troca de mês e respostas fora de ordem. Revisão estática; `frontend/` permanece untracked, então o Git não expõe o conteúdo desses arquivos em `git diff`.
- **Achados:**
  - **M-01 — [RESOLVIDO]** Ao trocar `month`, o hook agora retorna `loading` e `summary: null` no próprio render até o estado pertencer ao mês solicitado; a guarda `isActive` e o `AbortController` impedem que respostas de requisições canceladas/substituídas sobrescrevam o resumo atual. Testes adicionados cobrem ausência de dados antigos no render da troca e resposta tardia fora de ordem.

Veredito: APROVADO

---

## T-12 — Modal de Registro de Despesa/Receita

- **Escopo:** arquivos novos em `frontend/src/features/transactions/` e integração do modal no `DashboardPage`. Revisão estática dos schemas, APIs, hooks, modal, diálogo de descarte e testes existentes. Os arquivos da feature estão untracked no Git; os testes não foram executados nesta revisão.
- **Cobertura identificada:** existem testes para validação e datas, persistência do rascunho, envio/idempotência, bloqueio de duplo submit, APIs, modal, descarte e acessibilidade do diálogo.

### Crítico

Nenhum.

### Médio

- **M-01 — [RESOLVIDO]** `frontend/src/features/transactions/hooks/useCreateTransaction.ts` — **Regra violada:** Playbook 05 §1 (corretude e casos de borda) e §3 (lacuna de caso de borda); contrato de idempotência da T-12. O hook agora associa a chave a uma impressão serializada do payload: mantém a chave ao repetir o mesmo payload e gera outra quando o payload muda. `useCreateTransaction.test.ts` e `TransactionModal.test.tsx` cobrem retry com chave igual, edição após falha com chave nova e retry do payload editado com a nova chave. A correção elimina o conflito persistente que impedia salvar dados revisados.

### Sugestão

Nenhum.

Veredito: APROVADO

M-01 resolvido após inspeção estática dos arquivos atuais indicados pelo usuário. Não executei testes, lint ou build; validação reportada pelo usuário.

## T-13 — Histórico, filtros, edição e exclusão

- **Escopo:** diff da T-13 em `frontend/src/`, contratos conferidos com `docs/TASKS.md` (T-13), `docs/SPEC.md` (RF-05, RF-07 a RF-10, CA-09), `docs/DESIGN.md` e `TransactionController`. Nenhum comando npm foi executado.
- **Achados:**

### Crítico

Nenhum.

### Médio

- **M-01 — [RESOLVIDO]** `frontend/src/features/transactions/hooks/useTransactionDraft.ts` — O rascunho de edição agora usa uma chave `sessionStorage` própria por ID da transação, sem alterar a chave do rascunho de criação. A restauração após remontagem, o isolamento entre transações e o descarte/salvamento bem-sucedido com limpeza apenas da chave de edição estão cobertos em `useTransactionDraft.test.ts` e `TransactionModal.test.tsx`. Inspeção estática confirmou os caminhos de persistência e limpeza; nenhum comando npm foi executado.

### Sugestão

Nenhum.

**Veredito: APROVADO** — M-01 está resolvido: chaves isoladas por transação e do rascunho de criação; restauração após remontagem; remoção ao descartar e após PATCH bem-sucedido. Os testes adicionados verificam esses fluxos, mas não foram executados nesta revisão. Contratos HTTP conferem com o controller: GET usa page 0-based; PATCH envia todos os campos e `description: null` explícito; DELETE resolve em 204. O hook de listagem cancela requisições e descarta respostas obsoletas; não identifiquei regressão concreta no Dashboard. Nenhum comando npm foi executado.

## T-14 — Pipeline CI e Guardrails

- **Escopo desta reavaliação:** somente os dois achados médios em `scripts/ci_guardrails.py` e `scripts/tests/test_ci_guardrails.py` (scan de segredos e comentários TypeScript), conforme solicitado. Nenhum comando npm foi executado.
- **Validação executada:** `python -m unittest discover -s scripts/tests -v` — **8 testes aprovados**.

### Crítico

Nenhum.

### Médio

- **M-01 — [RESOLVIDO] Scan de segredos inclui `docs/` e `scripts/tests/`.** `check_leaked_secrets` não exclui mais essas árvores; a única exclusão por nome é `package-lock.json`. O teste `test_blocks_leaked_secrets_in_docs_and_scripts_tests` confirma que padrões de token em ambos os caminhos geram violações.
- **M-02 — [RESOLVIDO] Comentários não provocam falsos positivos nas regras frontend, e diretivas seguem bloqueadas.** `strip_ts_comments` remove comentários preservando strings antes de analisar padrões de código; as regras de `@ts-ignore` e `@ts-nocheck` são verificadas separadamente no conteúdo original. `test_ignores_forbidden_code_words_inside_ts_comments_while_blocking_directives` cobre menções em comentários, URL em string e bloqueio de `@ts-ignore`.

### Sugestão

Nenhuma.

**Veredito: APROVADO** — os dois achados médios estão resolvidos no código atual e os oito testes unitários passaram. A reavaliação ficou limitada ao escopo solicitado; nenhum comando npm foi executado.


---

# REVIEW — Tarefa `T-15` (Auditoria Final de Código, Arquitetura, AppSec e WCAG 2.2 AA)

- **Revisor:** `code-reviewer` (somente leitura no código; escrita exclusiva em `docs/REVIEW.md`)
- **Data:** 2026-12-28
- **Referências:** `docs/SPEC.md` (v1.0.0 — `RF-01`..`RF-10`, `RNF-01`..`RNF-10`, `CA-01`..`CA-10`, §8, §9, §11), `docs/TASKS.md` (`T-15`), `docs/DESIGN.md` (v2.0.0), `standards/01-architecture.md`, `standards/04-coding-standards.md`, `standards/05-review-and-security.md`, `standards/stacks/stack-backend.md`, `standards/stacks/stack-frontend.md`.
- **Escopo auditado:** revisão transversal de ponta a ponta sobre `backend/src/main/`, `frontend/src/`, `backend/pom.xml`, `frontend/eslint.config.js`, `frontend/tsconfig.json`, `docker-compose.yml`, `.github/workflows/ci.yml` e `scripts/ci_guardrails.py`.
- **Evidências executadas nesta sessão:**
  - `python scripts/ci_guardrails.py` → **`PASSED (0 violations)`**
  - `python -m unittest discover -s scripts/tests -v` → **`15/15 OK`**
  - `mvn -B -f backend/pom.xml test-compile` + `mvn -B -f backend/pom.xml test -Dtest=*Test` → **`310/310 PASS`**, `maven-enforcer-plugin` aprovado (`Java 21`, `Maven >= 3.9`, zero JPA/Hibernate).
  - Conforme evidenciado em `docs/QA-REPORT.md` na seção T-15, os 7 gates foram executados no PowerShell externo e aprovados: guardrails Python, `mvn verify` com Testcontainers PostgreSQL 16 e `typecheck`, `lint`, `test` e `build` do frontend; sem falhas ou testes ignorados.

---

## 1. Matriz de Auditoria Transversal (AppSec + Clean Architecture + WCAG 2.2 AA)

| Dimensão Auditada | Evidência Verificada | Resultado |
| :--- | :--- | :--- |
| **OWASP A01 — Anti-IDOR / BOLA (`RNF-02`, `CA-03`)** | 100% dos métodos de `TransactionController` e `DashboardController` extraem `userId` exclusivamente de `@AuthenticationPrincipal AuthenticatedUser` (`SecurityContext`). Todas as queries em `JdbcTransactionRepository` filtram `user_id = :userId AND deleted_at IS NULL`; recursos inexistentes ou de terceiros retornam `404` uniforme. | **PASS** |
| **OWASP A02 / A07 — Auth, JWT, Refresh Rotativo e Cookies (`RNF-01`, `CA-02`)** | `SessionCreationPolicy.STATELESS`; BCrypt custo `>= 12` com validação estrita de `<= 72` bytes UTF-8; JWT `HS256` em allowlist (rejeita `alg: none`), validação de `iss`/`aud`/`exp`/`iat` e TTL `<= 900s`; refresh token opaco persistido apenas como SHA-256 em cookie `HttpOnly; SameSite=Lax; Path=/api/v1/auth; Secure (default true)`; rotação atômica com revogação de toda `family_id` em detecção de reuso; access token mantido exclusivamente em memória no frontend (`tokenStore.ts`, zero `localStorage`); `sessionStorage.clear()` garantido no `logout()`. | **PASS** |
| **OWASP A03 — Injeção SQL e XSS (`RNF-10`, §9)** | Zero concatenação de input de usuário em SQL (`JdbcClient` com parâmetros nomeados em todos os repositórios; fragmentos em `JdbcCategoryRepository` e `JdbcTransactionRepository` são constantes internas). No frontend: zero `dangerouslySetInnerHTML`, zero `innerHTML`, zero `eval`/`new Function`, validação estrita de entrada e resposta com Zod. | **PASS** |
| **CSRF em Rotas com Cookie (§9)** | `AuthController` exige `X-Requested-With: finora-web` em `/refresh` e `/logout`; `SecurityConfig` usa allowlist explícita de origens CORS (sem `*`) com `allowCredentials: true`; cookie `SameSite=Lax`. | **PASS** |
| **Idempotência e Concorrência (`RNF-07`, `CA-04`)** | `POST /api/v1/transactions` exige `Idempotency-Key` UUID v4; reserva `IN_PROGRESS` com hash SHA-256 e fencing token `reservationId` na transição para `COMPLETED` dentro da mesma transação do `save`; `PATCH` usa `SELECT ... FOR UPDATE` + `updated_at = :expectedUpdatedAt`; Dashboard usa `TransactionTemplate` `readOnly` com `ISOLATION_REPEATABLE_READ`. | **PASS** |
| **Rate Limiting & DoS (`RNF-03`)** | `RateLimitFilter` (Bucket4j) protege `/api/v1/auth/**` (por `IP:path`, LRU limitado sem `clear()` global, sem confiar em `X-Forwarded-For` arbitrário) e mutações em `/api/v1/transactions/**` (por `userId`), retornando `429` RFC 7807 + `Retry-After`. Paginação limitada a `size <= 50`. | **PASS** |
| **Observabilidade, RFC 7807 e Zero PII/Segredos (`RNF-09`)** | `logback-spring.xml` emite JSON estruturado com `correlationId`; apenas 2 chamadas de log no backend (`RefreshSessionUseCase` registra somente `familyId`/`userId`/`revokedCount`; `GlobalExceptionHandler` registra apenas `requestURI` em erro 500); `toString()` redige segredos/hashes; `/actuator/health` com `show-details: never` e `show-components: never`; `application.yml` sem fallbacks de senha/segredo (`SPRING_DATASOURCE_PASSWORD`, `FINORA_JWT_SECRET`); `scripts/ci_guardrails.py` com 0 violações. | **PASS** |
| **Clean Architecture & Stack Rígida (`RNF-10`, `ADR-001`, `ADR-002`)** | Zero Spring/Jakarta/SQL em `domain/` (validado por testes de pureza + `ci_guardrails.py`); zero JPA/Hibernate em `backend/pom.xml` (enforced via `maven-enforcer-plugin`); zero `float`/`double` em `domain/finance/` e zero `parseFloat`/`Number(` monetário no frontend (`BigDecimal` + `NUMERIC(19,4)` + `BigInt`/`Intl.NumberFormat`). | **PASS** |
| **WCAG 2.2 AA & `docs/DESIGN.md` v2.0.0 (`RNF-04`, `CA-09`)** | `frontend/src/app/tokens.css` 100% fiel aos tokens calibrados AA de `docs/DESIGN.md` v2.0.0; zero cores hexadecimais arbitrárias em `.tsx`; skip link (`#main-content`), landmarks semânticos, alvos `>= 48x48 dp` (`min-h-12`), sinais `+`/`-` + rótulos textuais + ícones (WCAG 1.4.1), `:focus-visible`, `aria-live`, `aria-invalid`/`aria-describedby` e cobertura `vitest-axe` em todos os fluxos. | **PASS** |

---

## 2. Achados

### Crítico

Nenhum.

### Médio

Nenhum.

### Sugestão

- **[Sugestão] S-01** `scripts/__pycache__/*.pyc` e `scripts/tests/__pycache__/*.pyc` — **Regra:** higiene de repositório (`.gitignore`).
  - **Problema:** quatro arquivos compilados `.pyc` estão rastreados no Git (`git ls-files`).
  - **Impacto:** ruído desnecessário em diffs entre versões de Python (3.12 / 3.14); sem impacto de segurança ou funcionalidade.
  - **Correção:** remover do índice com `git rm --cached scripts/__pycache__/*.pyc scripts/tests/__pycache__/*.pyc` e garantir `__pycache__/` e `*.py[cod]` no `.gitignore` em commit futuro de manutenção.
- **[Sugestão] S-02** `backend/src/test/java/com/finora/infrastructure/**/*IT.java` — **Regra:** eficiência de suíte de integração (`standards/06-qa-and-testing.md`).
  - **Problema:** classes `*IT` sobem instâncias independentes de contêiner PostgreSQL via Testcontainers.
  - **Impacto:** tempo total maior em `mvn verify`; sem impacto de corretude ou isolamento.
  - **Correção:** consolidar futuramente em contêiner singleton compartilhado com limpeza por teste (`@AfterEach`) caso o tempo de CI cresça pós-MVP.

---

## 3. Veredito Final do MVP (`T-15`)

**Veredito: APROVADO — sem ressalvas.**

- Os 7 gates de T-15 foram executados no PowerShell externo e aprovados com zero falhas e zero testes ignorados, incluindo `mvn -B -f backend/pom.xml verify` com Testcontainers e a suíte completa do frontend.
- A matriz `CA-01`..`CA-10` está integralmente em **PASS**, conforme as evidências registradas em `docs/QA-REPORT.md` (seção T-15).
- O DoD de T-15 está atendido; não há achados críticos ou médios pendentes.
