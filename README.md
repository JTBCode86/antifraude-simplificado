# Antifraude simplificado

[![Testes](https://github.com/JTBCode86/antifraude-simplificado/actions/workflows/testes.yml/badge.svg?branch=main)](https://github.com/JTBCode86/antifraude-simplificado/actions/workflows/testes.yml)
[![Meta de cobertura JaCoCo: 95%](https://img.shields.io/badge/JaCoCo-meta%20de%20cobertura%2095%25-brightgreen)](#testes-automatizados)
[![Release atual](https://img.shields.io/github/v/release/JTBCode86/antifraude-simplificado)](https://github.com/JTBCode86/antifraude-simplificado/releases/latest)

Projeto didático individual para demonstrar um portal web com BFF, dois microserviços Spring Boot, bancos isolados, RabbitMQ, Kafka e Redis. A regra de análise é fictícia e serve apenas para demonstrar o fluxo; não deve ser usada para decisões financeiras reais.

O projeto não está pronto para produção. As melhorias necessárias estão descritas nos [próximos passos](#proximos-passos).

## 🧭 Navegação rápida

- [Arquitetura](#arquitetura)
- [Aplicações](#aplicacoes)
- [Demo](#demo)
- [Requisitos](#requisitos)
- [Como executar](#como-executar)
- [Imagens publicadas](#imagens-publicadas)
- [Testes](#testes-automatizados)
- [Trade-offs](#trade-offs)
- [ADRs](#adrs)
- [Uso de IA](#uso-de-ia)

<a id="arquitetura"></a>
## 🏗️ Arquitetura

**Diagrama editável:** [Abrir arquitetura no draw.io](docs/arquitetura-antifraude.drawio)

![Diagrama da arquitetura e do fluxo de informações, incluindo retry e DLQ](docs/assets/fluxo-informacoes.png)

<details>
<summary>Assistir à animação do fluxo de informações</summary>

![Animação do fluxo de informações com setas, legendas e caminho de falha até a DLQ](docs/assets/fluxo-informacoes.gif)
</details>

<details>
<summary>Ver diagrama Mermaid</summary>

```mermaid
flowchart LR
    Cliente["Banca / navegador"] -->|"Portal web :8080"| P["Portal BFF"]
    P -->|"REST: criar / aprovar / rejeitar REVIEW"| T["Servico de Transacoes"]
    T -->|"grava / atualiza status"| DB1["Banco de transacoes (PostgreSQL)"]
    T -->|"TransacaoRecebida"| Q["RabbitMQ"]
    Q --> A["Servico de Analise"]
    Q -.->|"falha apos tentativas"| DLQ["Fila de mensagens com falha (DLQ)"]
    A -->|"cache miss / novo resultado"| DB2["Banco de analises (PostgreSQL)"]
    A -->|"AnalysisCompleted apos commit"| K["Kafka: analysis.completed"]
    K -->|"Atualiza status no banco proprio"| T
    P -->|"REST: consulta analise"| A
    P -.->|"eventos recentes"| K
    P -.->|"health / idempotencia"| Q
    P -.->|"health / cache"| C
    A -->|"consulta / preenche resultados encontrados"| C["Cache Redis (TTL 5 min)"]
```
</details>

O navegador acessa apenas o **Portal BFF**; o portal agrega as APIs dos microserviços e oferece verificações de saúde e operações guiadas de demonstração. O BFF não lê diretamente os bancos dos serviços. Cada microserviço é dono do seu banco. O Serviço de Transações grava e publica uma mensagem no RabbitMQ; o Serviço de Análise consome a fila, grava o resultado e publica `AnalysisCompleted` no tópico Kafka `analysis.completed`. O Serviço de Transações também consome esse tópico para atualizar seu estado local. RabbitMQ distribui o trabalho de análise; Kafka transporta o resultado. O consumidor RabbitMQ usa o ID da transação como chave única, então uma entrega repetida não cria outra análise nem publica outro resultado. A entrega da fila é **pelo menos uma vez**: uma mensagem pode ser recebida novamente.

Em caso de falha no processamento, o Serviço de Análise faz até três tentativas, com esperas de 1 e 2 segundos. Após esgotá-las, o RabbitMQ encaminha a mensagem à DLQ para inspeção manual.

Quando a análise fica `REVIEW`, o operador pode aprovar ou rejeitar pelo portal. O Serviço de Transações registra a decisão, o responsável e a justificativa separadamente do resultado automático. Ao consumir `AnalysisCompleted`, ele atualiza o status no próprio PostgreSQL.

No GET de análise, o Serviço de Análise consulta o Redis; em caso de cache miss, consulta o PostgreSQL. Somente resultados encontrados são armazenados no cache, com TTL de cinco minutos; resultados ausentes não são cacheados.

### Ciclo de vida da transação

| Etapa | O que acontece |
|---|---|
| Recebimento | O Serviço de Transações persiste a transação como `RECEIVED` e publica `TransactionReceived` no RabbitMQ. |
| Análise | O Serviço de Análise consome a mensagem, persiste o resultado e publica `AnalysisCompleted` no Kafka após o commit. |
| Atualização | O Serviço de Transações consome o evento, muda o status para `ANALYZED` e registra `analysisStatus` (`APPROVED` ou `REVIEW`) no próprio banco. |
| Revisão manual | Para `REVIEW`, o operador aprova ou rejeita pelo portal. A decisão, o responsável e a justificativa ficam registrados separadamente do resultado automático. |

<a id="aplicacoes"></a>
## 🧩 Aplicações

| Aplicação | Responsabilidade | Documentação |
|---|---|---|
| **Portal web / BFF** | Página Sobre, visão geral e operações da banca, além de uma página dedicada à saúde, eventos Kafka e cache Redis. | [Ver README](portal-service/README.md) |
| **Serviço de Transações** | Registra transações, publica no RabbitMQ, acompanha análises e registra decisões manuais de revisão. | [Ver README](transaction-service/README.md) |
| **Serviço de Análise** | Analisa transações, consulta o Redis e publica resultados no Kafka. | [Ver README](analysis-service/README.md) |

<a id="demo"></a>
## 🎬 Demo

A navegação e as animações abaixo apresentam a página Sobre, as operações do portal e a observabilidade, incluindo a saúde agrupada por aplicações e infraestrutura.

### Roteiro rápido

1. [Inicie os serviços](#como-executar) e abra o [Portal](http://localhost:8080).
2. Acesse **Sobre** para conhecer o objetivo e o contexto educacional do projeto; depois, acompanhe as operações em **Visão geral**.
3. Crie uma transação de `R$ 125,00` e acompanhe o resultado automático `APPROVED`.
4. Crie uma transação de `R$ 1.700,00`; quando ficar `REVIEW`, aprove ou rejeite e confirme que a decisão manual não substitui o resultado automático.
5. Execute o teste guiado de **idempotência** e confirme que as mensagens repetidas geram uma única análise.
6. Abra **Observabilidade** para consultar a saúde dos serviços, os eventos Kafka e as estatísticas do Redis.

### ℹ️ Sobre

![Demonstração da página Sobre, com o objetivo educacional, o contexto e o fluxo do projeto](docs/assets/sobre.gif)

### ✅ Aprovação automática

![Demonstração da aprovação automática de uma transação](docs/assets/aprovacao-automatica.gif)

**Dados de entrada:** estabelecimento `Loja - Demo`; valor `R$ 125,00`.

### 🔎 Revisão manual

![Demonstração da revisão manual de uma transação](docs/assets/aprovacao-manual.gif)

**Dados de entrada:** estabelecimento `Loja-Demo-Captura`; valor `R$ 1.700,00`.

**Decisão manual:** aprovar; responsável `Demo`; justificativa `Aprovação de demonstração`.

### 🔁 Idempotência

![Demonstração do teste de idempotência](docs/assets/idempotencia.gif)

**Dados de entrada:** estabelecimento `Demo - Idempotência`; valor `R$ 400,00`. O teste publica duas mensagens repetidas e confirma uma análise (`APPROVED`).

### 📊 Observabilidade

![Demonstração do resumo de saúde dos serviços e da infraestrutura, eventos Kafka e cache Redis](docs/assets/observabilidade.gif)

**Entrada:** nenhuma nova transação. A página agrupa as verificações de saúde por aplicações e infraestrutura e mostra o estado do Redis e os eventos Kafka produzidos pelos testes anteriores.

<a id="requisitos"></a>
## 📋 Requisitos

- Docker Desktop em execução com suporte a containers Linux.
- Docker Compose v2 (`docker compose`).
- O projeto usa Java 17 dentro das imagens; não é necessário substituir o Java 8 instalado na máquina.

<a id="como-executar"></a>
## 🚀 Como executar

Na pasta `antifraude-simplificado`, execute:

```powershell
docker compose up --build
```

Aguarde os serviços ficarem prontos. Endpoints e ferramentas locais:

**Atualização de uma instalação anterior:** os argumentos da fila `transactions.queue` mudaram para incluir a DLQ. Se um volume RabbitMQ antigo ainda contiver essa fila, o broker não aceita alterar seus argumentos na nova declaração. Antes de recriar somente essa fila pelo painel RabbitMQ, pare os serviços da aplicação, mantenha o RabbitMQ ativo e processe ou preserve as mensagens pendentes: apagar a fila as descarta. Não apague os volumes dos bancos para resolver esse conflito.

| Componente | Endereço |
|---|---|
| Portal web (único endereço necessário para a apresentação) | http://localhost:8080 |
| API do Serviço de Transações (diagnóstico local) | http://localhost:8081 |
| Serviço de Análise | http://localhost:8082 |
| Painel RabbitMQ | http://localhost:15672 (app / app) |
| Kafka (broker local) | localhost:9092 |
| Redis | localhost:6379 |
| Banco de transações | localhost:5433 |
| Banco de análises | localhost:5434 |

### 🔧 Problemas comuns

**O portal não abre em `http://localhost:8080`:** confirme que o Docker Desktop está em execução e verifique o estado dos containers e os logs:

```powershell
docker compose ps
docker compose logs --tail=100
```

Se algum serviço ainda estiver iniciando, aguarde e consulte os logs para identificar erros antes de tentar novamente.

**A consulta de análise retorna `404`:** o processamento é assíncrono. Aguarde a mensagem ser consumida pelo Serviço de Análise e repita a consulta; o status da transação pode ser acompanhado em `/api/transacoes/{id}/status`.

**A inicialização informa que uma porta já está em uso:** encerre o processo ou container que está ocupando a porta indicada e inicie o Compose novamente. Consulte a tabela acima para os endereços usados pelo projeto. Evite `docker compose down -v` para esse diagnóstico, pois esse comando apaga os dados persistidos.

<a id="imagens-publicadas"></a>
## 📦 Imagens no GitHub Packages

O workflow **Publicar imagens** publica as três aplicações no GitHub Container Registry quando um release é publicado ou por execução manual. As imagens usam a tag Git do release, por exemplo `v0.1.0`, e são construídas a partir do código dessa tag. São aceitas tags como `v0.1.0` e `v0.1.0-beta.1`, sem metadados `+build`. Uma execução com tag inválida ou inexistente falha.

Para publicar uma tag já existente, como `v0.1.0`, após integrar o workflow à branch padrão: em **Actions → Publicar imagens → Run workflow**, escolha a branch padrão e informe a tag no campo solicitado. O workflow usa o `GITHUB_TOKEN` e não precisa de um token pessoal. Cada imagem é publicada separadamente; confira os três jobs caso alguma publicação falhe.

Na primeira publicação, o GitHub cria os pacotes privados por padrão. Para disponibilizá-los publicamente, ajuste a visibilidade de cada pacote em **Package settings → Change visibility**. Depois disso, é possível baixá-los sem autenticação:

```powershell
docker pull ghcr.io/jtbcode86/antifraude-transaction-service:v0.1.0
docker pull ghcr.io/jtbcode86/antifraude-analysis-service:v0.1.0
docker pull ghcr.io/jtbcode86/antifraude-portal-service:v0.1.0
```

O Compose acima continua construindo as imagens localmente; baixar as imagens não altera sua configuração. A tag Git e as tags das imagens não alteram a versão Maven, que permanece `0.1.0-SNAPSHOT`.

<a id="testes-automatizados"></a>
## 🧪 Testes automatizados

Os testes automatizados usam JUnit 5 e Mockito e cobrem os três módulos, incluindo decisões manuais, idempotência, análise, publicação de eventos e cache: a segunda leitura usa o cache e resultados inexistentes não são armazenados. O JaCoCo mede a cobertura de linhas em cada módulo e o build falha se algum ficar abaixo de 95%.

O GitHub Actions executa `mvn verify` com Java 17 em cada push e pull request e aplica a meta mínima de 95% de cobertura de linhas em cada módulo. O selo JaCoCo no início deste README indica essa meta mínima, não o percentual medido. O envio dos relatórios ao Codecov é não bloqueante e requer o secret `CODECOV_TOKEN`; sem ele, o upload é rejeitado e o Codecov não consegue exibir a cobertura medida. Em trabalhos separados, executa o teste de integração com um RabbitMQ temporário e constrói as imagens Docker dos três serviços, sem publicá-las.

Os builds Docker usam cache do GitHub Actions separado por serviço. As dependências Maven são preparadas em uma camada anterior ao código para permitir seu reaproveitamento; alterações nos arquivos `pom.xml` ou a ausência do cache podem exigir novos downloads.

O contrato da mensagem `TransactionReceived` é verificado nos dois serviços contra um [exemplo JSON compartilhado](docs/contracts/transaction-received.json): o produtor deve publicar os campos esperados e o consumidor deve interpretá-los corretamente. Esses testes não iniciam o RabbitMQ nem verificam a integração real entre os serviços.

Para falhas no consumidor RabbitMQ, há até três tentativas, com espera de 1 e depois 2 segundos. Após esgotá-las, a mensagem é encaminhada à fila `transactions.queue.dlq`, para inspeção manual. O teste de integração opcional `RabbitRetryIntegrationTest` usa um RabbitMQ isolado e verifica a recuperação de uma falha temporária e o envio à DLQ. Ele só é executado com `RUN_RABBIT_INTEGRATION=true` e conexão RabbitMQ configurada; não use um broker com dados de produção, pois o teste esvazia suas filas de teste.

Para executá-los sem instalar Java ou Maven na máquina, abra o PowerShell na pasta do projeto:

```powershell
docker run --rm `
  --mount "type=bind,source=$($PWD.Path),target=/workspace" `
  --workdir /workspace `
  maven:3.9.9-eclipse-temurin-17 `
  mvn -B verify
```

Uma saída com `BUILD SUCCESS`, sem falhas ou erros nos módulos, indica que os testes passaram e atingiram a meta mínima de cobertura. Os relatórios HTML ficam em `*/target/site/jacoco/index.html`.

Para executar também o teste de integração de retry e DLQ, crie um RabbitMQ temporário isolado:

```powershell
docker run --rm -d --name antifraude-teste-retry rabbitmq:3.13-management
docker exec antifraude-teste-retry rabbitmq-diagnostics -q ping
```

Após o comando informar `Ping succeeded`, execute o teste na pasta do projeto:

```powershell
docker run --rm --network container:antifraude-teste-retry `
  -e RUN_RABBIT_INTEGRATION=true `
  --mount "type=bind,source=$($PWD.Path),target=/workspace" `
  --workdir /workspace `
  maven:3.9.9-eclipse-temurin-17 `
  mvn -B -pl analysis-service -Dtest=RabbitRetryIntegrationTest test
```

Depois, remova o broker temporário com `docker stop antifraude-teste-retry`. O teste não altera as filas nem os volumes do Compose.

### 🔎 API do portal (diagnóstico opcional)

Para a apresentação, use apenas a interface em [http://localhost:8080](http://localhost:8080); os exemplos de API a seguir são diagnósticos opcionais e não são necessários para operar o sistema. A página principal cria e acompanha as 100 transações mais recentes e exibe gráficos. A opção **Observabilidade** no menu abre a página separada com saúde dos serviços e dependências, eventos Kafka e informações do Redis.

Crie uma transação:

```powershell
$resposta = Invoke-RestMethod -Method Post `
  -Uri http://localhost:8080/api/transacoes `
  -ContentType 'application/json' `
  -Body '{"valor":125.50,"estabelecimento":"Loja exemplo"}'
$resposta
```

O serviço responde com o ID e o estado `RECEIVED`. A análise é assíncrona; consulte o resultado com esse ID:

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/api/analises/$($resposta.id)"
```

Se a resposta ainda for `404`, aguarde a mensagem ser processada e tente novamente. Valores acima de 1.000 recebem o resultado didático `REVIEW`; os demais recebem `APPROVED`.

Para acompanhar o processamento usando o estado persistido pelo Serviço de Transações:

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/api/transacoes/$($resposta.id)/status"
```

Inicialmente, `status` será `RECEIVED`. Após consumir o evento de conclusão pelo Kafka, passa a `ANALYZED` e inclui `analysisStatus` (`APPROVED` ou `REVIEW`) e o motivo. Como o fluxo é assíncrono, repita a consulta se o resultado ainda não estiver disponível.

No portal, **Executar teste de idempotência** cria uma transação, publica novamente a mesma mensagem duas vezes e confirma que há uma única análise. A página **Observabilidade** reúne saúde dos serviços e dependências, eventos recentes do Kafka e estado e uso do cache Redis. Não é necessário abrir os painéis de infraestrutura durante a apresentação.

Transações com análise `REVIEW` oferecem ações **Aprovar** e **Rejeitar**. A decisão manual, responsável e justificativa são registradas separadamente do resultado automático, que permanece preservado. Este fluxo não tem autenticação: o nome do responsável é informado pelo operador e serve apenas à demonstração local.

Para parar os serviços:

```powershell
docker compose down
```

Para apagar também os volumes do projeto, incluindo dados dos bancos, mensagens do RabbitMQ e dados do Kafka (ação destrutiva):

```powershell
docker compose down -v
```

<a id="trade-offs"></a>
## ⚖️ Trade-offs e limitações atuais

As escolhas abaixo privilegiam um projeto didático executável localmente; elas não representam uma configuração pronta para produção.

| Escolha | Benefício | Custo ou limitação |
|---|---|---|
| Portal BFF separado dos microserviços | Dá à banca uma interface única e mantém o portal isolado das APIs internas e dos bancos. | É mais um serviço para executar e manter; não há autenticação ou autorização e ele deve permanecer restrito ao ambiente local. |
| Dois microserviços com bancos próprios | Responsabilidades e propriedade dos dados ficam claras. | Há mais componentes para iniciar e manter; a comunicação entre serviços é eventual, então a análise não fica disponível imediatamente. |
| RabbitMQ para o trabalho e Kafka para os resultados | Cada broker demonstra um papel diferente no fluxo. | Operar dois brokers aumenta a complexidade. A gravação no PostgreSQL e a publicação do evento não são atômicas; uma falha pode deixar o evento pendente ou ausente. |
| Entrega pelo menos uma vez, idempotência e DLQ | Reentregas não criam análises duplicadas; falhas persistentes são encaminhadas para inspeção. | O retry ocupa o consumidor durante as esperas; não há alerta nem reprocessamento automático da DLQ, e a transferência pela fila clássica não é garantida em toda falha do broker. |
| Cache Redis com TTL de cinco minutos | Consultas repetidas podem evitar leituras ao PostgreSQL. | Redis é uma dependência adicional; sem invalidação, um resultado pode ficar desatualizado até o TTL expirar. |
| Painel com polling a cada quatro segundos | A interface é simples e acompanha o estado sem conexão persistente. | Há atraso entre atualizações e requisições periódicas. Tabela e gráficos usam somente as 100 transações mais recentes; o gráfico temporal as agrupa em intervalos de quatro horas. |
| Decisão manual para análises `REVIEW` | Permite demonstrar uma revisão humana sem apagar a classificação automática. | Não há autenticação nem identidade verificada do operador; responsável e justificativa são informados pelo usuário. |
| Docker Compose local, broker único e credenciais demonstrativas | Fácil de executar e reproduzir para a apresentação. | Não há alta disponibilidade, autenticação da API nem configuração de produção; não exponha o ambiente à internet. |

<a id="proximos-passos"></a>
## 🛣️ Próximos passos para evolução

Em ordem sugerida:

1. **Garantir publicação confiável de eventos:** implementar o padrão Outbox nos pontos de publicação de `TransactionReceived` e `AnalysisCompleted`, evitando divergência entre commits nos bancos e mensagens nos brokers.
2. **Evoluir a recuperação de falhas:** adicionar visibilidade, alertas e um procedimento de reprocessamento seguro para mensagens na DLQ.
3. **Evoluir listagem e gráficos:** adicionar paginação e filtros no endpoint de transações; mover as agregações dos gráficos para consultas no backend para que não fiquem limitadas às 100 transações recentes.
4. **Melhorar observabilidade e validação:** incluir métricas, logs estruturados e correlação de IDs; ampliar os testes de integração para outros fluxos e dependências.
5. **Preparar para uso fora do ambiente local:** adicionar autenticação e autorização no portal e nas decisões manuais, gerir segredos fora do Compose, habilitar TLS, backups e redundância para bancos e brokers.

Esses itens são propostas futuras, não recursos implementados atualmente.

<a id="adrs"></a>
## 🧾 Decisões arquiteturais (ADRs)

- [ADR-001: divisão dos serviços e bancos](docs/adr/ADR-001-servicos-e-bancos.md)
- [ADR-002: RabbitMQ, entrega e idempotência](docs/adr/ADR-002-fila-e-idempotencia.md)
- [ADR-003: cache Redis](docs/adr/ADR-003-cache.md)
- [ADR-004: tópico Kafka de resultados](docs/adr/ADR-004-topico-kafka.md)

O perfil de execução deste projeto é **A (com Docker)**. Os ADRs registram o contexto, as alternativas e as consequências das decisões adotadas.

<a id="uso-de-ia"></a>
## 🤖 Uso de IA

Ferramentas de IA generativa, incluindo o GitHub Copilot, foram usadas como apoio ao desenvolvimento e à documentação, inclusive na evolução do painel de observabilidade. O projeto foi conferido com `mvn -B test`, execução em Docker Compose a partir de volumes vazios e testes dos fluxos de aprovação automática, revisão manual, idempotência, Kafka, Redis e saúde dos serviços. O autor é responsável por revisar e compreender o código, as decisões e os resultados antes da entrega.
