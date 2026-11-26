# API Concessionária

![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.2.0-6DB33F?logo=springboot&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-3.10.1-C71A36?logo=apachemaven&logoColor=white)
![JUnit](https://img.shields.io/badge/JUnit-6.1.3-25A162?logo=junit5&logoColor=white)
![Testes](https://img.shields.io/badge/testes-158%20aprovados-brightgreen)
![Cobertura](https://img.shields.io/badge/cobertura%20de%20linhas-98%2C90%25-brightgreen)
![k6](https://img.shields.io/badge/k6-2.4.0-7D64FF?logo=k6&logoColor=white)

API REST para o gerenciamento do estoque de veículos de uma concessionária, desenvolvida com foco em qualidade de software: regras de negócio bem definidas, tratamento padronizado de erros, testes automatizados com alta cobertura e avaliação de desempenho com testes de carga.

O projeto foi desenvolvido na disciplina de Teste de Software do curso de Engenharia de Software.

## Principais funcionalidades

- CRUD completo de veículos: cadastro, listagem, consulta, atualização e exclusão.
- Validação dos dados de entrada com Jakarta Bean Validation.
- Placa única, aceita nos formatos antigo (`ABC1234`) e Mercosul (`ABC1D23`), com normalização automática de letras minúsculas, espaços e hífen (`abc-1d23` → `ABC1D23`).
- Unicidade da placa garantida também no banco de dados, inclusive em requisições simultâneas.
- Respostas de erro no padrão Problem Details (RFC 9457), com mensagens em português.
- Documentação interativa com Swagger UI / OpenAPI.

## Tecnologias utilizadas

| Categoria | Tecnologias |
|---|---|
| Linguagem e framework | Java 21, Spring Boot 4.2 (Spring Web MVC, Spring Data JPA, Bean Validation) |
| Banco de dados | H2 em memória |
| Documentação da API | springdoc-openapi 3.2 (Swagger UI) |
| Build | Maven 3.10 com Maven Wrapper |
| Testes automatizados | JUnit Jupiter 6, Mockito 5, AssertJ, Spring Test / MockMvc |
| Cobertura de código | JaCoCo 0.8.16 |
| Testes de carga | Grafana k6 2.4 |

## Arquitetura

A aplicação segue uma arquitetura em camadas, com injeção de dependências por construtor. A entidade JPA não é exposta nas respostas: a conversão para DTOs é feita de forma explícita.

```text
src/main/java/br/com/concessionaria/api
├── controller/    VeiculoController: endpoints REST
├── service/       VeiculoService: regras de negócio e transações
├── repository/    VeiculoRepository: acesso a dados (Spring Data JPA)
├── model/         Entidade Veiculo e enum StatusVeiculo
├── dto/           VeiculoRequest, VeiculoResponse e ErroCampo (records)
├── exception/     Exceções de domínio e tratamento global de erros
└── config/        Configuração do OpenAPI e do relógio do sistema
```

Fluxo de uma requisição: `Controller → Service → Repository → H2`.

### Modelo de dados

| Campo | Tipo | Regras |
|---|---|---|
| `id` | Long | Gerado pelo banco |
| `marca` | String | Obrigatória, até 100 caracteres |
| `modelo` | String | Obrigatório, até 100 caracteres |
| `ano` | Integer | Obrigatório, de 1886 até o ano atual + 1 |
| `placa` | String | Obrigatória e única, formato `ABC1234` ou `ABC1D23` |
| `cor` | String | Obrigatória, até 50 caracteres |
| `quilometragem` | Integer | Obrigatória, maior ou igual a zero |
| `preco` | BigDecimal | Obrigatório, maior que zero, até 2 casas decimais |
| `status` | Enum | `DISPONIVEL`, `RESERVADO` ou `VENDIDO` |

## Endpoints da API

| Método | Endpoint | Descrição | Sucesso | Erros |
|---|---|---|---|---|
| `POST` | `/api/veiculos` | Cadastra um veículo | `201` + `Location` | `400`, `409` |
| `GET` | `/api/veiculos` | Lista todos os veículos | `200` | — |
| `GET` | `/api/veiculos/{id}` | Consulta um veículo | `200` | `400`, `404` |
| `PUT` | `/api/veiculos/{id}` | Atualiza todos os dados do veículo | `200` | `400`, `404`, `409` |
| `DELETE` | `/api/veiculos/{id}` | Exclui um veículo | `204` | `400`, `404` |

Significado dos códigos de erro: `400` indica dados inválidos, JSON malformado ou ID em formato inválido; `404` indica veículo inexistente; `409` indica placa já cadastrada para outro veículo.

### Exemplo

```http
POST /api/veiculos
Content-Type: application/json

{
  "marca": "Toyota",
  "modelo": "Corolla XEi",
  "ano": 2024,
  "placa": "abc-1d23",
  "cor": "Prata",
  "quilometragem": 15000,
  "preco": 125990.00,
  "status": "DISPONIVEL"
}
```

Resposta `201 Created` com `Location: http://localhost:8080/api/veiculos/1`:

```json
{
  "id": 1,
  "marca": "Toyota",
  "modelo": "Corolla XEi",
  "ano": 2024,
  "placa": "ABC1D23",
  "cor": "Prata",
  "quilometragem": 15000,
  "preco": 125990.00,
  "status": "DISPONIVEL"
}
```

Exemplo de erro (`409 Conflict`):

```json
{
  "title": "Placa duplicada",
  "status": 409,
  "detail": "Já existe um veículo cadastrado com a placa ABC1D23.",
  "instance": "/api/veiculos",
  "timestamp": "2026-11-26T11:18:06.6454777-03:00"
}
```

## Pré-requisitos

- JDK 21.
- Grafana k6, somente para os testes de carga.

O Maven não precisa estar instalado: o projeto inclui o Maven Wrapper.

## Como executar

Windows (PowerShell):

```powershell
.\mvnw.cmd spring-boot:run
```

Linux / macOS:

```bash
./mvnw spring-boot:run
```

A API ficará disponível em `http://localhost:8080`. Para executar a partir do JAR:

```bash
./mvnw clean package            # Windows: .\mvnw.cmd clean package
java -jar target/api-concessionaria-0.0.1-SNAPSHOT.jar
```

O banco H2 é em memória: os dados são descartados ao encerrar a aplicação.

## Documentação Swagger

Com a aplicação em execução:

| Recurso | Endereço |
|---|---|
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Especificação OpenAPI | http://localhost:8080/v3/api-docs |
| Console do H2 | http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:concessionaria`, usuário `sa`, senha em branco) |

## Testes automatizados

Os testes estão organizados em três suítes:

| Suíte | Escopo | Testes |
|---|---|---:|
| Unitária | Service, controller, validações do DTO, tratamento de erros e configurações, sem contexto Spring e sem banco | 113 |
| Camada web | Contrato HTTP com `@WebMvcTest` e MockMvc: status, cabeçalhos, JSON e erros | 24 |
| Integração | Persistência real com H2 e fluxo completo do CRUD | 21 |
| **Total** | | **158** |

Para executar todos os testes, gerar os relatórios de cobertura e verificar a cobertura mínima:

```powershell
.\mvnw.cmd clean verify         # Windows
```

```bash
./mvnw clean verify             # Linux / macOS
```

Relatório de cobertura consolidado: `target/site/jacoco/index.html`. Há também relatórios separados por suíte em `target/site/jacoco-unitario/`, `jacoco-web/` e `jacoco-integracao/`.

O build falha se a cobertura de linhas ficar abaixo de **90%**.

## Testes de carga e desempenho

Os testes de carga utilizam o Grafana k6 e exercitam o fluxo completo do CRUD: cadastro, listagem, duas consultas, atualização e exclusão, com 1 s de pausa entre iterações. Cada usuário virtual trabalha com os próprios registros e placas únicas.

| Cenário | Usuários virtuais | Duração | Critérios de aprovação |
|---|---|---|---|
| Smoke | 1 | 30 s | p95 < 500 ms, falhas < 1%, checks > 99% |
| Average Load | 0 → 20 → 0 | 3 min | p95 < 500 ms, falhas < 1%, checks > 99% |
| Stress | 0 → 20 → 50 → 100 → 0 | 5 min | p95 < 1000 ms, falhas < 5%, checks > 95% |

Os scripts aceitam somente a API local (`localhost` ou `127.0.0.1`). Com a API recém-iniciada:

```bash
k6 run --no-usage-report -e BASE_URL=http://127.0.0.1:8080 k6/smoke-test.js
k6 run --no-usage-report -e BASE_URL=http://127.0.0.1:8080 k6/average-load-test.js
k6 run --no-usage-report -e BASE_URL=http://127.0.0.1:8080 k6/stress-test.js
```

Reinicie a API antes de cada cenário, pois o teste exige o banco vazio. No Windows, o script `k6\ferramentas\executar-teste.ps1` automatiza a execução completa (inicia a API, executa o teste, monitora os recursos e salva as evidências). Os detalhes estão em [k6/README.md](k6/README.md).

## Resultados

### Testes automatizados

| Indicador | Resultado |
|---|---:|
| Testes executados | 158 (113 unitários, 24 web, 21 integração) |
| Falhas | 0 |
| Cobertura de linhas, somente testes unitários | 97,24% |
| Cobertura de linhas consolidada | 98,90% |
| Cobertura de branches consolidada | 100% |
| Cobertura mínima exigida | 90% de linhas |

### Testes de carga

| Métrica | Smoke | Average Load | Stress |
|---|---:|---:|---:|
| Usuários virtuais (máximo) | 1 | 20 | 100 |
| Duração | 30 s | 3 min | 5 min |
| Requisições | 180 | 17.922 | 105.834 |
| Requisições/s | 6,00 | 99,57 | 352,78 |
| Latência média | 4,34 ms | 1,18 ms | 0,71 ms |
| Latência p95 | 6,60 ms | 3,01 ms | 1,82 ms |
| Falhas HTTP | 0% | 0% | 0% |
| Checks aprovados | 100% | 100% | 100% |
| Resultado | Aprovado | Aprovado | Aprovado |

Ao todo, foram realizadas **123.936 requisições** na carga principal dos três cenários, sem falhas HTTP. Nenhum ponto de saturação foi observado até 100 usuários virtuais, o que não significa que esse seja o limite da API.

Os resultados foram obtidos em ambiente local, com H2 em memória, e com a API e o gerador de carga executando na mesma máquina. Eles caracterizam o comportamento da aplicação nesse ambiente e não representam garantias de desempenho em produção.

## Documentação complementar

| Documento | Conteúdo |
|---|---|
| [docs/TESTES.md](docs/TESTES.md) | Estratégia, classes, cenários e cobertura dos testes automatizados |
| [k6/README.md](k6/README.md) | Cenários, metodologia, resultados detalhados e análise dos testes de carga |
| [k6/resultados/](k6/resultados/) | Evidências das execuções: saída do terminal, resumos JSON, relatórios HTML e consumo de recursos |
