# api-concessionaria

API REST para gerenciamento de veículos de uma concessionária, com testes unitários e testes de carga utilizando Java, Spring Boot e Grafana k6.

Projeto acadêmico desenvolvido para a avaliação N3 da disciplina de Teste de Software do curso de Engenharia de Software.

## Domínio

A API gerencia o **estoque de veículos** de uma concessionária. Cada veículo é identificado por um ID gerado pelo banco e por uma **placa única**, e possui um **status** comercial que indica se está disponível, reservado ou vendido. A API oferece o CRUD completo: cadastro, listagem, consulta por ID, atualização completa e exclusão.

## Tecnologias

| Tecnologia | Versão |
|---|---|
| Java (Eclipse Temurin) | 21 LTS |
| Spring Boot | 4.2.0 |
| Maven (via Maven Wrapper) | 3.10.1 |
| Spring Web MVC, Spring Data JPA, Bean Validation | gerenciadas pelo Spring Boot |
| H2 Database (em memória) | gerenciada pelo Spring Boot |
| JUnit Jupiter (JUnit 6) e Mockito | 6.1.3 e 5.24.0 (gerenciadas pelo Spring Boot) |
| springdoc-openapi (Swagger UI) | 3.2.1 |
| JaCoCo | 0.8.16 |
| Grafana k6 | 2.4.0 |

## Arquitetura

Arquitetura em camadas, com injeção de dependências por construtor e sem Lombok:

```
src/main/java/br/com/concessionaria/api
├── ApiConcessionariaApplication.java   # Classe principal do Spring Boot
├── config/        # Configurações: OpenAPI (Swagger) e relógio do sistema (Clock)
├── controller/    # VeiculoController – endpoints REST
├── dto/           # VeiculoRequest, VeiculoResponse, ErroCampo (records)
├── exception/     # Exceções de negócio e GlobalExceptionHandler (@RestControllerAdvice)
├── model/         # Entidade JPA Veiculo e enum StatusVeiculo
├── repository/    # VeiculoRepository (Spring Data JPA)
└── service/       # VeiculoService – regras de negócio e transações
```

Fluxo de uma requisição: `Controller → Service → Repository → H2`. O controller recebe e valida os DTOs, o service aplica as regras de negócio e o repository acessa o banco. A entidade JPA nunca é exposta diretamente nas respostas: o mapeamento entre entidade e DTO é feito explicitamente, sem bibliotecas externas.

## Campos do veículo

| Campo | Tipo | Regras |
|---|---|---|
| `id` | Long | Gerado automaticamente pelo banco (somente leitura) |
| `marca` | String | Obrigatória, não vazia, até 100 caracteres |
| `modelo` | String | Obrigatório, não vazio, até 100 caracteres |
| `ano` | Integer | Obrigatório, entre 1886 e o ano atual + 1 |
| `placa` | String | Obrigatória, única, formato antigo `ABC1234` ou Mercosul `ABC1D23` |
| `cor` | String | Obrigatória, não vazia, até 50 caracteres |
| `quilometragem` | Integer | Obrigatória, maior ou igual a zero |
| `preco` | BigDecimal | Obrigatório, maior que zero, até 2 casas decimais (coluna `DECIMAL(15,2)`) |
| `status` | StatusVeiculo | Obrigatório: `DISPONIVEL`, `RESERVADO` ou `VENDIDO` (persistido como texto) |

## Endpoints

| Método | Endpoint | Descrição | Sucesso | Erros possíveis |
|---|---|---|---|---|
| POST | `/api/veiculos` | Cadastra um veículo | 201 + cabeçalho `Location` | 400, 409 |
| GET | `/api/veiculos` | Lista todos os veículos (lista vazia se não houver) | 200 | — |
| GET | `/api/veiculos/{id}` | Consulta um veículo pelo ID | 200 | 400, 404 |
| PUT | `/api/veiculos/{id}` | Atualiza todos os dados do veículo | 200 | 400, 404, 409 |
| DELETE | `/api/veiculos/{id}` | Exclui um veículo (sem corpo na resposta) | 204 | 400, 404 |

## Regras de negócio

- **Normalização da placa:** antes da validação e da gravação, a placa tem os espaços externos removidos, é convertida para maiúsculas e perde o hífen opcional após as três letras. Exemplos: `" abc-1234 "` → `ABC1234`; `abc1d23` → `ABC1D23`.
- **Placa única:** não é permitido cadastrar um veículo com placa já existente, nem atualizar um veículo para uma placa pertencente a outro veículo (HTTP 409). Manter a placa do próprio veículo na atualização é permitido.
- **Unicidade garantida no banco:** além da verificação no service, a coluna `placa` possui a restrição única `uk_veiculo_placa`. Se duas requisições simultâneas passarem pela verificação prévia, a violação no banco também resulta em HTTP 409.
- **Ano:** o limite mínimo (1886) é validado no DTO; o limite máximo (ano atual + 1) depende da data corrente e é validado no service com um `Clock` injetável.
- **Veículo inexistente:** consulta, atualização ou exclusão de um ID inexistente retorna HTTP 404.

