# Histórico do projeto

Diário do que foi feito no estudo, em ordem cronológica. O `git log` registra **o que mudou** em cada commit. Este arquivo registra também o que não aparece no código: decisões e seus motivos, conceitos estudados, problemas encontrados e como foram resolvidos.

Cada dia tem as seções: **Feito**, **Decisões**, **Conceitos estudados**, **Problemas e soluções** e **Pendências**. A entrada mais recente fica no fim.

---

## 2026-11-12

### Feito
- Leitura do projeto e criação do repositório Git (`.gitignore`, `.env.example`). O `.env` com as credenciais fica fora do Git.
- Revisão dos testes da `application`. O pacote foi trocado de `RuntimeException` genérica para exceções próprias.
- Construtor de `Movie` tornado privado: a criação passa por `create`/`restore`, como em `Room` e `Session` (`f3fd886`).
- Tabela `rooms_seats` corrigida para `room_seats` na V2 (`68c3ea9`).
- `application.yaml` configurado (`42f57ce`):
  - datasource via variáveis de ambiente;
  - `.env` importado com `spring.config.import`;
  - `ddl-auto: validate`;
  - `open-in-view: false`.
- Validação do tamanho máximo do título do filme (200) no domínio, com testes de valor-limite (`54668fa`).

### Decisões
- **Anotações do Spring na `application` (plano, 3.8): opção A.** `@Service` e `@Transactional` ficam nos services.
  - **Motivo:** é a prática comum em empresas que usam hexagonal com Spring. A alternativa B (config manual e decorators) custa uma classe extra por caso de uso, para um ganho pequeno.
  - **Como a fronteira continua protegida:** regras ArchUnit. A `application` só pode usar `org.springframework.stereotype` e `org.springframework.transaction`.
- **Regras de tamanho no domínio**, não só no banco.
  - **Motivo:** o erro aparece como `DomainException`, com mensagem clara, em vez de falhar no INSERT.
- **Migrations já aplicadas não se editam**; a correção da V2 só foi permitida porque ela ainda não tinha rodado em nenhum banco.
  - **Motivo:** o Flyway confere o checksum e se recusa a subir se uma migration aplicada mudar.

### Conceitos estudados
- `@Transactional` na classe (vale para todos os métodos; usado com `readOnly = true` nos services de leitura) versus no método (só nos métodos de escrita).
- Proxy do Spring e o problema de self-invocation: uma chamada interna, `this.metodo()`, não passa pelo proxy e por isso ignora o `@Transactional`.
- Padrão Decorator (base da opção B).
- `String.formatted(...)` e os placeholders `{}` do SLF4J.
- Constante `static final` na classe versus variável local.
- Testes de valor-limite: 200, 201, e 200 com espaços nas pontas.
- Quebra de linha no fim do arquivo (caractere invisível; o Git mostra `\ No newline at end of file` quando falta).
- Mapeamento de portas do Docker: `5433:5432` (porta do host : porta do container).

### Problemas e soluções
- **Anotações removidas e depois recolocadas.**
  - Instruções da opção B foram passadas antes de a decisão ser tomada.
  - Corrigido recolocando as anotações.

---

## 2026-11-13

### Feito
- `SessionPersistenceAdapter` implementado (`8d7277f`): `saveAndFlush` mais a tradução do SQLState `23P01` para `SessionOverlapException`.
- `SessionQueryPersistenceAdapter` implementado, com projeções JPQL que juntam sessão, filme e sala (`8d7277f`).
- Portas `MovieQueryRepository` e `RoomQueryRepository` removidas (`88b735d`):
  - a leitura de filmes e salas passa a usar `MovieRepository`/`RoomRepository` com `View.from`;
  - campo de `RoomView` renomeado de `title` para `name`;
  - criado `MovieQueryServiceTest`.
- `LoggingSessionEventPublisher` criado como publicador temporário (`c8ee63f`).
- **A aplicação subiu pela primeira vez:** Flyway V1–V3 aplicadas, `ddl-auto: validate` passou, Tomcat na porta 8080.
- 35 testes unitários passando.
- `HexagonalArchitectureTest` com ArchUnit 1.4.1. Fecha a seção 6.1 do plano. Contém 3 regras:
  - o `domain` só depende do JDK;
  - a `application` só depende do JDK, do `domain` e de `stereotype`/`transaction` do Spring;
  - `adapter.in` não usa `adapter.out`.
- Fatia de Filme (6.2): `CreateMovieRequest`, `MovieController` (`POST`, `GET` lista, `GET` por id) e `GlobalExceptionHandler` com Problem Details.
  - Testado com curl.
  - Respostas de sucesso: 201 com `Location`, 200 nos dois `GET`.
  - Respostas de erro:
    - 400 vindo do domínio;
    - 400 para JSON malformado ou sem `durationMinutes`;
    - 400 para UUID inválido;
    - 404 para filme inexistente.
- Fatia de Sala (6.3): `CreateRoomRequest` e `RoomController` (`POST`, `GET` lista, `GET` por id). Testado com curl. Junto com ela:
  - nome da sala limitado a 100 caracteres no domínio, com teste escrito antes da correção (sem o limite, o Postgres rejeitaria e o cliente receberia 500);
  - `RoomQueryUseCase.get` criado para o `Location` do `POST` apontar para um recurso que existe;
  - testes `RoomQueryServiceTest` e `CreateRoomServiceTest`.

### Decisões
- **Repositório de leitura separado só quando o agregado não atende a tela** (plano, 3.4).
  - Filmes e salas já têm exatamente os dados das telas, então uma porta separada seria duplicação.
  - Sessões mantêm `SessionQueryRepository`, porque a tela junta três tabelas.
- **O SQLState `23P01` fica no adapter de persistência.**
  - **Motivo:** traduzir erro técnico em erro de domínio é responsabilidade do adapter. A `application` só conhece `SessionOverlapException`.
  - A constraint `EXCLUDE` é a única proteção contra duas requisições simultâneas, por isso o erro não é "adivinhado": ele é a forma como o banco avisa de uma corrida que a query `findOverlapping` não consegue evitar.
- **Regras do ArchUnit como lista do que é permitido (`onlyDependOnClassesThat`) para `domain` e `application`.**
  - **Motivo:** uma lista de proibições só pega o que alguém lembrou de proibir. A lista de permissões pega qualquer dependência nova, como Lombok, Jackson, `@Value` ou `@Autowired`.
  - Para `adapter.in` a regra é uma proibição, porque o controller pode depender de muita coisa (web, validação). Ela usa `allowEmptyShould(true)` porque o pacote ainda não existe.
- **Validação da entrada HTTP só no domínio** (plano, 3.7). Não há Bean Validation nos requests.
  - **Motivo:** a regra fica em um lugar só e já está testada. Com validação também no request, o limite de 200 caracteres ficaria duplicado e poderia divergir.
  - **Custo aceito:** os erros vêm um de cada vez.
  - **Quando revisar:** se surgir um front-end com formulário ou documentação OpenAPI.
- **`saveAndFlush` em vez de `save`.**
  - **Motivo:** força o INSERT dentro do método, para que a exceção apareça ali, onde pode ser traduzida, e não no commit, fora do adapter.

### Conceitos estudados
- Sobreposição de sessões verificada em três camadas: a query, `Session.ensureNoOverlapWith` e a constraint `EXCLUDE USING gist`.
- `DataIntegrityViolationException.getMostSpecificCause()` e SQLState.
- SELECT extra do `merge` quando o ID é atribuído pela aplicação. Correção futura: `Persistable`.
- Dual write e Transactional Outbox, que vão substituir o publicador em log.
- ArchUnit:
  - analisa bytecode, então um import sem uso não conta como dependência;
  - `pacote..` inclui os subpacotes, e sem o `..` o padrão vale só para o pacote exato (foi a causa de 83 violações falsas na primeira versão);
  - `DoNotIncludeTests` tira os fakes e o JUnit da análise;
  - vale ver a regra falhar de propósito, para saber que ela verifica alguma coisa.
- Organização por **dono do contrato**, não por quem usa a classe.
  - Teste para decidir: "se o HTTP fosse trocado por outra entrada, a classe continuaria existindo?" Se sim, ela fica na `application` (`MovieView`, `CreateMovieCommand`). Se não, fica no adapter (`CreateMovieRequest`, `GlobalExceptionHandler`).
- `@ExceptionHandler(NotFoundException.class)` também captura as subclasses. Por isso a classe base abstrata permite um único handler de 404 para todos os casos.
- `POST` responde 201 + `Location` e corpo vazio: um command devolve só o ID.
- Jackson 3 (Spring Boot 4): `FAIL_ON_NULL_FOR_PRIMITIVES` vem ligado por padrão. Um `int` ausente no JSON vira 400 ("Failed to read request"), e não `0` como no Jackson 2.
- Qualidade de testes:
  - o nome da classe de teste deve corresponder à classe testada, porque é a primeira pista quando o teste falha;
  - valores do cenário não devem coincidir (numa sala 1×1, a capacidade 1 não distingue fileiras de assentos; numa 2×3, o 6 distingue);
  - um teste de valor-limite usa o primeiro valor inválido (101), não um valor qualquer acima do limite;
  - o teste com espaços nas pontas que precisa ser **aceito** é o único que prova que o `strip()` acontece antes da contagem.
- `git status` com `AM`: parte do arquivo já está no stage. `git diff --cached --stat` mostra o que vai entrar no commit.

### Problemas e soluções
- **IntelliJ:** `password authentication failed for user "${CATALOG_DB_USER}"`.
  - Causa: a pasta de trabalho era a raiz, então o `../.env` não era encontrado, e o `optional:` escondia o erro.
  - Solução: Working directory = `$MODULE_WORKING_DIR$`.
