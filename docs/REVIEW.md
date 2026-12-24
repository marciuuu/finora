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
