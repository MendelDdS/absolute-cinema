# Plano de implementação — Sistema de reserva de assentos (cinema)

Projeto de estudo que simula uma implementação real: decisões de produção no código; simplificações apenas no ambiente local, sempre identificadas.

---

## 1. Visão geral

Sistema de reserva de assentos para sessões de cinema, dividido em 4 microsserviços que se comunicam por eventos no Kafka.

| Serviço | Responsabilidade |
|---|---|
| `catalog-service` | Filmes, salas (mapa de assentos) e sessões |
| `booking-service` | Reserva temporária de assentos, confirmação e expiração |
| `transactions-service` | Processamento do pagamento (gateway simulado) |
| `ticket-service` | Emissão e validação de ingressos |

### Fluxo de eventos

```
catalog-service ──SessionScheduled──▶ booking-service
booking-service ──PaymentRequested──▶ transactions-service
transactions-service ──PaymentApproved / PaymentRejected──▶ booking-service
booking-service ──BookingConfirmed──▶ ticket-service
```

### Tópicos Kafka

| Tópico | Produtor (dono) | Consumidor |
|---|---|---|
| `catalog.session.scheduled` | catalog | booking |
| `booking.payment.requested` | booking | transactions |
| `transactions.payment.result` | transactions | booking |
| `booking.booking.confirmed` | booking | ticket |
| `<tópico>.dlq` | — | um por consumidor |

Regras: o serviço produtor cria o tópico (bean `NewTopic`); a chave da mensagem é o ID do agregado (ordem garantida por agregado).

---

## 2. Stack

- Java 21 ou 25 (LTS), Spring Boot, Maven (monorepo com `../pom.xml` agregador; cada serviço com seu Maven Wrapper)
- PostgreSQL 18 (um container por serviço), Flyway
- Apache Kafka 4.x em modo KRaft, Kafka UI (kafbat)
- Testes: JUnit 5, AssertJ, Testcontainers, ArchUnit
- Docker Compose para o ambiente local
- `uuid-creator` para UUID v7 (no JDK 26+, `UUID.ofEpochMillis`)

---

## 3. Decisões de arquitetura

### 3.1 Arquitetura hexagonal por serviço
Cada microsserviço é um hexágono independente. Regras:
- **Domínio** sem nenhuma dependência de framework (verificado com ArchUnit).
- **Application** (casos de uso e portas) não depende de adapters (web, JPA, Kafka).
- **Adapters de entrada** nunca chamam **adapters de saída** diretamente; sempre passam por um caso de uso.

### 3.2 Estrutura de pacotes (por camada, agregados dentro do domínio)
```
com.cinema.<serviço>/
├── <Serviço>Application.java
├── domain/
│   ├── model/<agregado>/      # entidades, value objects, eventos de domínio
│   ├── model/shared/          # value objects compartilhados (ex.: Money)
│   └── exception/
├── application/
│   ├── port/in/               # interfaces de casos de uso + commands
│   ├── port/in/query/         # interfaces de consulta + filtros
│   ├── port/out/              # repositórios e publicadores (interfaces)
│   ├── port/out/query/        # repositórios de leitura (quando necessários)
│   ├── query/                 # views (modelos de leitura)
│   ├── service/               # implementações dos casos de uso
│   ├── service/query/
│   └── exception/             # NotFoundException e derivadas
├── adapter/
│   ├── in/web/                # controllers, DTOs de request, GlobalExceptionHandler
│   ├── in/kafka/              # consumers
│   └── out/
│       ├── persistence/       # adapters, entity/, repository/, mapper/
│       ├── outbox/            # publisher (porta) + relay
│       └── kafka/message/     # contratos das mensagens
└── config/                    # beans de infraestrutura (tempo, Kafka, casos de uso)
```
Testes espelham os pacotes em `src/test/java`.