- **`required a bean of type SessionRepository`:** erro esperado enquanto o adapter não existia. Resolvido com o `@Repository`.
- **Primeiro commit da série misturou assuntos.**
  - Versões antigas de alguns arquivos já estavam no stage, e o commit levou junto exclusões que deixavam o código sem compilar.
  - Desfeito com `git reset --mixed` (os commits eram locais e recentes) e refeito, conferindo cada commit com `git diff --cached --stat`.
- **O mesmo erro se repetiu nos commits da fatia de Sala.**
  - Causa: o `git diff --cached --stat` rodava no mesmo comando do commit, então a conferência vinha tarde demais.
  - Correção do processo: esvaziar o stage com `git reset` antes de montar os commits e conferir o stage **antes** de rodar `git commit`, em passos separados.

### Pendências
- Fatia de Sessão (6.4): `ScheduleSessionRequest`, `SessionController` e o handler 409 para `SessionOverlapException`.
- Asserts extras em `failsWhenRoomNotFound`: tipo `NotFoundException` e nada salvo ou publicado.
- Renomear `acceptTitleAtMaxLength` para `acceptsTitleAtMaxLength` (`MovieTest`).
- Teste faltando: o caso "não encontrado" de `SessionQueryService.get`.
- Divergências com o plano:
  - UUID v7;
  - nome `transaction-service` vs `transactions-service`;
  - versões das imagens do Testcontainers.

---

## 2026-11-14

### Feito
- Fatia de Sessão (6.4):
  - `ScheduleSessionRequest`, com `@NotNull` e `OffsetDateTime`;
  - `SessionController`, com `POST` com `@Valid`, `GET` com os filtros `date` (obrigatório) e `movieId` (opcional) e `GET` por id;
  - handler 409 para `SessionOverlapException`.
- Testado com curl:
  - 201;
  - 409 na sobreposição;
  - **borda aceita**: uma sessão que começa exatamente no fim da anterior é aceita nas três camadas, porque o domínio usa `isBefore` e o `tstzrange` usa `[)`;
  - 400 sem `date` ("Required parameter 'date' is not present.");
  - 400 por validação ("Invalid request content.");
  - 400 do domínio (preço negativo, sessão no passado);
  - 404.

### Conceitos estudados
- Uma sessão às 21:50 em Fortaleza (`00:50Z` do dia seguinte) aparece em `GET /sessions?date=<dia local>`, porque o dia é calculado no fuso do cinema.
- Sem `@Valid`, as anotações do request são ignoradas.
- `@RequestParam` é obrigatório por padrão e é o equivalente do `@NotNull` para parâmetros de URL.
- O nulo é tratado em três lugares, cada um com um papel:
  - o adapter web barra a entrada inválida do cliente (400);
  - o `requireNonNull` em commands e filtros pega erro de programação (NPE);
  - o domínio trata as regras de negócio (`DomainException`).
- Quando dois handlers servem para a mesma exceção, o Spring escolhe o da exceção mais específica (`SessionOverlapException` antes de `DomainException`).

### Decisões
- **Validação de entrada refinada: sintaxe no request, semântica no domínio** (plano, 3.7).
  - O request usa `@NotNull` + `@Valid` apenas para verificar se o campo veio.
  - As regras de negócio continuam só no domínio.
  - **Motivo:** na fatia de Sessão, campos de objeto ausentes (`UUID`, `BigDecimal`, data) chegavam nulos ao `requireNonNull` e viravam `NullPointerException` → 500.
  - **Alternativa rejeitada:** mapear `NullPointerException` para 400. Um bug real passaria a parecer erro do cliente.
- **`startsAt` em ISO 8601 com offset** (`OffsetDateTime` → `toInstant()`).
  - **Motivo:** quem lê enxerga a hora local, o valor não é ambíguo e o adapter não precisa do fuso do cinema.
  - **Alternativas:**
    - UTC puro: fácil errar a conta à mão;
    - hora local sem offset: ambígua em fusos com horário de verão, e o controller dependeria do fuso.
- **Outbox (plano, 3.6)**:
  - **Linha genérica com a mensagem pronta** (`topic`, `aggregate_id`, `payload` JSONB).
    - **Motivo:** o relay serve para qualquer evento, inclusive no `booking-service`, e o contrato fica congelado no momento do evento.
    - **Alternativa descartada:** o relay conhecer cada tipo de evento e montar a mensagem na hora do envio (um `switch` por tipo).
  - **Relay síncrono, parando no primeiro erro.**
    - **Motivo:** só marca o evento como publicado depois da confirmação do Kafka e preserva a ordem.
    - **Alternativa descartada:** envio assíncrono. Ou perde mensagem (se marcar antes da confirmação), ou complica (o callback roda fora da transação).
  - **`eventId` em UUID v4.**
    - **Motivo:** consistência com os outros IDs. O v7 fica para uma migração geral.

### Pendências
- ~~Outbox + Kafka (6.5): substituir o `LoggingSessionEventPublisher`.~~ Feito em 2026-11-18.

---

## 2026-11-18

### Feito
- Fatia de Outbox e Kafka (6.5):
  - `V4__create_outbox.sql`, com índice parcial nas linhas pendentes;
  - `OutboxEventJpaEntity` (payload JSONB via `@JdbcTypeCode(SqlTypes.JSON)` sobre `String`) e `OutboxJpaRepository` (`FOR UPDATE SKIP LOCKED`);
  - contrato `SessionScheduledMessage` + `SessionScheduledMessageTest`;
  - `OutboxSessionEventPublisher` grava o evento na mesma transação da sessão; o `LoggingSessionEventPublisher` foi apagado;
  - `OutboxRelay` (`@Scheduled(fixedDelay = 1000)`, lote de 100, envio síncrono) e `KafkaConfig` (`@EnableScheduling`, tópico `catalog.session.scheduled` com 3 partições).
- Verificado:
  - mensagem no tópico com chave = id da sessão e headers `eventId` e `eventType`;
  - `payload` gravado como objeto JSON no banco (a hipótese do mapeamento `String` → JSONB se confirmou);
  - **teste de falha:** com o Kafka parado, o `POST` respondeu 201 e a linha ficou com `published_at` nulo; ao subir o Kafka, foi publicada (~50 s depois da criação);
  - 48 testes passando, incluindo o ArchUnit. (Na hora foi informado "50": a soma incluía um relatório antigo do surefire.)

### Conceitos estudados
- **Dual write:** gravar no banco e publicar no Kafka são duas operações; uma pode falhar sem a outra. O outbox grava o evento na mesma transação da sessão, e o **relay** (retransmissor) leva o evento do banco ao Kafka.
- **Outbox não é fallback:** todo evento passa pela tabela, sempre. "Salvar só o que falhou" perde o evento se a aplicação cair entre o commit e o envio (o evento só existia na memória), quebra a ordem e cria um caminho de código raramente executado.
- **Replicação do Kafka complementa, não substitui:** aumenta a disponibilidade do broker, mas não cobre a queda da aplicação.
- **Polling vs CDC:** o relay consulta o banco a cada 1 s. A alternativa sem polling é CDC (Debezium lendo o log do Postgres), que exige um serviço a mais.
- **`FOR UPDATE SKIP LOCKED`:** trava as linhas lidas até o fim da transação e faz outra instância pular as travadas, em vez de esperar. A trava é liberada no commit ou no rollback (inclusive se a conexão cair).
- **Dirty checking:** entidades carregadas dentro da transação ficam gerenciadas; no commit, o Hibernate compara com o estado original e gera o `UPDATE`. Por isso o `markPublished` dispensa `save`. O commit é feito pelo proxy do `@Transactional` quando o método retorna.
- **Exceções do `Future.get`:** `ExecutionException` e `TimeoutException` são falhas de envio (log e tentar no próximo ciclo); `InterruptedException` é pedido de parada (reativar o sinal com `interrupt()` e sair). Nenhum caminho de erro pode chegar ao `markPublished`.
- **`JSONB` reordena as chaves** do objeto; em JSON a ordem não tem significado.
- Nome de tópico em classe de constantes: enum não aceita o ponto no nome e não serve em anotações (`@KafkaListener(topics = ...)`); `application.yaml` é para valores que mudam por ambiente, e o nome do tópico é contrato entre serviços.

### Decisões
- **Corrigir a V4 editando o arquivo, e não com uma V5.**
  - **Motivo:** a V4 só tinha rodado no banco local e não estava commitada. A regra "não editar migration aplicada" protege migrations compartilhadas.
  - **Como:** `DROP TABLE outbox` + `DELETE FROM flyway_schema_history WHERE version = '4'` no banco local.
  - **Custo:** passo manual. Se a V4 já estivesse no git, a única saída correta seria uma V5.
- **Limpeza do outbox fica para depois** (plano, seção 10): job que apaga linhas publicadas há mais de alguns dias. Hoje o índice parcial ignora as publicadas e o volume é mínimo.

### Problemas e soluções
- `Not a managed type: interface ...OutboxJpaRepository`: o primeiro tipo do `JpaRepository<...>` era a própria interface, e não a entidade.
- Construtor da entidade sem `eventType` e com `publishedAt`, e a chamada do publisher não compilava.
- V4 sem `event_type` e com `published_at NOT NULL`, já aplicada no banco local: ver a decisão acima.
- `required a single bean, but 2 were found`: o `LoggingSessionEventPublisher` ainda existia. Apagado.
- Mensagem "sumida" no Kafka UI: o tópico tinha sido criado como `catolog.session.scheduled` (erro de digitação na constante). Corrigido e o tópico errado apagado.
- `catch` trocados no relay: um `TimeoutException` marcaria o evento como publicado sem confirmação do Kafka. O teste com o Kafka parado não pegava o bug, porque essa falha chega como `ExecutionException`.
- `docker compose` precisa rodar na raiz do projeto, onde está o `docker-compose.yml`.

