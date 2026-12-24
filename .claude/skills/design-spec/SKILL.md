---
name: design-spec
description: Cria ou atualiza docs/SPEC.md seguindo standards/01-architecture.md antes de qualquer implementação não trivial.
---

# Skill: `design-spec`

## Quando Usar
Antes de implementar uma nova feature, módulo, API ou mudança arquitetural relevante.

## Passos
1. Leia `standards/01-architecture.md` e verifique se já existe `docs/SPEC.md`.
2. Colete o contexto do repositório (estrutura, stack, convenções existentes).
3. **Descoberta obrigatória ("Grill-me"):** antes de escrever ou alterar `docs/SPEC.md`, faça de **5 a 8 perguntas objetivas** ao usuário cobrindo lacunas de requisito, restrições técnicas, casos de borda e escopo negativo (o que NÃO entra). Aguarde as respostas (ou autorização explícita para assumir padrões) antes de prosseguir.
4. Redija ou atualize `docs/SPEC.md` contendo obrigatoriamente:
   - **Contexto e Objetivo**
   - **Escopo e Não-Escopo**
   - **Requisitos Funcionais (RF) e Não Funcionais (RNF)**
   - **Arquitetura e Fronteiras** (diagrama Mermaid/ASCII + responsabilidades)
   - **Contratos e Modelo de Dados** (entradas, saídas, invariantes, erros)
   - **Decisões e Trade-offs (ADRs)**
   - **Critérios de Aceite** (verificáveis por testes automatizados)
5. Revise com o checklist de saída de `standards/01-architecture.md` antes de finalizar.
