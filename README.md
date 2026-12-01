# API Contract Tests (OpenAPI + REST Assured)

> [Versão em Português](#português) | [English Version](#english)

---

<a id="português"></a>
## Português

API pequena de catálogo de produtos em Java 21 + Spring Boot 3.5 acompanhada de especificação **OpenAPI 3.0.3** (`src/main/resources/openapi/catalog-api.yaml`) e suíte **REST Assured** com validação estrita de contrato (`OpenApiValidationFilter` do Atlassian Swagger Request Validator).

### O que o código implementa

- **Fonte de verdade do contrato**: `openapi/catalog-api.yaml` define rotas, parâmetros, códigos de status, `Content-Type`, cabeçalho `Location` e schemas com `additionalProperties: false` nas respostas de sucesso.
- **Suíte REST Assured com filtro OpenAPI**: toda chamada válida em `CatalogContractRestAssuredTest` passa pelo `OpenApiValidationFilter`, falhando automaticamente se a implementação devolver campo extra, omitir campo obrigatório, mudar tipo ou responder fora do `Content-Type` declarado.
- **Erros em `ProblemDetail` (RFC 7807)**: respostas `400`, `404`, `405`, `409`, `415` e `500` em `application/problem+json` via `ResponseEntityExceptionHandler`.
- **Paginação estável e segura**: DTO `PagedProductResponse` (`content`, `page`, `size`, `totalElements`, `totalPages`) com allowlist de campos de ordenação (`id`, `name`, `priceCents`, `createdAt`).
- **Dados de teste isolados**: o banco H2 é limpo no `@BeforeEach` e cada teste cria apenas os registros de que precisa.
- **Prova de detecção de quebra de contrato**: `ContractDriftDetectionTest` valida respostas deliberadamente divergentes (campo obrigatório removido, tipo alterado, campo extra não declarado e erro fora de `ProblemDetail`) contra `catalog-api.yaml` e garante que o validador falha em todos os casos.

### Endpoints

| Método | Caminho | Descrição |
|---|---|---|
| `POST` | `/api/v1/products` | Cria produto (`201 Created` + `Location`; `409` se SKU duplicado) |
| `GET` | `/api/v1/products?category=&page=0&size=20&sortBy=id` | Lista produtos paginados |
| `GET` | `/api/v1/products/{id}` | Busca produto por ID (`200` ou `404 ProblemDetail`) |
| `PUT` | `/api/v1/products/{id}` | Atualiza produto (`200`, `400` ou `404`) |
| `DELETE` | `/api/v1/products/{id}` | Remove produto (`204` ou `404`) |
| `GET` | `/openapi.yaml` | Serve a especificação OpenAPI 3.0.3 |

### Como rodar e testar

**Pré-requisitos:** Java 21. O Maven Wrapper está incluído.

**Linux / macOS:**
```bash
./mvnw -B clean verify
./mvnw spring-boot:run
```

**Windows (PowerShell 5.1+):**
```powershell
.\mvnw.cmd -B clean verify
.\mvnw.cmd spring-boot:run
```

### Como conferir que os testes falham se o contrato mudar

1. **Automatizado:** `ContractDriftDetectionTest` já roda no `clean verify` e valida 4 quebras reais contra `openapi/catalog-api.yaml`.
2. **Mutação manual na API:** renomeie temporariamente `priceCents` para `amountCents` em `ProductResponse.java` e rode `.\mvnw.cmd -B test -Dtest=CatalogContractRestAssuredTest` — o filtro `OpenApiValidationFilter` falha imediatamente reportando propriedade obrigatória ausente (`priceCents`) e propriedade adicional não permitida (`amountCents`).

### Exemplos rápidos (Windows PowerShell 5.1+)

```powershell
# 1. Criar um produto
$p = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/products" `
  -ContentType "application/json" `
  -Body '{"sku":"KB-01","name":"Mechanical Keyboard","category":"Peripherals","priceCents":12990,"currency":"USD"}'

# 2. Listar paginado
Invoke-RestMethod -Uri "http://localhost:8080/api/v1/products?page=0&size=10&sortBy=priceCents"

# 3. Atualizar e remover
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/api/v1/products/$($p.id)" `
  -ContentType "application/json" `
  -Body '{"name":"Mechanical Keyboard v2","category":"Peripherals","priceCents":13990,"active":true}'
Invoke-RestMethod -Method Delete -Uri "http://localhost:8080/api/v1/products/$($p.id)"

# 4. Baixar o contrato OpenAPI
Invoke-RestMethod -Uri "http://localhost:8080/openapi.yaml"
```

### Exemplos rápidos (Linux / macOS `curl`)

```bash
curl -s -X POST http://localhost:8080/api/v1/products \
  -H "Content-Type: application/json" \
  -d '{"sku":"KB-01","name":"Mechanical Keyboard","category":"Peripherals","priceCents":12990,"currency":"USD"}'

curl -s "http://localhost:8080/api/v1/products?page=0&size=10&sortBy=priceCents"
curl -s http://localhost:8080/openapi.yaml | head -n 15
```

### Decisões técnicas e limitações

- **Contrato escrito à mão (`catalog-api.yaml`)**: em vez de gerar a spec a partir do código Java (o que esconderia quebras acidentais de contrato), o arquivo YAML é mantido separadamente e validado contra a implementação em tempo de teste.
- **Banco H2 em memória + Flyway**: usado para execução local e testes offline isolados; dados não persistem após encerrar o processo.
- **Sem autenticação/autorização**: endpoints abertos para simplificar a demonstração de testes de contrato.
- **Validação de resposta em casos negativos**: nos testes que enviam propositalmente payloads inválidos para disparar `400`, a validação de *requisição* é desabilitada no filtro enquanto a validação da *resposta* (`ProblemDetail`) continua ativa.
- **Cobertura limitada às rotas exercitadas**: o filtro REST Assured valida apenas as rotas, métodos e status efetivamente chamados pela suíte de testes; uma rota nova adicionada fora do `catalog-api.yaml` e nunca chamada nos testes não é detectada automaticamente. Respostas HTTP genéricas de protocolo (`405`, `415`, `406`) são devolvidas em `ProblemDetail` pelo `ResponseEntityExceptionHandler`, mas não são repetidas em cada operação do YAML.

---

<a id="english"></a>
## English

Small product catalog API in Java 21 + Spring Boot 3.5 paired with an **OpenAPI 3.0.3** specification (`src/main/resources/openapi/catalog-api.yaml`) and a **REST Assured** test suite enforcing strict contract validation via Atlassian's `OpenApiValidationFilter`.

### What the code implements

- **Contract source of truth**: `openapi/catalog-api.yaml` defines paths, parameters, status codes, `Content-Type`, `Location` header, and response schemas with `additionalProperties: false` on success payloads.
- **REST Assured suite with OpenAPI filter**: every valid interaction in `CatalogContractRestAssuredTest` runs through `OpenApiValidationFilter`, failing immediately if the implementation adds undeclared fields, drops required fields, changes types, or violates `Content-Type`.
- **RFC 7807 `ProblemDetail` errors**: `400`, `404`, `405`, `409`, `415`, and `500` responses return `application/problem+json` via `ResponseEntityExceptionHandler`.
- **Stable, safe pagination**: `PagedProductResponse` (`content`, `page`, `size`, `totalElements`, `totalPages`) with an explicit allowlist for `sortBy` (`id`, `name`, `priceCents`, `createdAt`).
- **Isolated test data**: the H2 database is cleaned in `@BeforeEach` and each test seeds only its own records.
- **Proof of contract drift detection**: `ContractDriftDetectionTest` validates intentionally mutated responses (missing required field, changed type, undeclared extra field, non-`ProblemDetail` error) against `catalog-api.yaml` and asserts that the validator rejects all of them.

### Endpoints

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/v1/products` | Create product (`201 Created` + `Location`; `409` on duplicate SKU) |
| `GET` | `/api/v1/products?category=&page=0&size=20&sortBy=id` | List paginated products |
| `GET` | `/api/v1/products/{id}` | Retrieve product by ID (`200` or `404 ProblemDetail`) |
| `PUT` | `/api/v1/products/{id}` | Update product (`200`, `400`, or `404`) |
| `DELETE` | `/api/v1/products/{id}` | Delete product (`204` or `404`) |
| `GET` | `/openapi.yaml` | Serve the OpenAPI 3.0.3 specification |

### How to run and test

**Prerequisites:** Java 21. Maven Wrapper is included.

**Linux / macOS:**
```bash
./mvnw -B clean verify
./mvnw spring-boot:run
```

**Windows (PowerShell 5.1+):**
```powershell
.\mvnw.cmd -B clean verify
.\mvnw.cmd spring-boot:run
```

### How to verify tests fail on contract drift

1. **Automated:** `ContractDriftDetectionTest` runs during `clean verify` and verifies 4 distinct contract violations against `openapi/catalog-api.yaml`.
2. **Manual API mutation:** temporarily rename `priceCents` to `amountCents` in `ProductResponse.java` and run `.\mvnw.cmd -B test -Dtest=CatalogContractRestAssuredTest` — `OpenApiValidationFilter` fails immediately reporting a missing required property (`priceCents`) and an unexpected additional property (`amountCents`).

### Quick examples (Windows PowerShell 5.1+)

```powershell
# 1. Create a product
$p = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/products" `
  -ContentType "application/json" `
  -Body '{"sku":"KB-01","name":"Mechanical Keyboard","category":"Peripherals","priceCents":12990,"currency":"USD"}'

# 2. List paginated products
Invoke-RestMethod -Uri "http://localhost:8080/api/v1/products?page=0&size=10&sortBy=priceCents"

# 3. Update and delete
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/api/v1/products/$($p.id)" `
  -ContentType "application/json" `
  -Body '{"name":"Mechanical Keyboard v2","category":"Peripherals","priceCents":13990,"active":true}'
Invoke-RestMethod -Method Delete -Uri "http://localhost:8080/api/v1/products/$($p.id)"

# 4. Fetch the OpenAPI contract
Invoke-RestMethod -Uri "http://localhost:8080/openapi.yaml"
```

### Quick examples (Linux / macOS `curl`)

```bash
curl -s -X POST http://localhost:8080/api/v1/products \
  -H "Content-Type: application/json" \
  -d '{"sku":"KB-01","name":"Mechanical Keyboard","category":"Peripherals","priceCents":12990,"currency":"USD"}'

curl -s "http://localhost:8080/api/v1/products?page=0&size=10&sortBy=priceCents"
curl -s http://localhost:8080/openapi.yaml | head -n 15
```

### Technical decisions and limitations

- **Hand-authored OpenAPI spec (`catalog-api.yaml`)**: instead of generating OpenAPI from Java annotations (which can hide accidental breaking changes), the YAML contract is maintained separately and enforced at test time.
- **In-memory H2 + Flyway**: enables fast offline runs and isolated test data; state is not persisted across restarts.
- **No authentication/authorization**: endpoints are open to keep the contract testing focus clear.
- **Negative test filtering**: tests that intentionally send invalid payloads to trigger `400` disable *request* validation in the filter while keeping *response* (`ProblemDetail`) validation enabled.
- **Coverage scoped to exercised routes**: the REST Assured filter validates only routes, methods, and status codes actually invoked by the test suite; an undocumented route never called by tests is not automatically detected. Generic HTTP protocol errors (`405`, `415`, `406`) are returned as `ProblemDetail` by `ResponseEntityExceptionHandler` rather than repeated on every operation in the YAML.