### Pendências
- 6.6: testes de integração, incluindo "sessão agendada gera mensagem no tópico", concorrência (23P01) e "POST sem campo → 400".
- Seção 10: limpeza das linhas publicadas do outbox.
- Pendências antigas: asserts extras em `failsWhenRoomNotFound`; renomear `acceptTitleAtMaxLength`; teste de "não encontrado" em `SessionQueryService.get`; divergências com o plano (UUID v7, nome do `transaction-service`, ~~versões das imagens do Testcontainers~~ feito em 2026-11-19).

---

## 2026-11-19

### Feito
- Testes de integração (6.6) no catalog:
  - `IntegrationTest`: classe base com `@SpringBootTest`, `@AutoConfigureMockMvc` e os containers, e `TRUNCATE` das tabelas antes de cada teste;
  - `SessionPersistenceAdapterIntegrationTest`: a constraint `EXCLUDE` rejeita sobreposição (traduzida para `SessionOverlapException`) e aceita sessões encostadas;
  - `SessionControllerIntegrationTest` com `MockMvcTester`: 201 + `Location`, 400 por campo ausente, 409, 404 e 400 sem `date`;
  - `OutboxRelayIntegrationTest`: a sessão agendada chega ao tópico com a chave, o header `eventType` e o payload.
- Imagens do Testcontainers fixadas em `postgres:18-alpine` e `apache/kafka:4.4.0` (as mesmas do compose) nos quatro serviços.
- 56 testes passando. Os containers sobem uma vez só na execução inteira.
- Seção 7 planejada: fatias 7.0 a 7.6 e decisões da 7.1 registradas no plano.
- 7.0 (booking): `application.yaml` com `.env`, banco 5434, Kafka e porta 8081; configuração de execução no IntelliJ. A aplicação sobe.
- 7.1, domínio da projeção: `Session` (`register`/`restore`), `SessionId`, `SeatCode` (regex `[A-Z][1-9][0-9]*`), cópias de `Money` e `DomainException`. 17 testes no booking (`SeatCodeTest` parametrizado com `@ValueSource` e `@NullAndEmptySource`).

### Conceitos estudados
- **Cache de contexto do Spring:** classes de teste com configuração idêntica reaproveitam o mesmo contexto (e os mesmos containers). Uma anotação a mais em uma classe cria outro contexto. Por isso a configuração fica toda na classe base, inclusive o `@AutoConfigureMockMvc`.
- **Isolamento por `TRUNCATE` no `@BeforeEach`:**
  - o banco é compartilhado entre os testes e o JUnit não garante a ordem, então cada teste começa limpo;
  - o lixo do último teste some com o container;
  - rollback com `@Transactional` não serve, porque o relay roda em outra thread e o teste da constraint precisa de commits reais.
- **Teste de concorrência determinístico:** com duas threads não se controla quem chega primeiro, e o teste poderia passar pela verificação do service sem tocar na constraint. Chamar a porta com `Session.restore` isola a última linha de defesa.
- **Problem Details:** o campo `detail` está em toda resposta de erro deste projeto, porque o handler herda de `ResponseEntityExceptionHandler`. `$.detail` é JsonPath (`$` = raiz).
- **Dado de teste escolhido de propósito:** com os assentos `A1..A4`, um `HashSet` também devolve a ordem certa (conferido), então o teste não provava o `LinkedHashSet`. Com `B1` primeiro, prova. Do mesmo jeito, `hasMessageContaining` garante qual regra lançou a `DomainException`: sem ela, um `SeatCode` inválido no próprio teste o faria passar.
- **`Clock.fixed` só serve quando é injetado no código testado.** A `Session` do booking não recebe `Clock`, então o teste usa uma constante `Instant`.
- **Awaitility:** repete uma asserção até passar ou estourar o tempo; serve para resultados assíncronos (relay a cada 1 s) no lugar de `Thread.sleep`.
- Um UUID malformado no JSON dá 400 ("Failed to read request") antes de chegar ao service. Para testar 404, o ID precisa ser válido e inexistente (`UUID.randomUUID()`).

### Decisões
- **Imagens fixas e iguais às do compose:** com `latest`, os testes mudariam de versão sozinhos.
- **`MockMvcTester` em vez de servidor HTTP real:** exercita a pilha inteira do Spring MVC, sem porta de rede; para esta API, o servidor real acrescentaria pouco.
- **Booking sem biblioteca compartilhada com o catalog:** `Money`, `DomainException` e o contrato da mensagem são copiados. Uma lib comum acoplaria versões e deploys dos serviços; o custo é duplicar classes pequenas.
- **Projeção mínima e imutável no booking, inbox para idempotência, retry + DLQ:** motivos no plano, seção 7.
- **Ordem da 7.1 trocada: persistência (Parte 2) antes do caso de uso (Parte 3).** Um `@Service` que depende de uma porta sem implementação impede o contexto do Spring de subir e quebraria o `BookingServiceApplicationTests`. A tabela `processed_events` foi para a Parte 4, junto com o consumer, que é quem a usa.
- **Aviso do Mockito ("self-attaching") ignorado por ora:** é só um aviso, no Java 25 tudo funciona. A correção (Mockito como `-javaagent` no surefire) exige configuração extra para o IntelliJ.

### Problemas e soluções
- `returnsNotFoundForUnknownMovie` recebia 400: `"000000-000000-000000"` não é UUID válido. Trocado por `UUID.randomUUID()`.
- `ticket-service` não compilava (string da imagem cortada). Corrigido.
- Contagem de testes errada desde a 6.5 (relatório antigo do surefire somado).
- Booking falhou com `password authentication failed for user "${BOOKING_DB_USER}"`: a configuração de execução nova estava com o Working directory padrão. Com `$MODULE_WORKING_DIR$`, o `../.env` é encontrado. Mesmo problema da configuração do catalog: toda configuração nova precisa desse ajuste.

### Pendências
- 7.1 (booking): Parte 2 (persistência + ArchUnit), Parte 3 (caso de uso `RegisterSession` com fake), Parte 4 (consumer com inbox, retry e DLQ).
- Seção 10: limpeza das linhas publicadas do outbox.
- Aviso do Mockito sobre carregamento dinâmico de agente: configurar `-javaagent` no surefire antes de uma versão do JDK que bloqueie agentes dinâmicos.
- Testes de integração de filmes e salas (só sessões têm, por enquanto), se valer a pena.
- Pendências antigas: asserts extras em `failsWhenRoomNotFound`; renomear `acceptTitleAtMaxLength`; teste de "não encontrado" em `SessionQueryService.get`; UUID v7; nome do `transaction-service`.

## 2026-11-23

### Feito
- 7.1, Parte 2 (persistência da projeção no booking):
  - porta `SessionRepository` (`save`, `findById`);
  - `V1__create_sessions.sql`: `sessions` e `session_seats` (PK `(session_id, seat_code)`, `UNIQUE (session_id, seat_order)`, `CHECK` com a mesma regex do `SeatCode`);
  - `SessionJpaEntity` com `@ElementCollection` + `@OrderColumn(name = "seat_order")`, `SessionJpaRepository` com `@EntityGraph` no `findById`, `SessionPersistenceMapper` e `SessionPersistenceAdapter`;
  - testes: classe base `IntegrationTest`, `SessionPersistenceAdapterIntegrationTest` (ordem B1, A1, A2 preservada após ida e volta ao banco) e `HexagonalArchitectureTest` com ArchUnit.
- 7.1, Parte 3 (caso de uso): `RegisterSessionUseCase` + `RegisterSessionCommand`, `RegisterSessionService` e o fake `InMemorySessionRepository`. Teste escrito antes, visto falhando com o service vazio, depois implementado.
- 7.1, Parte 4a (consumer com inbox):
  - `SessionScheduledListener` em `adapter/in/kafka`: lê o header `eventId`, marca o evento no inbox e chama o `RegisterSessionUseCase`; o payload chega como `String` e é convertido com `JsonMapper` para `SessionScheduledMessage` (cópia do contrato do catalog, com `toCommand()`);
  - `V2__create_processed_events.sql` e `ProcessedEventInbox`;
  - consumer com `group-id: booking-service` e `auto-offset-reset: earliest`;
  - teste de integração com Kafka real: evento → sessão salva; mesmo evento duas vezes → processado uma vez;
  - `allowEmptyShould(true)` removido do ArchUnit, porque `adapter.in` já tem classes.
- 26 testes passando no booking.

### Conceitos estudados
- **Proxy CGLIB e construtor visível:** o `@Repository` faz o Spring envolver o bean em um proxy de tradução de exceções. Esse proxy é uma subclasse gerada em tempo de execução e precisa chamar o construtor da classe-mãe; com o construtor `private`, o contexto não sobe ("No visible constructors"). Construtor privado é padrão do domínio; adapter é instanciado pelo Spring e precisa de construtor `public`.
- **`register`/`create` × `restore` (criação × reconstituição):** criar e reconstituir são momentos diferentes do ciclo de vida do agregado (Evans, *Domain-Driven Design*, cap. 6, "Reconstituting Stored Objects").
  - A criação gera a identidade e aplica regras e efeitos que só valem no nascimento (data no futuro, evento de domínio).
  - A reconstituição preserva o ID salvo e não reaplica essas regras: uma sessão já exibida violaria "começa no futuro" e deixaria de carregar; um evento de criação seria republicado a cada leitura.
  - As invariantes estruturais ficam no construtor privado e valem nos dois caminhos. Dois construtores não resolvem, porque as assinaturas podem ser iguais; o nome do *factory method* carrega a intenção (Bloch, *Effective Java*, item 1).
  - Na hexagonal, o `restore` é a porta oficial do adapter de persistência para montar o agregado, sem deixar um construtor público para qualquer camada.
  - No booking os dois corpos ainda são iguais (o ID vem do evento): a separação segue o modelo do catalog, onde a diferença já existe.