### 3.3 Decisões de domínio
- **Construtor privado + `create` / `restore`**: objetos nunca existem inválidos; `restore` reconstrói dados do banco sem regras de criação.
- **IDs como `record`** (`MovieId`, `RoomId`…), **UUID v7 gerado na aplicação**: objeto nasce com ID, não adivinhável na URL/QR Code, único entre serviços, ordenado no índice.
- **Agregados se referenciam por ID**, não por objeto.
- **Tempo**: `Instant` para momentos, `Duration` para durações, `LocalDate` + `ZoneId` para "dia do cinema", `Clock` injetado para o "agora". Banco em `TIMESTAMPTZ`.
- **Value objects**: `Money` (não negativo, 2 casas), `Seat` (fileira A–Z, número > 0).

### 3.4 Escrita × leitura (CQRS leve)
- Escrita passa pelo domínio (repositórios devolvem agregados).
- Leitura devolve **views** prontas para tela.
- Repositório de leitura separado **só quando o agregado não atende a tela** (joins/agregações). Ex.: `SessionQueryRepository` (join sessão + filme + sala). Filmes e salas reutilizam o repositório de escrita (`findAll`).

### 3.5 Persistência
- **Database per service**: cada serviço tem seu container PostgreSQL; o serviço gerencia o schema com Flyway; o provisionamento é da infraestrutura.
- Entidades JPA separadas do domínio; mappers manuais (Data Mapper).
- `ddl-auto: validate`, `open-in-view: false`.
- Regras críticas também no banco: `CHECK`, `UNIQUE` e **exclusion constraint** (`sessions_no_overlap`) contra sobreposição de sessões.
- Violação de constraint traduzida no adapter para exceção de domínio (`saveAndFlush` + SQLState `23P01`).
- Migrations aplicadas nunca são editadas; mudanças entram como nova versão.

### 3.6 Mensageria
- **Transactional Outbox**: evento gravado na tabela `outbox` na mesma transação do agregado; `OutboxRelay` (`@Scheduled`, `FOR UPDATE SKIP LOCKED`) envia ao Kafka e marca `published_at`.
- **Contrato da mensagem separado do evento de domínio** (records em `adapter/out/kafka/message`, tipos simples, datas ISO 8601).
- Entrega **at-least-once**: header `eventId` (UUID v7) e **consumidores idempotentes** (tabela de eventos processados).
- `acks: all`; retry + **DLQ** nos consumidores.
- **Outbox genérico (✅ decidido):** cada linha guarda a mensagem pronta — `id` (eventId), `aggregate_id` (chave Kafka), `topic`, `event_type`, `payload JSONB` (contrato já serializado), `created_at`, `published_at`. O relay não conhece tipos de evento (reutilizável nos outros serviços) e o contrato fica congelado no momento do evento. Produtor com `StringSerializer`; `eventId` e `eventType` em headers.
- **Relay síncrono, para no primeiro erro (✅ decidido):** `send(...).get(timeout)` e só então marca `published_at`; se falhar, encerra o lote sem lançar exceção (o que já foi enviado fica marcado) e tenta de novo no próximo ciclo — preserva a ordem. `fixedDelay` (sem execuções sobrepostas), lote de 100.
- **Replicação:** local com 1 nó (`replicas(1)`); em produção, fator 3 + `min.insync.replicas=2` + `acks: all`. Replicação aumenta a disponibilidade do Kafka, mas não substitui o outbox (não cobre queda da aplicação entre o commit e o envio).
- **`eventId` em UUID v4 por ora (✅ decidido):** igual aos demais IDs; a ordem do relay vem de `created_at`. Migração para v7 continua como pendência geral.

### 3.7 API
- REST, erros em **Problem Details (RFC 9457)** via `GlobalExceptionHandler`:
  validação/`DomainException` → 400, `NotFoundException` → 404, conflitos de negócio → 409.
- DTOs de request separados dos commands; views podem ser respondidas diretamente.
- **Validação de entrada: ✅ Decidido — sintaxe no request, semântica no domínio.** Request usa Bean Validation só para presença/formato (`@NotNull` em campos de objeto + `@Valid`), que o `ResponseEntityExceptionHandler` já traduz em 400; regras de negócio (tamanhos, limites, preço não negativo, sobreposição) ficam só no domínio, sem duplicação. Motivo do refinamento (fatia de Sessão): campo de objeto ausente (`UUID`, `BigDecimal`, data) chegava nulo ao `requireNonNull` de `MovieId`/`Money`/command → `NullPointerException` → 500. Filmes e salas não precisam (campos `String` são validados pelo domínio; `int` ausente é rejeitado pelo Jackson 3).
- **Datas na entrada: ✅ Decidido — ISO 8601 com offset** (`"2026-11-20T19:00:00-03:00"`, `OffsetDateTime` no request → `toInstant()`). Legível na hora local e sem ambiguidade; o adapter não precisa do fuso do cinema. Respostas saem em UTC (`Instant`, sufixo `Z`).
- `POST` de criação responde `201 Created` + `Location`.

