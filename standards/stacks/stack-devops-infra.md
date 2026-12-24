# Stack Module — DevOps & Infraestrutura

> **Status:** Placeholder — preencher após destilação de `07_Stacks_Sob_Demanda/devops-infra/` (*Manual de Administração de Sistemas Linux*, *The Linux Command Line*).  
> **Agente:** `developer` *(carregado sob demanda)*

## Diretrizes Iniciais
- Infraestrutura reproduzível e idempotente, menor privilégio em permissões e usuários de serviço.
- Scripts shell defensivos (`set -euo pipefail`), logs estruturados e healthchecks claros.
- Nunca embutir credenciais em imagens, scripts ou pipelines CI/CD.