- **Teste visto falhando antes da implementação:** o service começa com o corpo vazio, que compila; os testes falham pelo motivo certo (nada salvo, nenhuma exceção). Isso prova que eles conseguem pegar o erro.
- **Assento inválido no meio da lista** (`B1`, `a1`, `A2`): prova que um código inválido derruba a sessão inteira, e o `count()` do fake (método só do fake, fora da porta) prova que nada foi salvo.
- **Entrega "pelo menos uma vez" do Kafka:** o offset é confirmado depois do processamento; se o serviço cair entre salvar e confirmar, a mensagem volta. Por isso o consumer precisa ser idempotente, e o inbox é o que garante isso.
- **Teste de duplicidade com dados escolhidos de propósito:**
  - a reentrega tem preço diferente (`99.00`): reenviada igual, o teste passaria mesmo sem inbox, porque o `save` de um ID existente faz `merge` e continua havendo uma sessão só;
  - não dá para esperar que "nada aconteça", então o teste espera uma terceira mensagem (a sessão marcadora). Com uma partição, quando ela aparece a reentrega já passou pelo listener;
  - conferido numa cópia sem o inbox: o teste falha com `expected 30.00 but was 99.00`.
- **ArchUnit com pacote vazio:** uma regra cujo `that()` não encontra nenhuma classe falha ("failed to check any classes"). Foi o que denunciou o teste copiado do catalog ainda apontando para `com.cinema.catalog`.

### Decisões
- **Tabela `session_seats`** (igual ao `room_seats` do catalog). A V1 já tinha sido aplicada com outro nome no banco local; o banco foi recriado antes da troca, então o checksum do Flyway confere.
- **Mapper usa `Session.restore`:** ler do banco é reconstituir, não registrar uma sessão nova.
- **Command com tipos do JDK (`UUID`, `Instant`, `BigDecimal`, `List<String>`):** a conversão para objetos de valor fica só no service, então dado inválido sempre vira `DomainException` no mesmo ponto; o listener (Parte 4) só traduz o formato de transporte. Mesmo padrão do `CreateRoomCommand` do catalog.
- **`register` retorna `void`:** quem chama é o consumer, que já tem o ID vindo no evento.
- **Sem checar "sessão já existe" no service:** o catalog publica cada sessão uma vez, com `eventId` único; reentregas trazem o mesmo `eventId` e o inbox da Parte 4 as descarta. Checar com `findById` custaria uma leitura por evento para duplicar essa garantia.
- **Inbox com `INSERT ... ON CONFLICT (event_id) DO NOTHING` via `JdbcTemplate`:** uma instrução marca o evento e diz se ele é novo (1 linha) ou repetido (0). Em entregas simultâneas, a segunda espera a primeira terminar e não insere nada, sem exceção nem retry. A alternativa JPA (`existsById` + `save`) faria 2 ou 3 consultas e terminaria a corrida em violação de chave e nova tentativa. Custo: SQL específico do Postgres.
- **Evento marcado antes do processamento, na mesma transação:** se o `register` falhar, o rollback desfaz também a marcação e a nova tentativa reprocessa. O `JdbcTemplate` participa da transação do `JpaTransactionManager` (mesma conexão).
- **`processed_at` com `DEFAULT now()`:** serve para uma limpeza futura do inbox; um bean `Clock` só para isso seria cedo (ele entra na 7.4).
- **`auto-offset-reset: earliest`:** com o padrão `latest`, um booking que sobe pela primeira vez ignora as sessões já publicadas, e no teste uma mensagem enviada antes de o consumer ficar pronto se perderia.
- **Tópico criado pelo teste (`NewTopic` no `TestcontainersConfiguration`), com 1 partição:** em produção quem cria é o catalog, que produz no tópico; o Kafka do compose não cria tópicos sozinho. Uma partição garante a ordem de que o teste de duplicidade depende.
- **`seatCodes` no command, mesmo nome do campo da mensagem do catalog:** a conversão no listener fica um mapeamento direto, sem tradução de nomes.

### Problemas e soluções
- Contexto não subia: construtor `private` no `SessionPersistenceAdapter`. Trocado para `public`.
- ArchUnit falhando: pacote `com.cinema.catalog` no teste copiado. Trocado para `com.cinema.booking`.
- Testes de integração com "Could not find a valid Docker environment": o Docker Desktop estava fechado.

### Pendências
- 7.1 (booking): Parte 4b (retry e DLQ `catalog.session.scheduled.dlq`).
- Exercício `returnsEmptyForUnknownSession` no `SessionPersistenceAdapterIntegrationTest`.
- Seção 10: limpeza das linhas publicadas do outbox.
- Aviso do Mockito sobre carregamento dinâmico de agente: configurar `-javaagent` no surefire.
- Testes de integração de filmes e salas, se valer a pena.
- Pendências antigas: asserts extras em `failsWhenRoomNotFound`; renomear `acceptTitleAtMaxLength`; teste de "não encontrado" em `SessionQueryService.get`; UUID v7; nome do `transaction-service`.

## 2026-11-24

### Feito
- 7.1, Parte 4b (retry e DLQ):
  - `KafkaConfig` do booking: tópico `catalog.session.scheduled.dlq` (`NewTopic`, 1 partição) e `DefaultErrorHandler` com `DeadLetterPublishingRecoverer`;
  - `FixedBackOff(1000, 2)`: até 3 tentativas com 1 s de intervalo; `JacksonException`, `IllegalArgumentException` e `DomainException` vão direto para a DLQ;
  - constante `KafkaTopics.SESSION_SCHEDULED_DLQ`; `SessionScheduledListener` passou a ser package-private;
  - testes: JSON inválido vai para a DLQ com os headers `eventId` e de tópico original, o consumer segue (sessão marcadora) e o inbox não fica marcado; assento inválido (`a1`) vai para a DLQ e nenhuma sessão é salva.
- 7.1 concluída. 28 testes passando no booking (`./mvnw clean test`).
- 7.2 planejada: decisões registradas no plano (seção 7).
- 7.2, Parte 1 (domínio): `BookingId`, `BookingStatus` (os cinco status) e `Booking` com `hold(session, seats, holdDuration, clock)` e `restore`. `BookingTest` com 5 testes, vistos falhando com `UnsupportedOperationException` antes da implementação. 33 testes passando no booking.

### Conceitos estudados
- **Erro permanente × transitório:** JSON inválido, header ausente e dado que o domínio rejeita falham igual em toda tentativa; repetir só atrasa a fila. Falhas de infraestrutura (banco fora do ar) podem passar na próxima tentativa, então só elas usam o retry.
- **Rollback desfaz a marcação do inbox:** a mensagem que foi para a DLQ não fica registrada em `processed_events`; se for corrigida e reenviada com o mesmo `eventId`, será processada.
- **Partição `-1` no destino da DLQ:** o padrão do Spring publica na mesma partição da mensagem original, o que exige que a DLQ tenha pelo menos tantas partições quanto o tópico de origem. Com `-1`, o Kafka escolhe a partição.
- **Mensagem de erro como pista:** `Assentos inexistentes na sessão: []` mostrava a exceção lançada com a lista vazia, ou seja, a condição estava invertida (faltava o `!`). Uma condição invertida numa regra de validação derruba os testes de caminho feliz e os de outras regras ao mesmo tempo.
- **Um teste de rejeição quebra uma regra só:** o `rejectsSessionAlreadyStarted` usava `Z9`, que também é inválido; passava só por causa da ordem das checagens no `hold`.
- **`requireNonNull` em todos os campos do construtor:** o `restore` recebe o que o mapper passar; sem a checagem, um campo esquecido vira um `NullPointerException` longe da causa.

### Decisões
- **Sufixo `.dlq`** (o padrão do Spring é `-dlt`): é o nome definido no plano, seção 1.

### Problemas e soluções
- Contexto não subia com `required a single bean, but 2 were found`: havia um `Session2PersistenceAdapter.class` em `target/classes` sem fonte em `src/` (sobra de uma renomeação). Nem o Maven nem o IntelliJ apagam `.class` órfão numa compilação incremental. Resolvido com `./mvnw clean test`; no IntelliJ, o equivalente é **Build > Rebuild Project**.

### Pendências
- 7.2, Parte 2 (persistência da reserva).
- Ao consumir um tópico novo (7.6), criar também o `<tópico>.dlq`: o Kafka não cria tópicos sozinho, e a publicação na DLQ falharia.
- Exercício `returnsEmptyForUnknownSession` no `SessionPersistenceAdapterIntegrationTest`.
- Seção 10: limpeza das linhas publicadas do outbox.
- Aviso do Mockito sobre carregamento dinâmico de agente: configurar `-javaagent` no surefire.
- Testes de integração de filmes e salas, se valer a pena.
- Pendências antigas: asserts extras em `failsWhenRoomNotFound`; renomear `acceptTitleAtMaxLength`; teste de "não encontrado" em `SessionQueryService.get`; UUID v7; nome do `transaction-service`.

## 2026-11-25