### 3.8 Anotações na camada `application` — ✅ Decidido: opção A (pragmática)
| Opção | Descrição |
|---|---|
| **A — Pragmática** ✅ | `@Service` + `@Transactional` nos services. Segue a hexagonal (núcleo não depende de adapters). Mais comum no mercado. |
| **B — Estrita** | Services sem anotações; beans e transações em `config/<Agregado>UseCaseConfig` com `TransactionTemplate`. Segue também a regra "núcleo sem framework". |

**Justificativa:** a hexagonal exige que o núcleo não dependa de atores externos (banco, mensageria, web); anotações de DI e transação são metadados de container, não infraestrutura, e podem ser removidas mecanicamente se necessário. A opção B cobraria `@Bean` + decorator + `TransactionTemplate` por caso de uso em troca de uma portabilidade que o projeto não usará. É a abordagem das referências de hexagonal com Spring (Hombergs, *Get Your Hands Dirty on Clean Architecture*). Os services continuam instanciáveis com `new` nos testes unitários.

**Regras (ArchUnit):**
- `domain` não depende de nada fora do JDK.
- `application` não depende de `adapter`, `config`, `jakarta.persistence`, `org.springframework.data`, Kafka nem web.
- `application` pode usar, do Spring, apenas `org.springframework.stereotype` e `org.springframework.transaction`.
- Proibido na `application`: `@Autowired` em campo, `@Value`, `ApplicationEventPublisher` e tipos de adapters.

---

## 4. Ambiente local (Docker Compose) ✅

- [x] `catalog-db` (5433), `booking-db` (5434), `transactions-db` (5435), `ticket-db` (5436) — `postgres:18-alpine`, volumes em `/var/lib/postgresql`, healthcheck
- [x] `kafka` (`apache/kafka`, KRaft, listeners `INTERNAL kafka:9092` / `EXTERNAL localhost:9094`, auto-criação de tópicos desligada)
- [x] `kafka-ui` em `http://localhost:8090`
- [x] `.env` com credenciais (simplificação local)

Conexões: pela IDE → `localhost:<porta>`; em container → nome do serviço + porta interna.

---

## 5. Forma de trabalho

Implementação em **fatias verticais por agregado**: cada fatia vai do domínio ao HTTP antes de começar a próxima, sempre implementando uma peça e, em seguida, quem a usa.

Ordem por fatia:
1. Domínio + testes unitários
2. Portas e casos de uso + testes com fakes
3. Migration, entidade JPA, repositório Spring Data, mapper, adapter de persistência
4. Adapter de entrada (controller, DTOs) + tratamento de erros
5. Teste manual (curl) e testes de integração (Testcontainers)

---

## 6. `catalog-service`

### 6.1 Base (todas as fatias)
- [x] Domínio: `Movie`, `Room`, `Seat`, `Session`, IDs, `Money`, exceptions
- [x] Testes unitários do domínio
- [x] Evento de domínio `SessionScheduled`
- [x] Casos de uso de escrita e consulta + testes com fakes (incluindo conversão de fuso)
- [x] Migrations `V1` (movies), `V2` (rooms, room_seats), `V3` (sessions + exclusion constraint)
- [x] Entidades JPA, repositórios Spring Data, mappers
- [x] Adapters de persistência (`Movie`, `Room`, `Session`, `SessionQuery`)
- [x] `application.yml` (datasource, `cinema.time-zone`) + `flyway-database-postgresql`
- [x] `TimeConfig` (`Clock`, `ZoneId`)
- [x] Leitura de filmes e salas reutiliza `MovieRepository`/`RoomRepository` (3.4); `MovieQueryRepository`/`RoomQueryRepository` removidos
- [x] Aplicação sobe contra o `catalog-db` (Flyway V1–V3 aplicadas, `ddl-auto: validate` ok)
- [x] Decisão 3.8 aplicada (opção A; services já anotados)
- [x] `HexagonalArchitectureTest` (ArchUnit 1.4.1): domínio só JDK; application só JDK + domain + `stereotype`/`transaction`; adapter.in não usa adapter.out

