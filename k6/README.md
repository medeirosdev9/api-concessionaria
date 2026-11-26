# Testes de carga

Documentação técnica dos testes de carga da API Concessionária, implementados com [Grafana k6](https://grafana.com/docs/k6/). Os testes automatizados estão documentados em [docs/TESTES.md](../docs/TESTES.md).

## Sumário

- [Cenários](#cenários)
- [Fluxo do usuário virtual](#fluxo-do-usuário-virtual)
- [Checks e thresholds](#checks-e-thresholds)
- [Isolamento e preparação dos dados](#isolamento-e-preparação-dos-dados)
- [Segurança da execução](#segurança-da-execução)
- [Como reproduzir](#como-reproduzir)
- [Metodologia das métricas](#metodologia-das-métricas)
- [Resultados](#resultados)
- [Análise](#análise)
- [Limitações](#limitações)
- [Melhorias futuras](#melhorias-futuras)
- [Evidências](#evidências)

## Estrutura

```text
k6/
├── smoke-test.js               Smoke Test
├── average-load-test.js        Average Load Test
├── stress-test.js              Stress Test
├── shared/
│   ├── config.js               URL base (somente local), constantes e montagem das opções
│   ├── dados.js                placas únicas e veículos fictícios
│   └── operacoes.js            requisições, checks, métricas, fluxo, preparação e limpeza
├── ferramentas/                utilitários de execução para Windows (PowerShell)
│   ├── executar-teste.ps1      executa um cenário em condições padronizadas
│   ├── monitorar-recursos.ps1  registra CPU e memória durante o teste
│   ├── comparar-resultados.ps1 gera as tabelas comparativas a partir dos JSONs
│   └── anonimizar-relatorio.ps1 remove o caminho local do script dos relatórios HTML
└── resultados/                 evidências das execuções
```

Os três scripts compartilham o mesmo fluxo, os mesmos dados iniciais e a mesma pausa entre iterações; mudam apenas o perfil de carga e os thresholds. Os scripts do k6 não dependem da pasta `ferramentas/`.

## Cenários

| | Smoke | Average Load | Stress |
|---|---|---|---|
| Objetivo | Validar o script e a API sob carga mínima antes dos testes intensos | Avaliar o comportamento sob uma carga normal simulada | Avaliar o comportamento sob carga muito superior à normal e observar degradação |
| Executor | `constant-vus` | `ramping-vus` | `ramping-vus` |
| Estágios | 1 VU por 30 s | 30 s → 20 VUs; 2 min em 20; 30 s → 0 | 30 s → 20; 30 s em 20; 30 s → 50; 30 s em 50; 30 s → 100; 90 s em 100; 60 s → 0 |
| Duração | 30 s | 3 min | 5 min |
| VUs máximos | 1 | 20 | 100 |

### Justificativa dos parâmetros

- **Smoke (1 VU, 30 s):** o suficiente para executar o fluxo completo cerca de 30 vezes e confirmar que todos os endpoints e checks funcionam, com carga desprezível.
- **Average Load (20 VUs):** 20 usuários simultâneos é uma **hipótese de carga normal**, não uma demanda medida: representa uma concessionária com cerca de 20 pessoas (vendedores e atendentes) usando o sistema ao mesmo tempo. Com 1 s de pausa, isso equivale a cerca de 100 requisições por segundo. As rampas de 30 s evitam picos artificiais.
- **Stress (até 100 VUs):** patamares de 1x, 2,5x e 5x a carga normal, para observar se e quando a latência ou as falhas aumentam. Os thresholds são mais tolerantes porque o objetivo é medir a degradação, não exigir o desempenho nominal. A carga é limitada a 100 VUs para não comprometer a estabilidade da máquina de teste.
- **Pausa de 1 s:** representa o intervalo entre ações de um usuário e é idêntica nos três cenários, o que permite comparar a vazão.

## Fluxo do usuário virtual

Cada iteração executa 6 requisições e depois aguarda 1 s:

| # | Operação | Endpoint | Tag `operacao` |
|---|---|---|---|
| 1 | Cadastrar um veículo próprio | `POST /api/veiculos` | `cadastrar` |
| 2 | Listar o estoque | `GET /api/veiculos` | `listar` |
| 3 | Consultar o veículo cadastrado | `GET /api/veiculos/{id}` | `buscar` |
| 4 | Consultar um veículo inicial (somente leitura) | `GET /api/veiculos/{id}` | `buscar_inicial` |
| 5 | Atualizar o veículo cadastrado | `PUT /api/veiculos/{id}` | `atualizar` |
| 6 | Excluir o veículo cadastrado | `DELETE /api/veiculos/{id}` | `excluir` |

**Distribuição:** 50% leitura (1 listagem e 2 consultas) e 50% escrita (cadastro, atualização e exclusão). O fluxo representa o ciclo de vida completo de um veículo no estoque e exercita todos os endpoints em cada iteração, permitindo comparar a latência de cada um entre os cenários.

**Tags estáveis:** as URLs com ID usam o nome fixo `/api/veiculos/{id}` na tag `name`, evitando alta cardinalidade nas métricas.

**Tratamento de falhas:**

- Se o cadastro falhar, a iteração é interrompida (`fluxos_interrompidos`) para não gerar requisições inválidas em sequência.
- Após um cadastro bem-sucedido, a exclusão é sempre tentada, mesmo que operações intermediárias falhem.
- Falhas HTTP (status inesperado, métrica `falhas_http`) são contabilizadas separadamente das falhas funcionais (status correto com conteúdo incorreto, métrica `falhas_funcionais`).
- Cada VU registra no máximo 3 mensagens de falha, evitando logs excessivos.

## Checks e thresholds

| Operação | Checks |
|---|---|
| Cadastrar | status `201`; ID inteiro positivo; `Location` terminando em `/api/veiculos/{id}`; placa gravada |
| Listar | status `200`; lista com pelo menos os 50 veículos iniciais |
| Buscar / buscar inicial | status `200`; ID e placa esperados |
| Atualizar | status `200`; status, cor e quilometragem atualizados |
| Excluir | status `204`; resposta sem corpo |

| Threshold (carga principal) | Smoke | Average Load | Stress |
|---|---|---|---|
| `http_req_duration{fase:carga}` | `p(95)<500` | `p(95)<500` | `p(95)<1000` |
| `http_req_failed{fase:carga}` | `rate<0.01` | `rate<0.01` | `rate<0.05` |
| `checks{fase:carga}` | `rate>0.99` | `rate>0.99` | `rate>0.95` |
| Interrupção de segurança (`abortOnFail`, após 30 s) | — | — | `p(95)<5000` e `rate<0.30` |

## Isolamento e preparação dos dados

**Isolamento entre usuários virtuais**

- Cada VU atualiza e exclui apenas o veículo que criou na própria iteração; os veículos iniciais são somente lidos.
- A placa de cada cadastro é derivada de forma determinística e bijetiva do par (ID do VU no teste, número da iteração). Cada VU ocupa uma faixa exclusiva de 200.000 números, convertida em uma placa Mercosul válida (`LLL9X99`). A unicidade não depende de números aleatórios.
- As placas da carga usam o prefixo `K` e as dos veículos iniciais o prefixo `S`, o que impede colisões entre eles. Uma verificação com 40.050 placas (100 VUs × 400 iterações + 50 iniciais) resultou em todas únicas e válidas.
- Como cada veículo criado é excluído na mesma iteração, o banco permanece entre 50 e 50 + VUs registros.

**Preparação, aquecimento e limpeza** (idênticos nos três cenários)

1. O `setup()` exige o banco vazio, garantindo o mesmo estado inicial; por isso a API deve ser reiniciada antes de cada cenário.
2. Cadastro de **50 veículos iniciais**, com status distribuídos entre `DISPONIVEL`, `RESERVADO` e `VENDIDO`.
3. **Aquecimento** com 40 requisições `GET`.
4. O `teardown()` remove os veículos iniciais e eventuais veículos de carga remanescentes e informa quantos registros restaram. Em todas as execuções registradas, restaram **0 registros**.

## Segurança da execução

- **Somente alvo local:** `shared/config.js` aceita apenas `http://localhost`, `http://127.0.0.1` e `http://[::1]`, com porta opcional. Qualquer outro valor de `BASE_URL` (domínios externos, IPs de rede, HTTPS, credenciais na URL, caminhos) interrompe o teste na inicialização, antes de qualquer requisição.
- **Sem comunicação externa:** os comandos usam `--no-usage-report`, que desativa o envio de estatísticas anônimas de uso do k6. O relatório HTML é gerado localmente pelo dashboard embutido do k6.
- **Proteções no Stress Test:** thresholds com `abortOnFail` encerram o teste se as falhas passarem de 30% ou o p95 passar de 5 s.
- **Proteção de memória:** no Windows, `monitorar-recursos.ps1` interrompe o k6 se a memória livre ficar abaixo de 8% por 3 amostras seguidas.
- **Timeout:** 10 s por requisição em todos os cenários.

## Como reproduzir

### Pré-requisitos

- JDK 21 e Grafana k6 instalados.
- Aplicação compilada: `.\mvnw.cmd clean verify` (Windows) ou `./mvnw clean verify` (Linux/macOS).
- Porta 8080 livre.

### Windows: execução automatizada

O script inicia uma instância nova da API, aguarda sua disponibilidade, monitora CPU e memória, executa o k6, encerra a API e salva as evidências em `k6/resultados/`. A API **não** deve estar em execução.

```powershell
.\k6\ferramentas\executar-teste.ps1 -Teste smoke
.\k6\ferramentas\executar-teste.ps1 -Teste average-load
.\k6\ferramentas\executar-teste.ps1 -Teste stress
.\k6\ferramentas\comparar-resultados.ps1 > k6\resultados\comparativo.md
```

Se a política de execução bloquear scripts locais: `powershell -NoProfile -ExecutionPolicy Bypass -File .\k6\ferramentas\executar-teste.ps1 -Teste smoke`.

### Linux / macOS: execução manual

Em um terminal, inicie a API (reinicie-a antes de cada cenário):

```bash
java -jar target/api-concessionaria-0.0.1-SNAPSHOT.jar
```

Em outro terminal, execute o cenário desejado:

```bash
export K6_WEB_DASHBOARD=true K6_WEB_DASHBOARD_HOST=127.0.0.1 K6_WEB_DASHBOARD_OPEN=false
export K6_WEB_DASHBOARD_EXPORT=k6/resultados/smoke-report.html

k6 run --no-usage-report --summary-mode=full \
  --summary-export k6/resultados/smoke-summary.json \
  -e BASE_URL=http://127.0.0.1:8080 \
  k6/smoke-test.js | tee k6/resultados/smoke-terminal.txt
```

Substitua `smoke` por `average-load` ou `stress`.

Equivalente manual no PowerShell:

```powershell
$env:K6_WEB_DASHBOARD='true'; $env:K6_WEB_DASHBOARD_HOST='127.0.0.1'; $env:K6_WEB_DASHBOARD_OPEN='false'
$env:K6_WEB_DASHBOARD_EXPORT='k6/resultados/smoke-report.html'
k6 run --no-usage-report --summary-mode=full --summary-export k6/resultados/smoke-summary.json `
  -e BASE_URL=http://127.0.0.1:8080 k6/smoke-test.js
```

O código de saída do k6 é `0` quando todos os thresholds são aprovados e `99` quando algum é violado.

> O relatório HTML do k6 registra o caminho absoluto do script, que pode conter o nome do usuário do sistema. Antes de publicá-lo, remova esse dado com `anonimizar-relatorio.ps1` (feito automaticamente por `executar-teste.ps1`).

## Metodologia das métricas

- **Separação da carga principal:** o cenário recebe a tag `fase=carga`; as requisições do `setup()` e do `teardown()` recebem `fase=preparacao` e `fase=limpeza`. Thresholds, latências e comparações usam apenas `{fase:carga}`.
- **Requisições por segundo:** calculadas como `requisições {fase:carga} ÷ duração planejada do cenário` (30 s, 180 s e 300 s). A taxa `http_reqs` exibida pelo k6 usa a duração total da execução e inclui as requisições de preparação, por isso difere ligeiramente.
- **Latência:** `http_req_duration` (tempo desde o envio até o recebimento completo da resposta). A latência por operação vem de métricas `Trend` próprias (`duracao_<operacao>`), registradas somente na carga principal.
- **Thresholds no JSON:** no arquivo gerado por `--summary-export`, um threshold com valor `false` significa **não violado** (aprovado).
- **Resolução do relógio:** no Windows, o relógio usado pelo k6 tem resolução de cerca de 0,5 ms; valores abaixo disso aparecem como 0 ou cerca de 0,5 ms. Os percentis altos e as comparações entre cenários não são afetados de forma relevante.

## Resultados

Execuções realizadas em 26/11/2026, em sequência (Smoke → Average Load → Stress), cada uma com uma instância nova da API.

### Visão geral (carga principal)

| Métrica | Smoke | Average Load | Stress |
|---|---:|---:|---:|
| VUs máximos | 1 | 20 | 100 |
| Duração do cenário | 30 s | 180 s | 300 s |
| Iterações | 30 | 2.987 | 17.639 |
| Requisições | 180 | 17.922 | 105.834 |
| Requisições/s | 6,00 | 99,57 | 352,78 |
| Média | 4,34 ms | 1,18 ms | 0,71 ms |
| Mínimo | 1,18 ms | 0,00 ms | 0,00 ms |
| Mediana | 4,04 ms | 1,01 ms | 0,53 ms |
| p90 | 6,08 ms | 2,37 ms | 1,41 ms |
| p95 | 6,60 ms | 3,01 ms | 1,82 ms |
| p99 | 13,78 ms | 4,71 ms | 3,67 ms |
| Máximo | 42,33 ms | 36,02 ms | 38,50 ms |
| Falhas HTTP | 0,00% | 0,00% | 0,00% |
| Checks aprovados | 420 / 420 | 41.818 / 41.818 | 246.946 / 246.946 |
| Fluxos completos / interrompidos | 30 / 0 | 2.987 / 0 | 17.639 / 0 |

Total da carga principal nos três cenários: **123.936 requisições, sem falhas HTTP**.

### Thresholds

| Threshold | Smoke | Average Load | Stress |
|---|---|---|---|
| p95 | ✓ 6,60 ms < 500 | ✓ 3,01 ms < 500 | ✓ 1,82 ms < 1000 |
| Falhas HTTP | ✓ 0% < 1% | ✓ 0% < 1% | ✓ 0% < 5% |
| Checks | ✓ 100% > 99% | ✓ 100% > 99% | ✓ 100% > 95% |
| Interrupção de segurança | — | — | não acionada |
| **Resultado** | **Aprovado** | **Aprovado** | **Aprovado** |

### Latência por endpoint (média / p95 / p99)

| Operação | Smoke | Average Load | Stress |
|---|---:|---:|---:|
| `POST /api/veiculos` | 5,97 / 7,48 / 8,33 ms | 2,09 / 3,96 / 5,89 ms | 1,21 / 2,51 / 4,91 ms |
| `GET /api/veiculos` | 4,45 / 5,78 / 5,87 ms | 1,56 / 3,24 / 4,74 ms | 0,93 / 2,10 / 3,82 ms |
| `GET /api/veiculos/{id}` (próprio) | 2,86 / 4,28 / 5,04 ms | 0,81 / 1,86 / 2,97 ms | 0,61 / 1,31 / 2,69 ms |
| `GET /api/veiculos/{id}` (inicial) | 2,62 / 3,92 / 4,42 ms | 0,48 / 1,55 / 2,66 ms | 0,36 / 1,12 / 2,52 ms |
| `PUT /api/veiculos/{id}` | 6,27 / 6,57 / 31,97 ms | 1,39 / 3,48 / 5,28 ms | 0,74 / 1,93 / 4,27 ms |
| `DELETE /api/veiculos/{id}` | 3,89 / 9,58 / 14,17 ms | 0,76 / 2,18 / 3,43 ms | 0,44 / 1,31 / 2,86 ms |

No Smoke, cada operação tem apenas 30 amostras, então o p99 corresponde praticamente ao valor máximo.

### Consumo de recursos (amostras a cada 2 s)

| Métrica | Smoke | Average Load | Stress |
|---|---|---|---|
| CPU total do sistema | méd. 16,5% / máx. 40,4% | méd. 26,9% / máx. 56,8% | méd. 29,5% / máx. 75,8% |
| Memória do sistema em uso | méd. 85,5% / máx. 86,2% | méd. 84,5% / máx. 86,7% | méd. 83,5% / máx. 85,9% |
| CPU da API | méd. 0,5% / máx. 1,3% | méd. 2,0% / máx. 7,8% | méd. 2,4% / máx. 8,4% |
| Memória da API | méd. 285 MB / máx. 313 MB | méd. 332 MB / máx. 348 MB | méd. 344 MB / máx. 389 MB |
| CPU do k6 | méd. 0,1% / máx. 0,5% | méd. 0,5% / máx. 1,4% | méd. 1,5% / máx. 3,3% |
| Memória do k6 | méd. 33 MB / máx. 33 MB | méd. 51 MB / máx. 57 MB | méd. 115 MB / máx. 154 MB |

Os percentuais de CPU são relativos à capacidade total da máquina (12 threads lógicas).

## Análise

### Resultados observados

- Os três cenários foram aprovados em todos os thresholds, sem falhas HTTP, sem falhas funcionais e sem fluxos interrompidos.
- A vazão acompanhou o número de usuários virtuais: cerca de 100 req/s com 20 VUs e 353 req/s em média ao longo do Stress, cujo patamar de 100 VUs corresponde a cerca de 600 req/s (6 requisições por iteração de aproximadamente 1 s).
- A duração média das iterações ficou entre 1,006 s e 1,028 s nos três cenários; quase todo esse tempo é a pausa de 1 s.
- A latência **diminuiu** com o aumento da carga (p95: 6,60 → 3,01 → 1,82 ms).
- Os valores máximos ficaram entre 36 e 42 ms em todos os cenários, inclusive com 1 VU.
- A API usou no máximo 8,4% da CPU e 389 MB de memória. Os picos de CPU total do sistema foram causados principalmente por outros processos, e não pela API nem pelo k6.
- **Nenhum ponto de saturação foi observado até 100 VUs.** Isso não indica capacidade ilimitada: a API não foi testada acima dessa carga.

### Hipóteses (não comprovadas)

- **Redução da latência com o aumento da carga:** pode estar relacionada ao aquecimento da JVM (compilação JIT). Com mais requisições, o código é otimizado mais cedo e permanece otimizado por mais tempo, enquanto o Smoke, com apenas 180 requisições, é medido quase todo com a JVM fria. Essa explicação é consistente com os dados, mas **não foi comprovada por profiling**.
- **Máximos de 36 a 42 ms:** por ocorrerem também com 1 VU, não parecem depender da carga. Causas possíveis: pausas do coletor de lixo, compilação JIT ou concorrência com outros processos da máquina.

### Possíveis gargalos para cargas maiores (hipóteses)

- `GET /api/veiculos` retorna a lista completa sem paginação; o custo cresce com o número de registros, que nos testes ficou limitado a cerca de 150.
- O pool de conexões padrão do HikariCP (10 conexões) e o pool de threads do Tomcat (200 threads) podem limitar a concorrência acima do testado.
- O H2 em memória não reproduz custos de rede, disco e bloqueios de um banco de produção.
- Com a API e o k6 na mesma máquina, o gerador de carga passaria a competir com a API pela CPU em cargas maiores.

## Limitações

- **Mesma máquina:** a API, o k6 e outros processos em segundo plano, não controlados, compartilham CPU e memória. Os resultados caracterizam este ambiente e não representam um servidor dedicado nem garantias de desempenho em produção.
- **Rede de loopback:** não há latência nem perda de pacotes de uma rede real.
- **Banco H2 em memória:** o desempenho difere de um banco de dados de produção.
- **Aquecimento limitado da JVM:** o aquecimento padronizado reduz, mas não elimina, o efeito da JVM fria, mais visível no Smoke.
- **Resolução de tempo no Windows:** latências abaixo de cerca de 0,5 ms são arredondadas.
- **Carga máxima de 100 VUs:** o limite real da API não foi determinado.
- **Encerramento da API:** no Windows, o script encerra o processo Java diretamente (`Stop-Process`), após o fim do teste; isso não afeta os resultados.

## Melhorias futuras

- Executar o gerador de carga em uma máquina separada da API.
- Usar um banco de dados equivalente ao de produção (por exemplo, PostgreSQL em contêiner).
- Adicionar um cenário de breakpoint (rampa contínua até a degradação) para identificar o ponto de saturação.
- Implementar paginação na listagem e medir seu efeito com mais registros.
- Coletar métricas internas da JVM (GC, threads, pool de conexões) com Spring Boot Actuator ou profiling, para confirmar ou descartar as hipóteses acima.
- Adicionar um teste de longa duração (soak) para avaliar estabilidade e uso de memória ao longo do tempo.
- Executar os testes de carga em um pipeline de integração contínua com ambiente padronizado.

## Evidências

| Arquivo em `resultados/` | Conteúdo |
|---|---|
| `<cenário>-terminal.txt` | Saída completa do k6, com início, fim, comando, versões e código de saída |
| `<cenário>-summary.json` | Resumo exportado pelo k6 (`--summary-export`) |
| `<cenário>-report.html` | Relatório HTML local com gráficos ao longo do tempo |
| `<cenário>-recursos.csv` | CPU e memória do sistema, da API e do k6 a cada 2 s |
| `comparativo.md` | Tabelas geradas por `comparar-resultados.ps1` a partir dos arquivos acima |
| `historico/` | Primeira execução do Smoke Test |

**Histórico:** a primeira execução do Smoke Test (`historico/execucao1-*`) também foi aprovada (180 requisições, p95 de 7,24 ms, 0% de falhas, 100% de checks), mas o monitor de recursos não registrou amostras de CPU nela. O monitor foi corrigido e o Smoke Test foi executado novamente; a segunda execução é a utilizada nas comparações.

**Anonimização:** nos relatórios HTML, o campo `scriptPath`, que continha o caminho absoluto local do script, foi substituído pelo caminho relativo (`file:///k6/<cenário>.js`) com `anonimizar-relatorio.ps1`. Nenhuma métrica foi alterada: os dados embutidos foram comparados antes e depois da alteração, e apenas esse campo mudou.

### Ambiente das execuções

| Item | Valor |
|---|---|
| Grafana k6 | v2.4.0 (windows/amd64) |
| Java | Eclipse Temurin 21.0.13.1, configurações padrão da JVM |
| Aplicação | Spring Boot 4.2.0 com H2 em memória, executada a partir do JAR |
| Sistema operacional | Windows 11 Pro |
| Processador | AMD Ryzen 5 7430U (6 núcleos, 12 threads) |
| Memória | 14,8 GB, com cerca de 85% em uso por outros processos antes dos testes |
| Rede | Loopback (`127.0.0.1`), com a API e o k6 na mesma máquina |
