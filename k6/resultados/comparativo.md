# Comparativo dos testes de carga (gerado por k6/ferramentas/comparar-resultados.ps1)

### Métricas da carga principal

| Métrica | Smoke | Average Load | Stress |
|---|---|---|---|
| VUs (estágios) | 1 | 0 → 20 → 0 | 0 → 20 → 50 → 100 → 0 |
| Duração do cenário | 30 s | 180 s | 300 s |
| Iterações | 30 | 2.987 | 17.639 |
| VUs máximos | 1 | 20 | 100 |
| Requisições (carga) | 180 | 17.922 | 105.834 |
| Requisições (total, com preparação) | 323 | 18.065 | 105.977 |
| Req/s (carga / duração do cenário) | 6,00 | 99,57 | 352,78 |
| Req/s (k6, duração total) | 10,09 | 99,56 | 351,13 |
| Média | 4,34 ms | 1,18 ms | 0,71 ms |
| Mínimo | 1,18 ms | 0,00 ms | 0,00 ms |
| Mediana | 4,04 ms | 1,01 ms | 0,53 ms |
| p90 | 6,08 ms | 2,37 ms | 1,41 ms |
| p95 | 6,60 ms | 3,01 ms | 1,82 ms |
| p99 | 13,78 ms | 4,71 ms | 3,67 ms |
| Máximo | 42,33 ms | 36,02 ms | 38,50 ms |
| Taxa de falhas HTTP | 0,00% | 0,00% | 0,00% |
| Checks aprovados | 420 / 420 (100,00%) | 41.818 / 41.818 (100,00%) | 246.946 / 246.946 (100,00%) |
| Fluxos completos | 30 | 2.987 | 17.639 |
| Fluxos interrompidos | 0 | 0 | 0 |

### Thresholds (✓ aprovado / ✗ reprovado)

| Métrica | Smoke | Average Load | Stress |
|---|---|---|---|
| `http_req_failed{fase:carga}`: `rate<0.01` | ✓ | ✓ | — |
| `checks{fase:carga}`: `rate>0.99` | ✓ | ✓ | — |
| `http_req_duration{fase:carga}`: `p(95)<500` | ✓ | ✓ | — |
| `checks{fase:carga}`: `rate>0.95` | — | — | ✓ |
| `http_req_duration{fase:carga}`: `p(95)<5000` | — | — | ✓ |
| `http_req_duration{fase:carga}`: `p(95)<1000` | — | — | ✓ |
| `http_req_failed{fase:carga}`: `rate<0.05` | — | — | ✓ |
| `http_req_failed{fase:carga}`: `rate<0.30` | — | — | ✓ |

### p95 por operação (carga principal)

| Métrica | Smoke | Average Load | Stress |
|---|---|---|---|
| cadastrar | 7,48 ms | 3,96 ms | 2,51 ms |
| listar | 5,78 ms | 3,24 ms | 2,10 ms |
| buscar | 4,28 ms | 1,86 ms | 1,31 ms |
| buscar_inicial | 3,92 ms | 1,55 ms | 1,12 ms |
| atualizar | 6,57 ms | 3,48 ms | 1,93 ms |
| excluir | 9,58 ms | 2,18 ms | 1,31 ms |

### Recursos do computador (amostras a cada 2 s)

| Métrica | Smoke | Average Load | Stress |
|---|---|---|---|
| CPU total (%) | méd. 16,5 / máx. 40,4 | méd. 26,9 / máx. 56,8 | méd. 29,5 / máx. 75,8 |
| Memória do sistema em uso (%) | méd. 85,5 / máx. 86,2 | méd. 84,5 / máx. 86,7 | méd. 83,5 / máx. 85,9 |
| CPU da API (%) | méd. 0,5 / máx. 1,3 | méd. 2,0 / máx. 7,8 | méd. 2,4 / máx. 8,4 |
| Memória da API (MB) | méd. 285,1 / máx. 313,0 | méd. 332,4 / máx. 348,0 | méd. 344,4 / máx. 389,0 |
| CPU do k6 (%) | méd. 0,1 / máx. 0,5 | méd. 0,5 / máx. 1,4 | méd. 1,5 / máx. 3,3 |
| Memória do k6 (MB) | méd. 32,6 / máx. 33,0 | méd. 51,3 / máx. 57,0 | méd. 114,5 / máx. 154,0 |