### 6.2 Fatia: Filme
- [x] `CreateMovieRequest` + `MovieController` (`POST /movies`, `GET /movies`, `GET /movies/{id}`)
- [x] `GlobalExceptionHandler` (Problem Details; herda `ResponseEntityExceptionHandler` para erros do Spring saírem no mesmo formato)
- [x] `LoggingSessionEventPublisher` temporário (para a aplicação subir antes do Outbox)
- [x] Teste manual com curl (201, 400, 404)

### 6.3 Fatia: Sala
- [x] `CreateRoomRequest` + `RoomController` (`POST /rooms`, `GET /rooms`, `GET /rooms/{id}`; o `GET` por id foi adicionado para o `Location` do `POST` apontar para um recurso que existe)
- [x] Teste manual (201, 200, 400 com 27 fileiras e nome > 100, 404)
- [x] Nome da sala limitado a 100 caracteres no domínio (coluna `VARCHAR(100)`)

### 6.4 Fatia: Sessão
- [x] `ScheduleSessionRequest` + `SessionController` (`POST /sessions`, `GET /sessions?movieId=&date=`, `GET /sessions/{id}`)
- [x] Tratamento de 409 (sobreposição)
- [x] Teste manual (201, 409, borda 21:50 aceita, filtros, 400 de validação/domínio, 404)

### 6.5 Outbox e Kafka
- [x] `V4__create_outbox.sql`
- [x] `OutboxEventJpaEntity`, `OutboxJpaRepository`
- [x] `SessionScheduledMessage` (contrato) + teste unitário do `from`
- [x] `OutboxSessionEventPublisher` (substitui o publisher temporário)
- [x] `OutboxRelay` + `KafkaConfig` (`NewTopic`, `@EnableScheduling`)
- [x] Verificar evento no Kafka UI (chave, headers, payload) e teste de falha (Kafka parado → 201, linha pendente, publicada ao voltar)

### 6.6 Testes de integração
- [x] Base com Testcontainers (`postgres:18-alpine`, `apache/kafka:4.4.0`, iguais ao compose) e `@ServiceConnection`; classe `IntegrationTest` (um contexto só, `TRUNCATE` antes de cada teste)
- [x] Persistência: constraint de sobreposição → `SessionOverlapException` (determinístico, chamando a porta com `Session.restore`, sem threads) + borda `[)` aceita
- [x] Web: sessões (201 + `Location`, 400 por campo ausente, 409, 404, 400 sem `date`)
- [x] Outbox: sessão agendada gera mensagem no tópico (chave, header `eventType`, payload)

---

## 7. `booking-service`

### Fatias (✅ decidido)
Cada fatia usa a anterior:
1. **7.0 Preparação ✅:** `application.yaml` (porta 8081, banco 5434, Kafka), configuração de execução no IntelliJ.
2. **7.1 Projeção de sessões ✅:** consumer de `SessionScheduled` → `sessions` + `session_seats`, idempotente (inbox), retry + DLQ.
3. **7.2 Reserva (hold):** agregado `Booking`, `POST /bookings`, garantia no banco, 409, teste de concorrência.
4. **7.3 Mapa de assentos ✅:** `GET /sessions/{id}/seats` com status.
5. **7.4 Expiração de holds ✅:** job com `Clock`.
6. **7.5 Cancelamento ✅:** `DELETE /bookings/{id}`.
7. **7.6 Pagamento**, em duas metades:
   - **7.6a Solicitação:** `POST /bookings/{id}/payment` → `PAYMENT_PENDING` + `PaymentRequested` via outbox.
   - **7.6b Resultado:** consumer de `PaymentApproved/Rejected` → `CONFIRMED`/`CANCELLED` + `BookingConfirmed`.

