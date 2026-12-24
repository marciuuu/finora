# Playbook 01 — Arquitetura de Software

> **Agente:** `architect` | **Escrita permitida:** apenas `docs/` (`docs/SPEC.md`, ADRs).  
> **Teste do Sim/Não:** Toda regra abaixo deve ser verificável objetivamente em revisão de arquitetura ou PR.

---

## 1. Regras Imperativas de Arquitetura (Clean Architecture + SOLID)

1. **Aplique a Regra de Dependência:** Aponte todas as dependências de código para dentro (`Infra/Frameworks → Adapters → Casos de Uso → Domínio`). **Rejeite** qualquer import de ORM, HTTP, CLI, SDK externo ou banco de dados dentro da camada de domínio.
2. **Isole o detalhe da política:** Trate banco de dados, web, filas e frameworks como plugins substituíveis atrás de interfaces (ports). **Rejeite** regras de negócio em controllers, views, migrations ou handlers HTTP.
3. **Aplique SRP por ator:** Atribua a cada módulo/classe um único motivo de mudança (um único ator de negócio). **Rejeite** classes/serviços que misturam persistência, cálculo de domínio e formatação de saída.
4. **Aplique DIP nas fronteiras:** Injete dependências concretas via construtor/fábrica contra abstrações definidas pelo consumidor. **Rejeite** instanciação direta (`new ConcreteRepo()`) dentro de casos de uso.
5. **Segregue interfaces (ISP):** Mantenha interfaces pequenas e específicas por caso de uso. **Rejeite** interfaces genéricas com métodos não usados pelo cliente.
6. **Elimine dependências circulares (ADP):** Garanta que o grafo de dependências entre pacotes/módulos seja acíclico. **Rejeite** qualquer ciclo entre módulos.
7. **Estabilize dependências (SDP):** Faça módulos instáveis (UI, rotas, scripts) dependerem de módulos estáveis (domínio, contratos) — nunca o inverso.

---

## 2. Regras de Modelagem de Domínio (DDD)

8. **Use Linguagem Onipresente:** Nomeie entidades, serviços, eventos, rotas e arquivos com os termos exatos do domínio de negócio. **Rejeite** nomes genéricos (`Manager`, `Helper`, `Processor`, `Data`).
9. **Delimite Contextos (*Bounded Contexts*):** Defina fronteiras explícitas entre subdomínios e traduza dados na borda via DTOs/Anti-Corruption Layer. **Rejeite** compartilhamento direto de tabelas ou entidades internas entre contextos distintos.
10. **Separe Entidades de Objetos de Valor:** Use *Entities* apenas quando houver identidade contínua no tempo; use *Value Objects* imutáveis (ex.: `Email`, `Money`, `CPF`) para validação e encapsulamento de invariantes.
11. **Proteja invariantes via Agregados:** Permita mutação de objetos internos apenas pela raiz do agregado (*Aggregate Root*). **Rejeite** acesso direto a repositórios de sub-entidades fora da raiz.
12. **Aplique CQS e pré-condições explícitas:** Exija que consultas nunca mutem estado e que toda operação de domínio valide pré-condições na entrada com exceção explícita; **rejeite** métodos de consulta com efeitos colaterais.

---

## 3. Critérios de Decisão para Padrões de Projeto (GoF)

- **Programe para interface, não para implementação.** Favoreça composição sobre herança.
- **Use `Strategy`** quando houver 2 ou mais variações reais de algoritmo selecionáveis em runtime (não para 1 caso).
- **Use `Adapter` / `Facade`** para encapsular bibliotecas externas, SDKs ou sistemas legados.
- **Use `Factory`** apenas quando a criação da entidade/agregado exigir >= 2 colaboradores ou validação cruzada entre campos.
- **Use `Repository`** exclusivamente para persistência/consulta de raízes de agregado.
- **Rejeite** qualquer padrão GoF aplicado sem variação concreta atual (*over-engineering*).

---

## 4. Regras de Especificação e Requisitos (`docs/SPEC.md`)