### Feito
- 7.2, Parte 2 (persistência da reserva):
  - `BookingStatus.occupiesSeats()` (`switch` exaustivo, sem `default`) + `BookingStatusTest` com `@EnumSource` (`names` e `mode = EXCLUDE`);
  - `SeatsUnavailableException` (domínio) e porta `BookingRepository` (`save`, `findById`);
  - `V3__create_bookings.sql`: `bookings` (`CHECK` com os cinco status) e `booking_seats` (`active`, FK `(session_id, seat_code)` → `session_seats`), índice único parcial `booking_seats_active_uq ... WHERE active`;
  - `BookingJpaEntity` + `BookingSeatJpaEmbeddable` (`@ElementCollection` de `@Embeddable`), `BookingJpaRepository` com `@EntityGraph`, `BookingPersistenceMapper` (`active` vem de `occupiesSeats()`) e `BookingPersistenceAdapter` (`saveAndFlush` + SQLState `23505` → `SeatsUnavailableException`);
  - `TRUNCATE` do `IntegrationTest` com as tabelas novas;
  - `BookingPersistenceAdapterIntegrationTest`: ida e volta; assento em comum (`A2`) rejeitado e a segunda reserva desfeita por inteiro; assento de reserva `EXPIRED` liberado; assento fora da sessão → `DataIntegrityViolationException` (não traduzida).
- O teste de conflito foi visto falhando com `DataIntegrityViolationException` antes da tradução no adapter.
- 42 testes passando no booking.
- 7.2, Parte 3 (caso de uso):
  - `BookingPolicy(Duration holdDuration)` no domínio (rejeita prazo não positivo) + `BookingPolicyTest` (borda: `Duration.ZERO`);
  - `TimeConfig` (`Clock.systemUTC()`) e `BookingConfig` (lê `booking.hold-duration: PT10M` e cria o `BookingPolicy`);
  - `NotFoundException` (abstrata) e `SessionNotFoundException` em `application/exception`;
  - `HoldSeatsUseCase` + `HoldSeatsCommand` (tipos do JDK), `HoldSeatsService` (`@Transactional`) e o fake `InMemoryBookingRepository`;
  - `HoldSeatsServiceTest`: reserva com `expiresAt` exato (prova o prazo e o `Clock`), sessão inexistente, código de assento inválido sem salvar nada.
- 46 testes passando no booking.

### Conceitos estudados
- **Objetivo do `BookingPolicy`:** levar um valor configurável (o prazo do hold) do `application.yaml` até o service sem a `application` depender do Spring para ler configuração. Caminho: YAML → `BookingConfig` (`@Value` + `Duration.parse`) → bean → construtor do service → `Booking.hold`. Um tipo com nome próprio evita a ambiguidade de um bean `Duration` genérico e valida o valor na subida da aplicação.
- **Duração ISO 8601:** `PT10M` = 10 minutos (`P` abre a duração, `T` marca a parte de horas); `PT1H30M` = 1 h 30 min.
- **`@Transactional` no service mesmo com uma escrita só:** o service é a fronteira do "tudo ou nada" do caso de uso. Sem a anotação, cada chamada de repositório tem a sua transação; na 7.6, status da reserva e linha do outbox ficariam em transações separadas (dual write).
- **Índice único parcial:** a unicidade vale só para as linhas que atendem ao `WHERE`. Reservas encerradas mantêm as linhas (histórico) sem bloquear o assento.
- **Campos `final` em entidade JPA:** o Hibernate cria a entidade pelo construtor vazio e preenche os campos por reflexão; `final` exige valor em todo construtor e a especificação do JPA proíbe campos persistentes `final`. A imutabilidade fica no domínio; a entidade é só o formato da tabela.
- **`@Embeddable` em `@ElementCollection`:** classe sem `@Id` cujas instâncias viram linhas da tabela da coleção; usado quando cada item tem mais de uma coluna.
- **`getMostSpecificCause()`:** a exceção do Spring embrulha a do Hibernate, que embrulha a do driver; só a mais profunda (`SQLException`) tem o SQLState.
- **Teste visto falhando com a mensagem certa:** `duplicate key ... booking_seats_active_uq ... (…, A2)` provou que o índice já protegia e que só faltava a tradução.
- **`TRUNCATE` com chaves estrangeiras:** o Postgres só trunca uma tabela referenciada se as tabelas que a referenciam estiverem no mesmo comando.

### Decisões
- **`status` como `String` na entidade:** a entidade não depende do domínio; a conversão fica só no mapper.
- **Tradução só pelo SQLState `23505`, sem o nome do índice:** ler o nome exigiria `PSQLException`, e o driver está com `scope` `runtime`. Nesse `save`, o único `23505` possível é o do índice. Custo: um índice único novo nessas tabelas exigirá checagem mais precisa.
- **`session_id` repetido em `booking_seats`:** o índice só usa colunas da própria tabela.
- **`hold` devolve `BookingId`:** o controller da Parte 4 precisa dele para o `Location`; o `register` da 7.1 devolve `void` porque lá o ID vem no evento.
- **Sem `try/catch` da `SeatsUnavailableException` no service:** ela atravessa o service, desfaz a transação e vira 409 na Parte 4.

### Pendências
- 7.2, Parte 4 (web: `POST /bookings`, `GET /bookings/{id}`, `GlobalExceptionHandler`).
- Ao consumir um tópico novo (7.6), criar também o `<tópico>.dlq`.
- Exercício `returnsEmptyForUnknownSession` no `SessionPersistenceAdapterIntegrationTest`.
- Seção 10: limpeza das linhas publicadas do outbox.
- Aviso do Mockito sobre carregamento dinâmico de agente: configurar `-javaagent` no surefire.
- Testes de integração de filmes e salas, se valer a pena.
- Pendências antigas: asserts extras em `failsWhenRoomNotFound`; renomear `acceptTitleAtMaxLength`; teste de "não encontrado" em `SessionQueryService.get`; UUID v7; nome do `transaction-service`.

## 2026-11-26

### Feito
- 7.2, Parte 4 (web):
  - `BookingController`: `POST /bookings` (201 com `Location: /bookings/{id}`) e `GET /bookings/{id}`;
  - `HoldSeatsRequest` (`@NotNull` em `sessionId` e `seatCodes`) com `toCommand()`;
  - leitura: `BookingQueryUseCase`, `BookingQueryService` (`@Transactional(readOnly = true)`), `BookingView.from(Booking)` e `BookingNotFoundException`;
  - `GlobalExceptionHandler` (estende `ResponseEntityExceptionHandler`, responde com `ProblemDetail`): `DomainException` → 400, `NotFoundException` → 404, `SeatsUnavailableException` → 409;
  - `BookingControllerIntegrationTest` (`MockMvcTester`): ida e volta pelo `Location`, assento já reservado (409), assento fora da sessão (400), `seatCodes` ausente (400), sessão inexistente (404), reserva inexistente (404).
- 52 testes passando no booking (`./mvnw clean test`).
- 7.2, Parte 5 (concorrência), em `HoldSeatsConcurrencyIntegrationTest`, no nível do caso de uso (o `HoldSeatsUseCase` do Spring, com a transação real):
  - 5a: 5 reservas simultâneas do `A1` → uma aceita, 4 `SeatsUnavailableException`, uma linha só em `bookings`. Passou de primeira;
  - 5b: `[A1, A2]` contra `[A2, A1]`, `@RepeatedTest(20)` → visto falhando (18 de 20 na execução do Claude, 20 de 20 na do usuário) com `CannotAcquireLockException: deadlock detected`;
  - correção no `BookingPersistenceMapper`: assentos ordenados (`.sorted()`) antes de virar linhas de `booking_seats`, com comentário explicando o motivo. 3 execuções seguidas da classe, 21 de 21, nenhum deadlock;
  - comentário do SQLState no `BookingPersistenceAdapter` corrigido (falava de `exclusion_violation` e `sessions_no_overlap`, herança do catalog).
- **7.2 concluída.** 73 testes passando no booking (`./mvnw clean test`).

### Conceitos estudados
- **O handler mais específico vence:** `SeatsUnavailableException` herda de `DomainException` e mesmo assim cai no handler de 409. O Spring escolhe o `@ExceptionHandler` cujo tipo está mais perto da exceção na hierarquia; a ordem dos métodos na classe não importa.
- **Duas mensagens de 400 do `ResponseEntityExceptionHandler`:** `Invalid request content.` = o JSON foi lido, mas a validação (`@Valid`) falhou; `Failed to read request` = o Jackson não conseguiu ler o corpo (JSON malformado ou tipo incompatível).
- **`@NotNull` basta em `seatCodes`:** lista vazia e código nulo já viram `DomainException` (400) no `Booking` e no `SeatCode`; `@NotEmpty` repetiria a regra fora do domínio.
- **Um teste de rejeição quebra uma regra só (de novo):** o teste de sessão inexistente usava `Z9`, que também é inválido, e só passava pela ordem das checagens no service.
- **Verificar o status protege o teste:** com o `]` faltando no JSON, o teste de sessão inexistente recebeu 400 em vez de 404. O `hasStatus` acusou o erro na própria linha.
- **Condição de corrida:** duas operações ao mesmo tempo cujo resultado depende de quem chega primeiro. Um teste sequencial (`rejectsSeatAlreadyHeld`) nunca abre duas transações juntas.
- **Disparo simultâneo:** `ExecutorService` em try-with-resources (o `close()` espera as tarefas, Java 19+), `CountDownLatch` como portão (todas param no `await()`, o `countDown()` solta juntas) e `Future.state()`/`exceptionNow()` para ler o resultado sem `try/catch`. Tentativas ≤ pool do Hikari (10), senão as threads esperam conexão e voltam a ser sequenciais.
- **Prova de sobreposição no log:** os 4 `duplicate key` da 5a saíram no mesmo milissegundo, de threads diferentes. As perdedoras ficaram esperando a transação da vencedora terminar ("ShareLock on transaction") e falharam juntas no commit dela.
- **Deadlock:** duas transações esperando uma pela outra. Com `[A1, A2]` × `[A2, A1]`, cada uma insere o primeiro assento e espera o da outra no índice único. O Postgres detecta após o `deadlock_timeout` (1 s) e aborta uma com `40P01`, que o Spring traduz para `CannotAcquireLockException`, não `DataIntegrityViolationException` (por isso o adapter não traduzia).
- **Ordem fixa de travamento impede qualquer ciclo:** com inserção em ordem crescente, uma transação só espera por um assento maior que todos os que segura. Um ciclo exigiria valores crescendo sem parar e voltando ao início, o que é impossível. Exemplo do usuário: `[A1, A2, B2, Z2]` × `[Z2]` não é deadlock, porque só T1 espera; T2 termina e T1 recebe `23505` (409). A ordem não decide quem ganha, só garante que o perdedor recebe 409 sem esperar 1 s.
- **Ordem no mapper, não no domínio:** a ordem não é regra de negócio, é consequência de como o Postgres trava o índice. Qualquer ordem total serve (`A10` antes de `A2` não importa).
- **Teste de concorrência é probabilístico:** não força a intercalação; o latch e as repetições só aumentam a chance. Antes da correção, 2 de 20 repetições passaram por sorte; por isso a correção foi conferida com várias execuções.