### Decisões da 7.1 (✅ decidido)
- **Sem biblioteca compartilhada entre serviços:** o booking tem a sua própria cópia de `Money`, `DomainException` e do contrato da mensagem. Uma lib comum acoplaria versões e deploys; o custo é duplicar classes pequenas.
- **Projeção mínima:** só o que o booking usa (`id`, `starts_at`, `price`, assentos). Se um dia precisar de mais campos, será preciso reprocessar eventos.
- **Assentos em tabela própria (`session_seats`)**, não em array: as reservas (7.2) terão chave estrangeira para ela, então o banco garante que só se reserva assento que existe.
- **Projeção imutável:** escrita só pelo consumer. O status do assento (livre, reservado) é derivado das reservas, não guardado na projeção — uma única fonte de verdade.
- **Idempotência com tabela `processed_events` (padrão Inbox)** no adapter de entrada Kafka, na mesma transação do efeito. O `eventId` é conceito de mensageria, então fica fora da `application`; o inbox mora em `adapter/in/kafka`, simétrico ao outbox em `adapter/out/outbox`.
- **Consumir como `String` e converter com `JsonMapper` no listener:** erro de JSON vira exceção no listener e segue o mesmo caminho de retry/DLQ que qualquer outra falha.
- **Retry + DLQ:** algumas tentativas com intervalo; depois, a mensagem vai para `catalog.session.scheduled.dlq`, criado pelo booking (quem produz no tópico o cria).

### Decisões da 7.2 (✅ decidido)
- **Uma reserva agrupa vários assentos da mesma sessão:** pagamento, expiração e cancelamento valem para o conjunto (tudo ou nada). Com uma reserva por assento, o cliente pagaria N reservas e uma poderia expirar sem as outras.
- **Sem identificação do cliente por ora:** o plano não prevê autenticação; o `bookingId` (UUID aleatório, não adivinhável) funciona como comprovante. Custo: quem tem o ID pode pagar ou cancelar. Revisitar se entrar autenticação.
- **`Booking.hold(session, seats, holdDuration, clock)` recebe a `Session`**, como o `Session.schedule(movie, room, ...)` do catalog: o domínio valida que os assentos existem na sessão e que ela não começou, e o `Booking` guarda só o `SessionId` (3.3).
- **Os cinco status no enum desde já** (`HELD`, `PAYMENT_PENDING`, `CONFIRMED`, `EXPIRED`, `CANCELLED`): o conjunto está definido acima e o `CHECK` da tabela é escrito uma vez. As transições entram em cada fatia.
- **Prazo do hold: 10 min, configurável (`booking.hold-duration`)**, com `expiresAt` calculado na criação. Por isso o bean `Clock` entra na 7.2, e não na 7.4. O prazo chega ao service num record do domínio, `BookingPolicy(Duration holdDuration)`, criado como bean no `config`: a `application` não pode usar `@Value` (ArchUnit), e um bean do tipo `Duration` puro ficaria ambíguo assim que surgisse outro.
- **Garantia no banco: `booking_seats` com índice único parcial `(session_id, seat_code) WHERE active`** e chave estrangeira `(session_id, seat_code)` → `session_seats`. `active` é derivado do status pelo mapper (a regra "quais status ocupam assento" fica no `BookingStatus`). Alternativa descartada: `SELECT ... FOR UPDATE` na sessão + checagem no service, que serializa todas as reservas da sessão (mesmo de assentos diferentes) e deixa a regra só no código.
- **Conflito = `SeatsUnavailableException extends DomainException`**, lançada pelo adapter ao traduzir a violação do índice → 409. Sem pré-checagem no service: ela não elimina a corrida (só o índice elimina) e custaria uma consulta por reserva; o mapa da 7.3 mostra os ocupados antes da escolha.
- **Assentos inseridos em ordem fixa** (o `BookingPersistenceMapper` ordena por código): reservas simultâneas com assentos em comum em ordens opostas formavam deadlock no índice (`40P01` → 500, após 1 s de espera). Com a mesma ordem em todas as transações, o perdedor espera o vencedor e recebe `23505` → 409. Alternativas descartadas: retry no deadlock (mantém a espera) e traduzir `40P01` para 409 (mascara outros deadlocks).
- **Ordem das partes igual à 7.1:** domínio → persistência → caso de uso → web.

