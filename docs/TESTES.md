# Testes automatizados

Este documento descreve a estratégia, a organização e os resultados dos testes automatizados da API Concessionária. Os testes de carga estão documentados em [k6/README.md](../k6/README.md).

## Sumário

- [Estratégia](#estratégia)
- [Ferramentas](#ferramentas)
- [Suítes de teste](#suítes-de-teste)
- [Classes e cenários](#classes-e-cenários)
- [Contrato de erros verificado](#contrato-de-erros-verificado)
- [Execução](#execução)
- [Cobertura de código (JaCoCo)](#cobertura-de-código-jacoco)
- [Resultados](#resultados)

## Estratégia

A suíte combina três níveis de teste, cada um com um objetivo diferente:

- **Unitários:** verificam regras de negócio, validações, mapeamentos e tratamento de exceções de forma isolada, sem contexto Spring e sem banco de dados. As dependências são substituídas por mocks do Mockito.
- **Camada web:** verificam o contrato HTTP da API (códigos de status, cabeçalhos, corpo JSON e formato dos erros) com o Spring MVC real e o serviço simulado.
- **Integração:** verificam a persistência real no H2 e o funcionamento da aplicação completa, incluindo a restrição de unicidade da placa no banco.

Todas as suítes cobrem cenários de **sucesso**, **falha** e **validação de dados**. Os testes seguem estas convenções:

- Padrão Arrange, Act, Assert, com nomes e `@DisplayName` em português.
- Testes parametrizados (`@ParameterizedTest`) para cenários semelhantes.
- Agrupamento por operação com `@Nested`.
- Nenhuma dependência da data atual: o ano máximo permitido é testado com `Clock.fixed`.
- Nenhuma dependência da ordem de execução, sem `Thread.sleep` e sem chamadas externas.
- Dados fictícios, centralizados em `DadosDeTeste`.

## Ferramentas

| Ferramenta | Versão | Uso |
|---|---|---|
| JUnit Jupiter | 6.1.3 | Estrutura dos testes, testes aninhados e parametrizados |
| Mockito | 5.24.0 | Isolamento de dependências (`@Mock`, `@MockitoBean`) |
| AssertJ / Hamcrest | 3.27.7 / 3.0 | Asserções |
| Spring Test / MockMvc | 7.1.0 | Testes da camada web e do fluxo HTTP completo |
| Hibernate Validator | gerenciado pelo Spring Boot | Validação real das restrições do DTO |
| H2 Database | gerenciado pelo Spring Boot | Banco em memória nos testes de integração |
| JaCoCo | 0.8.16 | Cobertura de linhas e branches |

O JUnit 6, adotado pelo Spring Boot 4, mantém a API Jupiter (`org.junit.jupiter.api`) do JUnit 5.

## Suítes de teste

As suítes são separadas por convenção de nome e executadas por plugins diferentes, cada uma gerando seus próprios dados de cobertura.

| Suíte | Padrão de nome | Plugin Maven | Contexto carregado |
|---|---|---|---|
| Unitária | `*Test.java` | Surefire (`default-test`) | Nenhum |
| Camada web | `*WebTest.java` | Surefire (`testes-web`) | Somente MVC (`@WebMvcTest`), serviço simulado com `@MockitoBean` |
| Integração | `*IT.java`, `*ApplicationTests.java` | Failsafe | H2 real (`@DataJpaTest`) ou aplicação completa (`@SpringBootTest`) |

Isolamento dos dados nos testes de integração: `@DataJpaTest` executa cada teste em uma transação revertida ao final; `VeiculoCrudIT` limpa o banco antes de cada teste.

## Classes e cenários

```text
src/test/java/br/com/concessionaria/api/
├── DadosDeTeste.java                        dados fictícios e builder de VeiculoRequest
├── ApiConcessionariaApplicationTests.java   inicialização do contexto
├── VeiculoCrudIT.java
├── config/ConfiguracaoTest.java
├── controller/VeiculoControllerTest.java
├── controller/VeiculoControllerWebTest.java
├── dto/VeiculoRequestValidacaoTest.java
├── exception/GlobalExceptionHandlerTest.java
├── repository/VeiculoRepositoryIT.java
├── service/VeiculoServiceTest.java
└── service/VeiculoServicePersistenciaIT.java
```

### Unitários (113)

| Classe | Testes | Cenários |
|---|---:|---|
| `VeiculoServiceTest` | 23 | **Cadastro:** veículo válido com mapeamento de todos os campos, placa normalizada, placa duplicada, ano acima do limite, ano exatamente no limite, fuso horário do relógio na virada do ano, conversão da violação de unicidade do banco, propagação de outras violações de integridade. **Listagem:** com veículos, vazia, ordenada por ID. **Consulta:** existente e inexistente. **Atualização:** todos os campos, mantendo a placa original, nova placa disponível, placa de outro veículo, ID inexistente, ano inválido, violação de unicidade na gravação. **Exclusão:** existente e inexistente. Em todos os cenários de erro, verifica-se que nada é gravado. |
| `VeiculoRequestValidacaoTest` | 69 | Veículo válido; marca, modelo e cor nulos, vazios, em branco e acima do limite; ano nulo, abaixo de 1886 e igual a 1886; placa nula, vazia, em 12 formatos inválidos e nos formatos antigo e Mercosul; normalização de minúsculas, espaços e hífen; quilometragem nula, negativa e zero; preço nulo, zero, negativo, com mais de 2 casas decimais e nos limites de precisão; status nulo. |
| `GlobalExceptionHandlerTest` | 13 | Veículo não encontrado, placa duplicada, ano inválido, erros de validação, JSON ilegível, parâmetro com tipo incompatível, violação de integridade e erro inesperado. Verifica a estrutura do ProblemDetail e a ausência de detalhes técnicos (SQL, classes de exceção, URLs de conexão). |
| `VeiculoControllerTest` | 6 | Chamadas diretas ao controller: `201` com `Location`, delegação de listagem, consulta, atualização e exclusão (`204` sem corpo), propagação de exceções. |
| `ConfiguracaoTest` | 2 | Bean de `Clock` e metadados do OpenAPI. |

### Camada web (24)

| Classe | Testes | Cenários |
|---|---:|---|
| `VeiculoControllerWebTest` | 24 | `POST` válido (`201`, `Location` e corpo), placa normalizada, dados inválidos, ano acima do limite, placa duplicada, violação de integridade, JSON malformado, status inválido, tipo incompatível, `Content-Type` incompatível (`415`), erro interno (`500`); `GET` de listagem com e sem veículos; `GET` por ID existente, inexistente e com ID inválido; `PUT` válido, inexistente, inválido e com placa duplicada; `DELETE` válido (`204` sem corpo) e inexistente; método não permitido (`405` com `Allow`); rota inexistente (`404`). |

### Integração (21)

| Classe | Testes | Cenários |
|---|---:|---|
| `VeiculoRepositoryIT` | 10 | Persistência com ID gerado, IDs crescentes, preço com 2 casas decimais, enum gravado como texto (verificado por SQL nativo), métodos de verificação de duplicidade, restrição única da placa, atualização, exclusão e ordenação. |
| `VeiculoServicePersistenciaIT` | 3 | Simula requisições concorrentes com a mesma placa: a verificação prévia é contornada e a restrição do H2 rejeita a gravação, que o serviço converte em `PlacaDuplicadaException` (cadastro e atualização). |
| `VeiculoCrudIT` | 7 | Ciclo completo via HTTP (cadastro, consulta, listagem, atualização e exclusão), `Location` válido, placa duplicada com formatação diferente, troca para placa de outro veículo, ano acima do limite, listagem ordenada e especificação OpenAPI. |
| `ApiConcessionariaApplicationTests` | 1 | Inicialização do contexto Spring. |

## Contrato de erros verificado

As respostas de erro seguem o padrão Problem Details (RFC 9457), com conteúdo `application/problem+json` e os campos `title`, `status`, `detail`, `instance` e `timestamp`, além de `erros` nos erros de validação. O campo `type` é omitido, o que pela RFC equivale a `about:blank`.

| Situação | HTTP |
|---|---|
| Campos inválidos ou ano acima do permitido | 400 |
| JSON malformado, tipo incompatível ou status inexistente | 400 |
| ID em formato inválido | 400 |
| Veículo não encontrado ou rota inexistente | 404 |
| Método HTTP não permitido | 405 |
| Placa já cadastrada | 409 |
| `Content-Type` diferente de JSON | 415 |
| Erro interno inesperado, sem detalhes técnicos | 500 |

## Execução

| Objetivo | Windows (PowerShell) | Linux / macOS |
|---|---|---|
| Todas as suítes, relatórios e verificação de cobertura | `.\mvnw.cmd clean verify` | `./mvnw clean verify` |
| Somente suítes unitária e web | `.\mvnw.cmd clean test` | `./mvnw clean test` |
| Uma classe específica | `.\mvnw.cmd test -Dtest=VeiculoServiceTest` | `./mvnw test -Dtest=VeiculoServiceTest` |

Ao usar `-Dtest`, a classe informada é executada pelas duas execuções do Surefire (unitária e web), por isso aparece duas vezes na saída. Depois de executar uma classe isolada, rode `clean verify` novamente para regenerar os relatórios de cobertura completos.

Resultados por classe: `target/surefire-reports/` (unitários e web) e `target/failsafe-reports/` (integração).

## Cobertura de código (JaCoCo)

Cada suíte grava seus próprios dados de cobertura, que depois são mesclados em um relatório consolidado. Os relatórios são gerados em HTML, XML e CSV, com cobertura de linhas e branches por pacote e por classe.

| Relatório | Local |
|---|---|
| Consolidado | `target/site/jacoco/index.html` (e `jacoco.xml`) |
| Somente unitários | `target/site/jacoco-unitario/index.html` |
| Somente camada web | `target/site/jacoco-web/index.html` |
| Somente integração | `target/site/jacoco-integracao/index.html` |

### Cobertura mínima

A regra está no `pom.xml` e é avaliada na fase `verify` sobre os dados consolidados:

```xml
<rule>
    <element>BUNDLE</element>
    <limits>
        <limit>
            <counter>LINE</counter>
            <value>COVEREDRATIO</value>
            <minimum>0.90</minimum>
        </limit>
    </limits>
</rule>
```

Se a cobertura de linhas ficar abaixo de 90%, o build falha. Nenhuma classe da aplicação é excluída da medição.

## Resultados

Execução de `mvnw clean verify` em 26/11/2026: **BUILD SUCCESS**.

| Suíte | Executados | Aprovados | Falhas | Ignorados |
|---|---:|---:|---:|---:|
| Unitária | 113 | 113 | 0 | 0 |
| Camada web | 24 | 24 | 0 | 0 |
| Integração | 21 | 21 | 0 | 0 |
| **Total** | **158** | **158** | **0** | **0** |

| Dados de cobertura | Linhas | Branches |
|---|---:|---:|
| Somente unitários | 176/181 (97,24%) | 26/26 (100%) |
| Somente camada web | 100/181 (55,25%) | 6/26 (23,08%) |
| Somente integração | 149/181 (82,32%) | 11/26 (42,31%) |
| **Consolidado** | **179/181 (98,90%)** | **26/26 (100%)** |

A suíte unitária sozinha já supera a cobertura mínima de 90%. A cobertura consolidada combina as três suítes.

### Linhas não cobertas

| Escopo | Classe | Linhas | Motivo |
|---|---|---:|---|
| Consolidado | `ApiConcessionariaApplication` | 2 | Corpo do método `main`, que apenas inicia a aplicação. Os testes de integração sobem o contexto pelo Spring Test, sem chamar `main`. |
| Somente unitários | `ApiConcessionariaApplication` | 3 | Método `main` e construtor da classe, executados apenas ao iniciar o contexto Spring. |
| Somente unitários | `Veiculo` | 2 | Construtor protegido sem argumentos, exigido pela especificação JPA e usado apenas pelo Hibernate (coberto pelos testes de integração). |