Toda mudança que adicione ou altere >= 2 módulos, contratos públicos ou modelo de dados **exige** `docs/SPEC.md` aprovado antes do código, contendo obrigatoriamente:
- **Contexto e Necessidade de Negócio:** problema real que justifica a mudança.
- **Escopo e Não-Escopo:** fronteira explícita do que entra e do que fica fora.
- **Requisitos Funcionais (RF) e Não Funcionais (RNF):** mensuráveis (latência, segurança, limites, disponibilidade).
- **Diagrama de Componentes e Fronteiras:** módulos, direções de dependência e contratos de entrada/saída.
- **Modelo de Dados e Invariantes:** entidades, objetos de valor, erros de domínio esperados.
- **ADRs (Decisões e Trade-offs):** decisão escolhida, alternativas descartadas e consequências.
- **Critérios de Aceite Testáveis:** cada requisito mapeável diretamente para casos de teste automatizados.

---

## 5. Critérios de Decisão Arquitetural (Pressman + Clean Architecture)

| Cenário | Decisão Obrigatória | Rejeitar |
| :--- | :--- | :--- |
| Novo componente externo (API, fila, banco) | Criar porta (interface) no domínio/aplicação e adaptador na borda | Importar SDK/driver diretamente em casos de uso |
| Regra de negócio usada em 2+ fluxos | Centralizar em Entidade, Value Object ou Domain Service | Duplicar lógica em controllers ou scripts |
| Mudança de requisito em execução | Atualizar `docs/SPEC.md` e ADR antes de alterar código | Alterar contrato silenciosamente no código |
| Crescimento de complexidade em módulo | Extrair subdomínio com fronteira explícita e contrato DTO | Criar dependência circular entre módulos |
| Escolha de tecnologia/biblioteca | Validar RNF (latência, segurança, manutenção) e registrar ADR | Adotar framework por moda sem RNF |

---

## 6. Antipadrões Proibidos (Bloqueiam Aprovação)

- ❌ **Big Ball of Mud / God Service:** módulo central que concentra múltiplos domínios ou regras desconexas.
- ❌ **Modelo Anêmico:** entidades reduzidas a bolsas de getters/setters com toda regra espalhada em serviços procedurais.
- ❌ **Vazamento de Persistência:** retornar modelos de ORM/banco diretamente na API ou acoplar domínio a annotations de tabela.
- ❌ **Arquitetura Especulativa:** microsserviços, mensageria distribuída ou abstrações genéricas sem RNF comprovado.
- ❌ **Requisitos Ambíguos:** termos vagos como *"rápido"*, *"seguro"* ou *"escalável"* sem métrica verificável.
- ❌ **Acoplamento Temporal Oculto:** exigir que métodos sejam chamados em ordem secreta sem impor isso pelo tipo/contrato.

---

## 7. Checklist de Saída do `architect`

- [ ] `docs/SPEC.md` existe e contém Escopo, Não-Escopo, RF/RNF, Contratos, Invariantes, ADRs e Critérios de Aceite.
- [ ] Nenhuma regra de negócio depende de framework, HTTP, CLI ou banco de dados.
- [ ] Fronteiras de domínio (entidades, VOs, agregados, portas) estão nomeadas em Linguagem Onipresente.
- [ ] Nenhum ciclo de dependência ou padrão GoF especulativo foi introduzido.
- [ ] Todos os requisitos possuem critérios verificáveis que o `qa-engineer` pode converter em testes.
- [ ] Escrita do `architect` permaneceu estritamente dentro de `docs/`.

---

## Fontes de Referência

- `01_Arquitetura/arquitetura-limpa-robert-martin-portugues-br.pdf` — *Arquitetura Limpa* (Robert C. Martin)
- `01_Arquitetura/Domain-Driven Design Referência - Sumário de Padrões e Definições - Autor (Eric Evans).pdf` — *DDD Referência* (Eric Evans)
- `01_Arquitetura/padroes-de-projetos.pdf` — *Padrões de Projetos* (Gamma, Helm, Johnson, Vlissides — GoF)
- `01_Arquitetura/engenharia-de-requisitos-software-orientado-ao-negocio.pdf` — *Engenharia de Requisitos*
- `01_Arquitetura/engenharia-de-software-pressman-9-edicao-portugues.pdf` — *Engenharia de Software, 9ª ed.* (Roger S. Pressman)