### Decisões da 7.3 (✅ decidido)
- **Dois status no mapa, `AVAILABLE` e `OCCUPIED`:** o cliente só precisa saber se pode escolher o assento. Separar `HELD` de `SOLD` exporia o estado da compra de outros clientes sem ajudar na escolha.
- **"Ocupado" = linha em `booking_seats` com `active`:** a mesma coluna que o índice único usa para barrar a reserva, derivada de `BookingStatus.occupiesSeats()`. O mapa nunca mostra livre um assento que o `POST` rejeitaria. Até a 7.4, um hold vencido e ainda não expirado aparece ocupado (coerente com o `POST`).
- **Repositório de leitura próprio (`SeatMapQueryRepository`, 3.4):** a `Session` não conhece as reservas, e o mapa junta `session_seats` com `booking_seats`. Implementado com `JdbcTemplate` e SQL direto (as duas tabelas são `@ElementCollection`, sem entidade própria; o `JdbcTemplate` já era usado no `ProcessedEventInbox`). Alternativas descartadas: carregar sessão e reservas e cruzar em Java; `JdbcClient` (segundo estilo de acesso a dados para uma consulta só).
- **Lista vazia = 404:** toda sessão tem ao menos um assento (invariante do `Session`, único caminho de escrita da projeção). Alternativa descartada: consultar o `SessionRepository` antes (segunda consulta só para saber se existe).
- **Resposta: lista `[{code, status}]` na ordem da sala (`seat_order`)**, em `GET /sessions/{id}/seats` num `SessionController` novo.
- **Ordem das partes:** aplicação → persistência → web (sem domínio novo).

### Decisões da 7.4 (✅ decidido)
- **Job que grava `EXPIRED`, e não "expirar na leitura":** o índice parcial `booking_seats_active_uq ... WHERE active` só aceita condição imutável (`now()` não pode entrar). Enquanto `active` for `true`, o assento segue bloqueado; alguém precisa gravar a mudança.
- **O agendador é um adapter de entrada** (`adapter/in/scheduling`), que chama o `ExpireHoldsUseCase`, como o controller e o listener. A `application` não conhece agendamento (ArchUnit).
- **Transição no domínio: `Booking.expire(Clock)`**, só a partir de `HELD` e a partir do `expiresAt` (no instante exato já vence, a mesma borda da busca `expires_at <= now`). `status` deixa de ser `final`. Alternativa descartada: `UPDATE ... SET status = 'EXPIRED'` direto no banco (regra fora do domínio, espalhada pelo SQL a cada nova transição).
- **Seleção em lotes de 100, ordenados por `expires_at`, com `FOR UPDATE SKIP LOCKED`** (como o `OutboxRelay` do catalog): instâncias diferentes não expiram a mesma reserva, o job não espera reservas em uso, e a transação tem tamanho limitado; o resto fica para a execução seguinte.
- **Transições da 7.5 e da 7.6 carregam a reserva com `SELECT ... FOR UPDATE`**, para evitar *lost update* com o job (os dois leem `HELD`, um grava por cima do outro). Se o job travou primeiro, a outra transição espera e lê `EXPIRED`; se ela travou primeiro, o `SKIP LOCKED` faz o job pular a reserva. Alternativa descartada: trava otimista com `version` (exigiria carregar a versão pelo domínio e pelo mapper).
- **Ordem das partes:** domínio → persistência → caso de uso → agendador.
- **Agendador:** `fixedDelay` de 30 s (`booking.expiration.interval`), sem sobreposição de execuções; um lote por execução. Desligável com `booking.expiration.enabled=false` (`@ConditionalOnProperty`), que os testes de integração usam para não ter um job concorrendo com eles.

