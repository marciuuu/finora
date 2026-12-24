---
name: write-tests
description: Projeta, escreve e executa testes automatizados (TDD / unidade / integração / regressão) seguindo standards/06-qa-and-testing.md.
---

# Skill: `write-tests`

## Quando Usar
Ao implementar uma nova feature (TDD), validar critérios de aceite de `docs/SPEC.md` ou criar teste de regressão para um bug.

## Passos
1. Leia `standards/06-qa-and-testing.md` e `docs/SPEC.md`.
2. Identifique o runner de testes do projeto e os contratos públicos sob teste.
3. Liste os cenários obrigatórios:
   - Caminho feliz (*happy path*)
   - Valores de fronteira (`0`, negativo, vazio, máximo, `null`/ausente)
   - Entradas inválidas e erros esperados
   - Regressões conhecidas
4. Escreva testes independentes, rápidos e determinísticos no padrão **AAA (Arrange, Act, Assert)** e princípios **FIRST**.
5. Execute a suíte completa de testes e confirme 100% de aprovação sem testes ignorados (`skip`) ou intermitentes.