### Problemas e soluções
- **`.formatted(sessionId)` em vez de `.formatted(sessionId.value())`:** o JSON saiu com `"SessionId[value=...]"` (o `toString` do record) e a resposta foi `Failed to read request`. Num JSON montado à mão, passar sempre o valor do record de ID.
- **Arquivos `AM` no `git status`:** foram adicionados ao stage ainda como esqueletos (`A`) e alterados depois (`M`). O stage guarda a versão do momento do `git add`; é preciso adicionar de novo antes do commit.
- **Commit com "Amend" marcado no IntelliJ:** o código entrou no commit do histórico, substituindo-o. Como ainda não tinha ido para o GitHub, foi separado com `git reset --soft HEAD~1`, `git restore --staged booking-service`, `git commit -C 6bce562` (recria o commit do histórico com a mensagem original) e um commit novo para o código.
- **Commit que levou o esqueleto do teste:** o `HoldSeatsConcurrencyIntegrationTest` estava no stage (`A`) com a versão de 4 linhas, e o `git commit` do adapter o incluiu. Refeito com `git reset --soft HEAD~2` + `git restore --staged` antes de cada commit. Lição: antes de commitar, `git diff --cached --stat` mostra exatamente o que vai entrar.

### Decisões
- **Teste de concorrência como Parte 5 da 7.2**, antes de marcar o checkbox do `POST /bookings`: o `rejectsSeatAlreadyHeld` grava as reservas em sequência e não prova o que acontece com duas transações simultâneas no mesmo assento, o cenário que o índice único parcial existe para resolver. Resultado esperado: exatamente um 201 e um 409, nenhum 500.
- **Concorrência testada no caso de uso, não no HTTP:** a disputa é entre transações, e quem abre a transação é o service; o 409 já está coberto no controller. O `MockMvcTester` não tem garantia documentada de uso por várias threads.
- **Ordenar os assentos no mapper** contra o deadlock (detalhes e alternativas no plano, seção 7).

### Pendências
- 7.3: `GET /sessions/{id}/seats` (mapa de assentos com status).
- Opcional: teste de conflito parcial (`[A1, A2, B2, Z2]` × `[Z2]`) na classe de concorrência.
- Ao consumir um tópico novo (7.6), criar também o `<tópico>.dlq`.
- Exercício `returnsEmptyForUnknownSession` no `SessionPersistenceAdapterIntegrationTest`.
- Seção 10: limpeza das linhas publicadas do outbox.
- Aviso do Mockito sobre carregamento dinâmico de agente: configurar `-javaagent` no surefire.
- Testes de integração de filmes e salas, se valer a pena.
- Pendências antigas: asserts extras em `failsWhenRoomNotFound`; renomear `acceptTitleAtMaxLength`; teste de "não encontrado" em `SessionQueryService.get`; UUID v7; nome do `transaction-service`.

## 2026-11-27

### Feito
- 7.3, Parte 1 (aplicação): `SeatStatus` (`AVAILABLE`, `OCCUPIED`) e `SeatView` em `application/query`; porta de leitura `SeatMapQueryRepository` (novo pacote `port/out/query`, como no catalog); `SeatMapQueryUseCase` + `SeatMapQueryService` (lista vazia → `SessionNotFoundException`); fake `InMemorySeatMapQueryRepository`; `SeatMapQueryServiceTest` (ordem do repositório preservada, sessão inexistente), visto falhando com `UnsupportedOperationException`.
- 7.3, Parte 2 (persistência): `SeatMapQueryPersistenceAdapter` com `JdbcTemplate` (`LEFT JOIN` de `session_seats` com as linhas ativas de `booking_seats`, `ORDER BY seat_order`); `SeatMapQueryPersistenceAdapterIntegrationTest`: todos livres na ordem da sala, reserva ativa ocupa, reservas inativas ignoradas sem repetir o assento, sessão inexistente → lista vazia. Os 3 primeiros vistos falhando contra o placeholder.
- 79 testes passando no booking (`./mvnw clean test`).
- 7.3, Parte 3 (web): `SessionController` (package-private) com `GET /sessions/{id}/seats`; `SessionControllerIntegrationTest`: reserva pelo `POST /bookings` e mapa com o assento ocupado (`isStrictlyEqualTo`), sessão inexistente → 404 com o `detail` da `SessionNotFoundException`.
- Componente do `SeatView` renomeado de `seatStatus` para `status` (contrato do JSON decidido).
- **7.3 concluída.** 81 testes passando no booking (`./mvnw clean test`).
- 7.4 planejada: decisões registradas no plano (seção 7).
- 7.4, Parte 1 (domínio): `Booking.expire(Clock)` (só `HELD`, a partir do `expiresAt`), `status` sem `final`. `BookingTest` com 3 testes novos (expira no instante exato do prazo, recusa um segundo antes, recusa `CONFIRMED`), vistos falhando com `UnsupportedOperationException`. 84 testes passando no booking.
- 7.4, Parte 2 (persistência): `BookingRepository.findExpiredHolds(now, limit)`; consulta nativa com `FOR UPDATE SKIP LOCKED` no `BookingJpaRepository`; adapter com `@Transactional(propagation = MANDATORY)`; fake com o filtro equivalente. Testes: só holds vencidos, mais antigo primeiro, borda em `now`, limite respeitado; salvar a expiração libera os assentos (nova reserva dos mesmos assentos aceita); busca fora de transação → `IllegalTransactionStateException`. 87 testes passando no booking.
- 7.4, Parte 3 (caso de uso): `ExpireHoldsUseCase` (devolve quantos expirou) + `ExpireHoldsService` (`@Transactional`, lote de 100); o fake de reservas passa a guardar e devolver cópias; `ExpireHoldsServiceTest` visto falhando com `UnsupportedOperationException`. 88 testes.
- 7.4, Parte 4 (agendador): `SchedulingConfig` (`@EnableScheduling`), `ExpireHoldsScheduler` em `adapter/in/scheduling` (`fixedDelayString`, log só quando expira algo, `@ConditionalOnProperty`), `booking.expiration` no YAML, agendador desligado no `IntegrationTest`. `ExpireHoldsServiceIntegrationTest`: hold vencido expira e o assento aparece `AVAILABLE` no mapa; sem o `@Transactional` do service, falha com `IllegalTransactionStateException` (experimento feito).
- **7.4 concluída.** 89 testes passando no booking (`./mvnw clean test`). Conferido no app real com `--booking.hold-duration=PT1M`: o log mostrou `1 holds expirados`, e no banco a reserva ficou `EXPIRED` com o assento `active = false`.