### Decisões da 7.5 (✅ decidido)
- **Cancelar só a partir de `HELD`:** com `PAYMENT_PENDING`, o pagamento já está a caminho do transactions; cancelar ali poderia cobrar o cliente sem lhe dar o assento. O `PAYMENT_PENDING` → `CANCELLED` do domínio é a recusa do pagamento (7.6), outra transição, com regra própria. `CONFIRMED` e `EXPIRED` não cancelam.
- **Sem checagem de prazo no `cancel()`:** um hold vencido que o job ainda não expirou pode ser cancelado; o efeito é o mesmo (assento liberado). Recusar daria erro a quem pediu exatamente o que ia acontecer.
- **Cancelar o que já está `CANCELLED` não faz nada (idempotente):** o `DELETE` é idempotente no HTTP (RFC 9110). Se a resposta do primeiro `DELETE` se perder e o cliente repetir, ele recebe 204 de novo, e não um erro sobre algo que deu certo.
- **Transição inválida = `InvalidBookingStateException extends DomainException` → 409:** o pedido é válido, mas conflita com o estado atual do recurso. O 400 do `DomainException` fica para dados inválidos. O `expire` passa a lançar a mesma exceção nos seus dois erros (status diferente de `HELD` e prazo ainda não vencido): os dois são conflito com o estado da reserva.
- **`DELETE /bookings/{id}` → 204, sem apagar a linha:** a reserva fica com `CANCELLED` (o `GET` continua mostrando). Alternativa descartada: `POST /bookings/{id}/cancel` (o plano já previa o `DELETE`, e para o cliente o hold deixa de existir).
- **Carga com trava: `findByIdForUpdate` em SQL nativo (`SELECT ... FOR UPDATE`) com `Propagation.MANDATORY`**, como o `findExpiredHolds`: o SQL fica explícito, e a trava sem transação seria solta na hora (autocommit). Alternativa descartada: `@Lock(PESSIMISTIC_WRITE)` no `findById` com `@EntityGraph`, que junta `booking_seats` com `LEFT JOIN` (o Postgres não aceita `FOR UPDATE` no lado opcional de um outer join).
- **Ordem das partes:** domínio → persistência → caso de uso → web.

### Decisões da 7.6a (✅ decidido)
- **7.6 dividida em duas metades:** a solicitação (7.6a) funciona e é testável sozinha (a mensagem chega ao tópico); o resultado (7.6b) depende de um tópico do transactions, que ainda não existe. Cada metade fecha com a suíte verde.
- **`Booking.requestPayment(Session, Clock)` muda o status e devolve o evento `PaymentRequested`:** a transição e o evento não podem existir um sem o outro; devolvendo o evento, não há como mudar o status sem gerá-lo. No catalog, o evento é montado no service (`SessionScheduled.of`) porque a criação da sessão não é uma transição de status.
- **O valor é calculado no domínio: preço da sessão × número de assentos** (`Money.times(int)`). A `Session` entra no método por isso (o `Booking` guarda só o `SessionId`, 3.3). Sessão diferente da reserva = `IllegalArgumentException` (erro de programação → 500, não erro do cliente).
- **Só a partir de `HELD` e antes do prazo** (`now < expiresAt`; no instante exato já venceu, a mesma borda do `expire`). Depois do prazo, a reserva continua `HELD` até o job expirá-la. Status é conferido antes do prazo, para a mensagem dizer o status quando os dois falham.
- **Repetir o pedido dá 409, e não sucesso:** o `POST` não é idempotente no HTTP, e tratá-lo como tal exigiria distinguir o primeiro pedido (gera evento) da repetição (não gera). Quem perdeu a resposta consulta o `GET /bookings/{id}`. O transactions também deduplica pelo `bookingId` (seção 8).
- **Resposta `202 Accepted` + `Location: /bookings/{id}`:** o pagamento é processado depois, por outro serviço; o cliente acompanha o status pelo `GET`.
- **Contrato `PaymentRequestedMessage(bookingId, amount, occurredAt)`:** só o que o transactions precisa (chave de idempotência e valor). Moeda implícita (BRL), como no `Money`. Sem dados de cartão: num sistema real, o pagamento usaria um token do provedor; o gateway aqui é simulado.
- **Outbox próprio no booking**, cópia do catalog (sem biblioteca compartilhada, 7.1): `V4__create_outbox.sql`, entidade, repositório, relay e publisher. Diferença: o publisher usa `Propagation.MANDATORY` (o evento só pode ser gravado na transação da mudança de status).
- **Sem prazo para `PAYMENT_PENDING` por ora:** o job só expira `HELD`; se o transactions nunca responder, os assentos ficam presos. Pendência: timeout de pagamento.
- **Ordem das partes:** domínio → outbox → caso de uso → web.