## Tratamento de erros

As respostas de erro seguem o padrão **Problem Details (RFC 9457)**, com mensagens em português e conteúdo `application/problem+json`. Os campos são `title`, `status`, `detail`, `instance` e `timestamp`, mais `erros` nos erros de validação. O campo `type` é omitido, o que pela RFC 9457 equivale a `about:blank` (comportamento padrão do Spring Framework 7).

| Situação | HTTP |
|---|---|
| Campos inválidos (Bean Validation) ou ano acima do permitido | 400 |
| JSON malformado, tipo incompatível ou status inexistente | 400 |
| ID em formato inválido (ex.: `/api/veiculos/abc`) | 400 |
| Veículo não encontrado | 404 |
| Placa duplicada (verificação no service ou restrição no banco) | 409 |
| Método HTTP não permitido (com cabeçalho `Allow`) | 405 |
| `Content-Type` diferente de JSON | 415 |
| Rota inexistente | 404 |
| Erro interno inesperado (sem expor detalhes técnicos) | 500 |

## Exemplos

### Cadastrar veículo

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

Resposta `201 Created`, com o cabeçalho `Location: http://localhost:8080/api/veiculos/1`:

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

### Dados inválidos

Resposta `400 Bad Request`:

```json
{
  "detail": "Um ou mais campos da requisição são inválidos.",
  "instance": "/api/veiculos",
  "status": 400,
  "title": "Dados inválidos",
  "erros": [
    { "campo": "placa", "mensagem": "A placa deve estar no formato antigo (ABC1234) ou Mercosul (ABC1D23)." },
    { "campo": "quilometragem", "mensagem": "A quilometragem deve ser maior ou igual a zero." }
  ],
  "timestamp": "2026-11-26T11:18:06.799014-03:00"
}
```

### Placa duplicada

Resposta `409 Conflict`:

```json
{
  "detail": "Já existe um veículo cadastrado com a placa ABC1D23.",
  "instance": "/api/veiculos",
  "status": 409,
  "title": "Placa duplicada",
  "timestamp": "2026-11-26T11:18:06.6454777-03:00"
}
```

### Veículo não encontrado

Resposta `404 Not Found` para `GET /api/veiculos/999`:

```json
{
  "detail": "Veículo com ID 999 não encontrado.",
  "instance": "/api/veiculos/999",
  "status": 404,
  "title": "Veículo não encontrado",
  "timestamp": "2026-11-26T11:18:07.2855464-03:00"
}
```

## Pré-requisitos

- JDK 21 instalado, com `JAVA_HOME` configurado.
- Não é necessário instalar o Maven: o projeto utiliza o Maven Wrapper (`mvnw` / `mvnw.cmd`).
- Grafana k6 (somente para os testes de carga).

> **Redes corporativas com inspeção TLS:** caso o Maven falhe com `PKIX path building failed`, configure o Java para usar o repositório de certificados do Windows, sem desabilitar a validação TLS:
> `[Environment]::SetEnvironmentVariable('MAVEN_OPTS','-Djavax.net.ssl.trustStoreType=Windows-ROOT','User')`

## Como executar

Windows (PowerShell):

```powershell
.\mvnw.cmd spring-boot:run
```

Linux / macOS:

```bash
./mvnw spring-boot:run
```

A aplicação será iniciada em `http://localhost:8080`.

## Swagger / OpenAPI

Com a aplicação em execução:

| Recurso | Endereço |
|---|---|
| Swagger UI (documentação interativa) | http://localhost:8080/swagger-ui.html |
| Especificação OpenAPI (JSON) | http://localhost:8080/v3/api-docs |
| Console do H2 | http://localhost:8080/h2-console |

No Swagger UI é possível consultar a descrição de cada endpoint, os exemplos de requisição, os códigos de resposta e executar as requisições pelo botão **Try it out**.

Dados de acesso ao console do H2: JDBC URL `jdbc:h2:mem:concessionaria`, usuário `sa`, senha em branco. O banco é em memória: os dados são perdidos ao encerrar a aplicação.

## Testes automatizados

### Ferramentas

| Ferramenta | Versão | Uso |
|---|---|---|
| JUnit Jupiter (JUnit 6, gerenciado pelo Spring Boot 4.2) | 6.1.3 | Estrutura dos testes, `@Nested`, `@DisplayName`, testes parametrizados |
| Mockito | 5.24.0 | Isolamento das dependências (`@Mock`, `@MockitoBean`) |
| AssertJ / Hamcrest | 3.27.7 / 3.0 | Asserções |
| Spring Test / MockMvc | 7.1.0 | Testes da camada web e do fluxo HTTP completo |
| Hibernate Validator | gerenciada pelo Spring Boot | Validação real das restrições do DTO |
| H2 (em memória) | gerenciada pelo Spring Boot | Testes de integração com banco |
| JaCoCo | 0.8.16 | Cobertura de código e verificação dos 90% |