### Conceitos estudados
- **`@PathVariable` sem nome usa o nome do parâmetro Java:** `@GetMapping("/{id}/seats")` com `@PathVariable UUID sessionId` lança `MissingPathVariableException`, que vira **500** (o defeito é do código, não da requisição). Os nomes precisam bater, ou o nome vai explícito em `@PathVariable("id")`.
- **O nome do componente do record é o contrato do JSON:** testes que criam o record pelo construtor (posicional) não enxergam o nome; só um teste que compara o JSON pega a diferença.
- **`isStrictlyEqualTo` × `isLenientlyEqualTo`:** o modo leniente ignora a ordem dos arrays e aceita campos extras; o estrito confere a ordem da sala e o contrato exato.
- **Verificar o `detail` do 404:** sem o controller, a resposta já era 404 ("No static resource"); só o `detail` prova que o 404 veio do service.
- **Transação de banco:** grupo de comandos SQL entre `BEGIN` e `COMMIT`/`ROLLBACK`, tudo ou nada; as travas do `FOR UPDATE` duram até o fim dela. Sem `BEGIN`, o Postgres está em autocommit (cada comando é uma transação). O `@Transactional` abre a transação numa conexão e a associa à thread; os repositórios chamados dentro do método usam a mesma conexão.
- **Propagação:** `REQUIRED` (padrão) participa da transação existente ou abre uma; `MANDATORY` participa ou lança `IllegalTransactionStateException`. No `findExpiredHolds`, uma transação própria terminaria no fim do método e soltaria as travas antes do `expire`/`save` (lost update silencioso); o `MANDATORY` transforma isso em erro imediato.
- **Inferência de tipo genérico dentro de método sobrecarregado:** `assertThat(tx.execute(status -> ...))` é ambíguo, porque o `T` do `execute` depende de qual `assertThat` for escolhido. Guardar o resultado numa variável com tipo explícito resolve.
- **Fake que guarda a própria instância esconde um `save` esquecido:** o service altera o objeto com `expire()`, e o fake já "vê" a mudança sem `save`. Guardar e devolver cópias faz o fake se comportar como o banco.
- **Teste de integração do caso de uso:** o teste com fake não prova que o `@Transactional` existe; com o Spring e o Postgres, a falta dele aparece no `MANDATORY` do adapter.
- **Transação no adapter × no service:** o `OutboxRelay` do catalog tem `@Transactional` porque ele é o trabalho inteiro (não há service); aqui o agendador só dispara o caso de uso, e a transação é do service.
- **`fixedDelay` × `fixedRate`:** o `fixedDelay` conta a partir do fim da execução anterior (sem sobreposição); o `fixedRate`, a partir do início.
- **Teste flaky:** resultado que depende do horário, e não do código. Um job rodando em segundo plano durante a suíte pode expirar o hold que o teste ainda vai verificar; por isso o agendador fica desligado nos testes (`booking.expiration.enabled=false`). Em produção, desligá-lo é uma falha silenciosa: nenhum hold expira e não aparece erro.
- **Rename do IntelliJ com "Search in comments and strings":** troca o nome também em textos que falam de outra coisa (o plano e o histórico citavam a porta `ExpireHoldsUseCase`).
- **Índice parcial só aceita condição imutável:** `WHERE active` pode, `WHERE expires_at > now()` não. Por isso a expiração precisa ser gravada por um job, e não calculada na leitura.
- **Lost update:** duas transações leem o mesmo estado e cada uma grava por cima da outra; a escrita da primeira se perde. Evitado travando a linha (`FOR UPDATE`) em toda transição.
- **Borda do prazo igual no domínio e na consulta:** se o domínio usasse `isAfter` e a busca `<=`, a reserva no instante exato seria entregue e recusada, derrubando o lote inteiro a cada execução.
- **"No static resource" é 404 de rota, não do código:** sem `@GetMapping` que combine, o Spring MVC repassa a requisição ao handler de arquivos estáticos, que lança `NoResourceFoundException`. Um 404 do código traz a mensagem da `NotFoundException` (`Sessão não encontrada: ...`).
- **Filtro no `ON` × no `WHERE` de um `LEFT JOIN`:** o `ON` decide qual linha da direita combina; o `WHERE` filtra o resultado depois. Com `bs.active` no `WHERE`, os assentos livres (colunas `NULL`) sumiriam; sem o filtro, reservas expiradas marcariam o assento como ocupado e o repetiriam.
- **O índice único parcial serve à leitura também:** ele garante no máximo uma linha ativa por assento (sem duplicação no mapa) e é exatamente o índice de que a junção precisa.
- **`JdbcTemplate.query(sql, rowMapper, args...)`:** o lambda `(rs, rowNum) -> ...` roda uma vez por linha; o `?` recebe os argumentos na ordem.
- **Teste que já passa no placeholder:** `returnsEmptyForUnknownSession` não serve para ver falhar agora; protege o contrato do qual o service depende quando a consulta real entrar.

### Decisões
- As da 7.3 estão no plano (seção 7): dois status, "ocupado" derivado de `active`, repositório de leitura com `JdbcTemplate`, lista vazia = 404, resposta em lista na ordem da sala.
- **Partes 1 e 2 num commit só:** a Parte 1 sozinha deixaria o contexto do Spring sem implementação da porta e a suíte vermelha.

### Pendências
- 7.5: `DELETE /bookings/{id}` (cancelamento), com `SELECT ... FOR UPDATE` na reserva (decisão da 7.4).
- Opcional: índice parcial `bookings (expires_at) WHERE status = 'HELD'` para a busca do job, se o volume crescer.
- Opcional: teste de conflito parcial (`[A1, A2, B2, Z2]` × `[Z2]`) na classe de concorrência.
- Ao consumir um tópico novo (7.6), criar também o `<tópico>.dlq`.
- Exercício `returnsEmptyForUnknownSession` no `SessionPersistenceAdapterIntegrationTest`.
- Seção 10: limpeza das linhas publicadas do outbox.
- Aviso do Mockito sobre carregamento dinâmico de agente: configurar `-javaagent` no surefire.
- Testes de integração de filmes e salas, se valer a pena.
- Pendências antigas: asserts extras em `failsWhenRoomNotFound`; renomear `acceptTitleAtMaxLength`; teste de "não encontrado" em `SessionQueryService.get`; UUID v7; nome do `transaction-service`.

## 2026-12-01

### Feito
- 7.5, Parte 1 (domínio, commit de 27/11): `Booking.cancel()` (só a partir de `HELD`; em `CANCELLED` não faz nada) e `InvalidBookingStateException extends DomainException`, que o `expire` também passou a usar nos seus dois erros. Decisões da 7.5 no plano. 94 testes.
- 7.5, Parte 2 (persistência): `findByIdForUpdate` na porta, no fake (delega ao `findById`) e no adapter (`SELECT * FROM bookings WHERE id = :id FOR UPDATE`, `MANDATORY`). Teste com duas conexões: enquanto o cancelamento segura a trava, o job (`SKIP LOCKED`) não vê a reserva; depois, vê. 98 testes.
- 7.5, Parte 3 (caso de uso): `CancelBookingUseCase` (recebe o `BookingId`, sem command) + `CancelBookingService` (`@Transactional`, `findByIdForUpdate` → `cancel()` → `save`). 100 testes.
- 7.5, Parte 4 (web): `DELETE /bookings/{id}` → 204; handler de `InvalidBookingStateException` → 409. Testes vistos falhando em duas etapas: 405 (sem rota para o método `DELETE`) e, com o endpoint, 400 (só o handler de `DomainException` pegava a exceção). Teste de ponta a ponta: cancelar libera o `A1` para um novo `POST`.
- **7.5 concluída.** 104 testes passando no booking (`./mvnw clean test`). Conferido no app real: reserva de `D6`, `D7` e `D8` cancelada pelo `DELETE`, gravada como `CANCELLED` com os três assentos em `active = false`.

### Problemas e soluções
- **51 testes de integração com "ApplicationContext failure threshold exceeded":** o Docker Desktop estava parado (`failed to connect to the docker API`). Sem Docker, o Testcontainers não sobe o Postgres e o Kafka, e todo teste que carrega o contexto falha antes de rodar. Só a primeira classe mostra a causa; as outras mostram o "threshold".

### Conceitos estudados
- **`MANDATORY` só verifica, não abre transação:** como o `Objects.requireNonNull`, falha na hora se a precondição faltar. Sem anotação ou com `REQUIRED`, o `SELECT ... FOR UPDATE` trava e solta antes do `save` (erro silencioso, que só aparece como *lost update* em produção). Critério: "se este método rodar numa transação própria, que termina quando ele retorna, o resultado continua correto?" Se não, `MANDATORY`. Usar em travas pessimistas e em gravações que precisam ser confirmadas junto com outras (outbox na 7.6); não usar em `save`/`findById`, que funcionam sozinhos.
- **`DELETE` idempotente (RFC 9110):** repetir o pedido tem o mesmo efeito; por isso cancelar o que já está cancelado devolve sucesso, e não erro.
- **409 × 400:** 409 quando o pedido é válido mas conflita com o estado atual do recurso; 400 quando os dados são inválidos.
- **`FOR UPDATE` com `LEFT JOIN`:** o Postgres não trava o lado opcional de um outer join; por isso a busca com trava não usa o `@EntityGraph` e carrega os assentos numa segunda consulta.
- **Um caso de uso por classe, e não um `BookingService`:** `find`/`save` já estão concentrados no repositório; o service existe para operações de negócio, cada uma com a sua regra. Um service único somaria as dependências de todos os casos no construtor (testes montando o que não usam) e juntaria mudanças sem relação. O controller depende só da porta que usa (*Interface Segregation*).
- **Dirty checking × `save` explícito:** o `OutboxRelay` do catalog altera uma entidade JPA carregada na transação, e o Hibernate grava a mudança no commit sozinho. No booking, o `cancel()` altera um `Booking` do domínio, que o mapper criou e o Hibernate não acompanha; sem o `save`, nada é gravado. A porta precisa dizer "grave" porque o service não sabe o que há do outro lado (o fake não tem dirty checking).
- **405 × "No static resource":** 405 quando o caminho tem rota, mas não para aquele método HTTP; "No static resource" quando nenhuma rota combina com o caminho.
- **Teste de trava com duas conexões:** `CompletableFuture.supplyAsync(...)` roda o job em outra thread (outra transação, outra conexão do pool) enquanto a transação do teste segura a trava; o `.join()` espera o resultado.

### Decisões
- As da 7.5 estão no plano (seção 7): cancelar só de `HELD`, sem checar prazo, idempotente, 409 para transição inválida, `DELETE` → 204 sem apagar a linha, busca com trava em SQL nativo.

### Pendências
- 7.6: pagamento (`POST /bookings/{id}/payment` → `PAYMENT_PENDING` + `PaymentRequested` via outbox; consumer do resultado). Usar `findByIdForUpdate` e `MANDATORY` no publisher do outbox.
- Opcional: índice parcial `bookings (expires_at) WHERE status = 'HELD'` para a busca do job, se o volume crescer.
- Opcional: teste de conflito parcial (`[A1, A2, B2, Z2]` × `[Z2]`) na classe de concorrência.
- Ao consumir um tópico novo (7.6), criar também o `<tópico>.dlq`.
- Exercício `returnsEmptyForUnknownSession` no `SessionPersistenceAdapterIntegrationTest`.
- Seção 10: limpeza das linhas publicadas do outbox.
- Aviso do Mockito sobre carregamento dinâmico de agente: configurar `-javaagent` no surefire.
- Testes de integração de filmes e salas, se valer a pena.
- Pendências antigas: asserts extras em `failsWhenRoomNotFound`; renomear `acceptTitleAtMaxLength`; teste de "não encontrado" em `SessionQueryService.get`; UUID v7; nome do `transaction-service`.