### Domínio
- `Booking` (agregado): `HELD` → `PAYMENT_PENDING` → `CONFIRMED`; `HELD` → `EXPIRED`; `PAYMENT_PENDING` → `CANCELLED`; `HELD` → `CANCELLED`
- `SeatHold` / reserva de assento com prazo de expiração
- Regra: um assento só pode estar em uma reserva ativa por sessão

### Implementação
- [x] Consumer de `SessionScheduled` → projeção local de sessões e assentos (idempotente)
- [x] `POST /bookings` (hold) com garantia no banco (constraint parcial / lock) → 409 em conflito
- [x] `GET /sessions/{id}/seats` (mapa com status)
- [ ] `POST /bookings/{id}/payment` → `PAYMENT_PENDING` + `PaymentRequested` via Outbox
- [ ] Consumer de `PaymentApproved/Rejected` → `CONFIRMED`/`CANCELLED` + `BookingConfirmed` via Outbox
- [x] Job de expiração de holds (`Clock` injetado)
- [x] `DELETE /bookings/{id}` (cancelamento)
- [x] Tabela de eventos processados (idempotência), retry + DLQ
- [x] Testes de concorrência (dois clientes, mesmo assento)

---

## 8. `transactions-service`

- [ ] Domínio: `Transaction` (`PENDING`, `APPROVED`, `REJECTED`), `IdempotencyKey` (= `bookingId`, `UNIQUE` no banco)
- [ ] Porta `PaymentGateway` + `FakePaymentGatewayAdapter` (regras simuladas de aprovação/recusa)
- [ ] Consumer de `PaymentRequested` (idempotente)
- [ ] Resultado publicado via Outbox em `transactions.payment.result`
- [ ] Sem API pública (apenas Actuator)

---

## 9. `ticket-service`

- [ ] Domínio: `Ticket`, `TicketCode` único, status `VALID` / `USED`
- [ ] Consumer de `BookingConfirmed` → um ingresso por assento (idempotente)
- [ ] `GET /tickets?bookingId=`
- [ ] `POST /tickets/{code}/validate` → 409 se já utilizado

---

## 10. Transversal

- [ ] ArchUnit em todos os serviços
- [ ] Actuator: `health` (liveness/readiness) para healthchecks
- [ ] springdoc-openapi (`/v3/api-docs`) para gerar tipos do frontend
- [ ] Dockerfile multi-stage por serviço + serviços no `../docker-compose.yml` (profile `docker`)
- [ ] Configuração 100% por variáveis de ambiente; logs em stdout; serviços stateless
- [ ] Limpeza periódica de eventos publicados no Outbox

---

## 11. Frontend

React + TypeScript + Vite + Tailwind v4 + shadcn/ui + React Router + TanStack Query + React Hook Form/Zod + MSW + Vitest/Playwright.

- [ ] Fluxo do cliente: em cartaz → sessões → mapa de assentos → checkout com contagem regressiva → status do pagamento (polling) → ingressos com QR Code
- [ ] Área administrativa: filmes, salas, sessões, validação de ingressos
- [ ] Proxy do Vite para os serviços; mocks com MSW até o backend estar pronto

---

## 12. Futuro

- **AWS (teoria + mock)**: mapeamento para ECS Fargate/ECR, RDS PostgreSQL, MSK, Secrets Manager, CloudWatch, ALB/API Gateway, S3 + CloudFront; Terraform; LocalStack com S3 (PDF do ingresso), SES (e-mail) e Secrets Manager como novos adapters de saída.
- **Kubernetes (opcional)**: manifests em `k8s/`, kind/minikube, Helm charts para Kafka e PostgreSQL.
- Otimizações: `Persistable` nas entidades com ID atribuído (evita SELECT antes do INSERT).