> O Spring Boot 4 adota o **JUnit 6**, que mantém a API Jupiter (`org.junit.jupiter.api`) do JUnit 5. Nenhum downgrade foi feito.

### Estratégia: três suítes separadas

| Suíte | Padrão de nome | Plugin Maven | O que carrega | Classes |
|---|---|---|---|---|
| **Unitária** | `*Test.java` | Surefire (`default-test`) | Nenhum contexto Spring e nenhum banco. Dependências substituídas por mocks do Mockito; o relógio é fixado com `Clock.fixed`. | `VeiculoServiceTest`, `VeiculoControllerTest`, `VeiculoRequestValidacaoTest`, `GlobalExceptionHandlerTest`, `ConfiguracaoTest` |
| **Camada web** | `*WebTest.java` | Surefire (`testes-web`) | Somente o MVC (`@WebMvcTest`): controller, JSON, Bean Validation e tratamento de erros. O serviço é um mock e não há banco. | `VeiculoControllerWebTest` |
| **Integração** | `*IT.java` e `*ApplicationTests.java` | Failsafe | Banco H2 real (`@DataJpaTest`) ou aplicação completa (`@SpringBootTest` + MockMvc) | `VeiculoRepositoryIT`, `VeiculoServicePersistenciaIT`, `VeiculoCrudIT`, `ApiConcessionariaApplicationTests` |

- **Unitários:** verificam regras de negócio, mapeamentos, validações e tratamento de exceções isoladamente. Cobrem cenários de sucesso, falha e validação de dados.
- **Camada web:** verificam o contrato HTTP: códigos de status, cabeçalho `Location`, corpo JSON, formato Problem Details e erros do Spring MVC (400, 404, 405, 409, 415 e 500).
- **Integração:** verificam a persistência real, como geração de ID, enum gravado como texto, precisão do preço e a restrição única da placa. Também cobrem a condição de corrida no cadastro de placas e o fluxo completo do CRUD. O isolamento dos dados vem do rollback por teste (`@DataJpaTest`) ou da limpeza do banco antes de cada teste (`VeiculoCrudIT`).

Os testes seguem o padrão Arrange, Act, Assert, têm nomes em português e não dependem da data atual, da ordem de execução, de `Thread.sleep` nem de serviços externos.

### Como executar

Build completo: testes unitários, web e de integração, relatórios e verificação de cobertura.

```powershell
.\mvnw.cmd clean verify        # Windows (PowerShell)
```

```bash
./mvnw clean verify            # Linux / macOS
```

Somente as suítes unitária e web, sem integração e sem a verificação de cobertura:

```powershell
.\mvnw.cmd clean test
```

### Relatórios de cobertura (JaCoCo)

Gerados em HTML, XML e CSV, com cobertura de linhas e branches por pacote e por classe:

| Relatório | Local |
|---|---|
| **Consolidado (oficial)** | `target/site/jacoco/index.html` (e `jacoco.xml`) |
| Somente testes unitários | `target/site/jacoco-unitario/index.html` |
| Somente camada web | `target/site/jacoco-web/index.html` |
| Somente integração | `target/site/jacoco-integracao/index.html` |

### Exigência mínima de cobertura

A avaliação exige **no mínimo 90% de cobertura de linhas** do código da aplicação. A regra está no `pom.xml` (`jacoco:check`, elemento `BUNDLE`, contador `LINE`, métrica `COVEREDRATIO`, mínimo `0.90`) e roda sobre os dados consolidados na fase `verify`. **Se a cobertura ficar abaixo de 90%, o build falha.** Nenhuma classe da aplicação foi excluída da medição.

### Resultados medidos

Execução de `.\mvnw.cmd -B -ntp clean verify` em 26/11/2026: **BUILD SUCCESS**.

| Suíte | Testes | Aprovados | Falhas | Ignorados |
|---|---|---|---|---|
| Unitária | 113 | 113 | 0 | 0 |
| Camada web | 24 | 24 | 0 | 0 |
| Integração | 21 | 21 | 0 | 0 |
| **Total** | **158** | **158** | **0** | **0** |

| Dados de cobertura | Linhas | Branches |
|---|---|---|
| Somente unitários | 176/181 (97,24%) | 26/26 (100%) |
| Somente camada web | 100/181 (55,25%) | 6/26 (23,08%) |
| Somente integração | 149/181 (82,32%) | 11/26 (42,31%) |
| **Consolidado** | **179/181 (98,90%)** | **26/26 (100%)** |

As duas linhas não cobertas no consolidado pertencem ao método `main` de `ApiConcessionariaApplication`, que apenas inicia a aplicação.

## Testes de carga (Grafana k6)

Serão adicionados nas próximas fases do projeto (Smoke Test, Average Load Test e Stress Test).