## 2026-12-02

### Feito
- 7.6 dividida em 7.6a (solicitação do pagamento) e 7.6b (resultado). Decisões da 7.6a no plano.
- 7.6a, Parte 1 (domínio): `Booking.requestPayment(Session, Clock)` passa de `HELD` para `PAYMENT_PENDING` antes do prazo e devolve o evento `PaymentRequested(bookingId, amount, occurredAt)`; o valor é `session.getPrice().times(seats.size())`, com `Money.times(int)` novo. Sessão diferente da reserva lança `IllegalArgumentException`; status diferente de `HELD` ou prazo vencido lançam `InvalidBookingStateException`. 113 testes.
- 7.6a, Parte 2 (outbox): cópia do outbox do catalog (`V4__create_outbox.sql`, `OutboxEventJpaEntity`, `OutboxJpaRepository`, `OutboxRelay`); porta `BookingEventPublisher` e adapter `OutboxBookingEventPublisher` com `MANDATORY`; contrato `PaymentRequestedMessage(bookingId, amount, occurredAt)`; tópico `booking.payment.requested` em `PublishedTopics` (`adapter/out/kafka`), criado por `NewTopic` no `KafkaConfig`. `OutboxRelayIntegrationTest`: a mensagem chega ao tópico com chave, header e conteúdo; publicar fora de transação lança `IllegalTransactionStateException`. 115 testes.
- Catalog: `MANDATORY` também no `OutboxSessionEventPublisher` (56 testes passando).

### Problemas e soluções
- **`rejectsPaymentAtDeadline` falhando:** o domínio usava `occurredAt.isAfter(expiresAt)`, que aceita o pagamento no instante exato do prazo. Trocado por `!occurredAt.isBefore(expiresAt)`, a mesma borda do `expire` e da busca do job ("vence no instante exato").
- **`sessionId != session.getId()`:** compara referências, e não valores. Passava nos testes porque a reserva e a sessão usavam o mesmo objeto de ID; com a sessão carregada separadamente (o caso real, vindo do banco), toda solicitação seria recusada. O teste `requestsPaymentWithSessionLoadedSeparately` cria um `SessionId` novo com o mesmo UUID e pega o erro.
- **Edição não salva no IntelliJ:** a conferência leu o arquivo do disco e não achou o teste; o arquivo ainda não tinha sido gravado.
- **Publisher copiado do catalog sem adaptar:** os imports `com.cinema.catalog...` não compilam no booking (projeto Maven separado). Depois de adaptado, sobrou o `eventType` `"SessionScheduled"`, pego pelo teste do relay (`expected: "PaymentRequested" but was: "SessionScheduled"`).
- **JSONB reformata o payload:** a comparação de texto `contains("\"amount\":60.00")` falhou porque o Postgres devolve `{"amount": 60.00, ...}` (com espaço e chaves reordenadas). O teste converte o JSON de volta para `PaymentRequestedMessage` e compara o objeto.
- **Rename do IntelliJ de novo no histórico e no plano:** ao renomear para `OutboxBookingEventPublisher`, a opção "Search in comments and strings" trocou as menções ao publisher do catalog. Desfeito.

### Conceitos estudados
- **`equals` × `==`/`!=`:** em objetos, `==` compara se são o mesmo objeto na memória. Records (IDs, `Money`) comparam valores com `equals`. Enums podem usar `==`, porque cada constante existe uma vez só.
- **`hasMessage` × `hasMessageContaining`:** o primeiro exige a mensagem inteira, e o teste quebra a cada ajuste de texto; o segundo confere só o trecho que importa (o status atual, "venceu").
- **409 × 500 para erro de programação:** transição inválida (pagar o que não está em `HELD`) é conflito com o estado do recurso, e o cliente pode provocar; sessão diferente da reserva só acontece por bug no service, por isso é `IllegalArgumentException` e não tem handler próprio.
- **Por que outbox:** banco e Kafka não participam da mesma transação. Enviando direto no service, um commit que falha depois do envio gera cobrança de pagamento não registrado; um Kafka fora do ar depois do commit deixa a reserva em `PAYMENT_PENDING` sem mensagem. Com o outbox, a mensagem vira uma linha na mesma transação, e o relay envia depois, tentando de novo até conseguir.
- **Transação associada à thread:** o publisher não conhece o service, mas participa da transação dele. O proxy do `@Transactional` abre a transação e a associa à thread; todo `save` chamado nessa thread verifica se há uma e participa dela. Sem `MANDATORY`, se ninguém abriu, o `save` abre a sua em silêncio.
- **`MANDATORY` não é necessário para funcionar, é proteção:** como um `requireNonNull`, não muda nada no caminho certo; transforma o esquecimento de um `@Transactional` no service em erro imediato, em vez de evento gravado sem a mudança de status.
- **Porta de saída × adapter:** a `application` declara a interface (`BookingEventPublisher`), porque o ArchUnit a proíbe de conhecer outbox, JPA ou Kafka; o adapter implementa, e o Spring injeta. Mesmo papel do `BookingRepository`.
- **Evento do domínio × mensagem:** `PaymentRequested` usa tipos do domínio; `PaymentRequestedMessage` é o contrato com outro serviço, com tipos simples para JSON. Separados, o domínio muda sem quebrar o consumidor.
- **Onde fica o `@Transactional` (convenção do projeto):** services de leitura (`*QueryService`) levam `@Transactional(readOnly = true)` na classe: todo método deles é leitura, e qualquer método novo herda o `readOnly`. Services de escrita (um caso de uso por classe) levam `@Transactional` no método: quem lê o método vê ali que ele é atômico. O critério é leitura × escrita, não o número de métodos.
- **Teste com consumer Kafka:** `KafkaTestUtils.consumerProps` + `KafkaConnectionDetails` (endereço do Testcontainers); o `poll(500 ms)` espera até 500 ms por mensagens a cada busca, e o `await().atMost(15 s)` repete a busca até a mensagem chegar ou o limite estourar. O 1 s é o intervalo do relay (`fixedDelay = 1000`), não do teste.

### Decisões
- As da 7.6a estão no plano (seção 7): o domínio devolve o evento, valor = preço × assentos, só de `HELD` e antes do prazo, repetir o pedido dá 409, resposta 202 + `Location`, outbox próprio com o publisher em `MANDATORY`.
- **Constantes do tópico publicado em `adapter/out/kafka/PublishedTopics`**, e não no `KafkaTopics` de `adapter/in/kafka`: o adapter de saída não depende do de entrada, e nomes diferentes evitam o nome completo no `KafkaConfig`, que usa os dois.
- **`MANDATORY` levado ao catalog** em commit separado: o catalog funcionava só porque o único service que publica tem `@Transactional`.

### Pendências
- 7.6a: Parte 3 (`RequestPaymentService`, com fake do publisher) e Parte 4 (`POST /bookings/{id}/payment` → 202). Depois, 7.6b.
- Catalog: teste `requiresTransactionToPublish` para o `OutboxSessionEventPublisher`.
- Timeout de `PAYMENT_PENDING` (reserva presa se o resultado do pagamento nunca chegar).
- Opcional: índice parcial `bookings (expires_at) WHERE status = 'HELD'` para a busca do job, se o volume crescer.
- Opcional: teste de conflito parcial (`[A1, A2, B2, Z2]` × `[Z2]`) na classe de concorrência.
- Ao consumir um tópico novo (7.6b), criar também o `<tópico>.dlq`.
- Exercício `returnsEmptyForUnknownSession` no `SessionPersistenceAdapterIntegrationTest`.
- Seção 10: limpeza das linhas publicadas do outbox.
- Aviso do Mockito sobre carregamento dinâmico de agente: configurar `-javaagent` no surefire.
- Testes de integração de filmes e salas, se valer a pena.
- Pendências antigas: asserts extras em `failsWhenRoomNotFound`; renomear `acceptTitleAtMaxLength`; teste de "não encontrado" em `SessionQueryService.get`; UUID v7; nome do `transaction-service`.

## 2026-12-03

### Feito
- 7.6a, Parte 3 (caso de uso): `RequestPaymentUseCase` (recebe o `BookingId`) + `RequestPaymentService` (`@Transactional` no método): `findByIdForUpdate` → sessão por `booking.getSessionId()` → `booking.requestPayment(session, clock)` → `save` → `eventPublisher.publish(event)`. Reserva inexistente lança `BookingNotFoundException`; sessão inexistente, `IllegalStateException` (só acontece por inconsistência de dados). Fake `RecordingBookingEventPublisher` guarda os eventos publicados. 119 testes.

### Problemas e soluções
- **Teste com nome que prometia mais do que conferia:** `doesNotPublishWhenPaymentIsRejected` só verificava a exceção. Renomeado para `failsWithoutPublishingWhenBookingIsNotHeld`, com `assertThat(publisher.published()).isEmpty()`. "Pagamento rejeitado" fica reservado para a 7.6b (recusa pelo serviço de pagamento); aqui é a reserva que não está em `HELD`.

### Conceitos estudados
- **Assert que hoje não pode falhar:** o evento só existe se o domínio aceita a transição, então o "não publica" está garantido pela estrutura atual. O assert protege contra uma mudança futura (montar o evento antes de chamar o domínio, capturar a exceção) que deixaria o teste verde com a cobrança de uma reserva cancelada.
- **Fake que guarda cópias:** como o `InMemoryBookingRepository` copia a reserva no `save` e no `findById`, conferir o status lido de volta prova que o service chamou o `save`.

### Pendências
- 7.6a: Parte 4 (`POST /bookings/{id}/payment` → 202 + `Location`). Depois, 7.6b.
- As demais pendências de 2026-12-02 continuam abertas.
