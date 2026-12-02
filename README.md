# Expense Flow

An expense reimbursement app where AI does the first pass of review. An
employee submits an expense with a receipt photo; a pipeline of AI agents
reads the receipt, checks it against policy, screens it for fraud signals,
and checks it against the department budget, then a final agent decides
**APPROVE**, **REJECT**, or **REVIEW**. Anything sent to `REVIEW` waits for a
human reviewer to make the final call.

## How it works

1. **Submit** — the employee uploads a receipt image/PDF (via a presigned S3
   URL) and enters the amount and description. This kicks off
   `ProcessExpenseFlow`, which persists the `Expense` and emits an
   `AnalysisRequestedEvent`.
2. **AI analysis** — `AnalyzeExpenseFlow` reacts to that event and runs a
   sequence of LangChain4j agentic AI agents (`guru.quarkus.expense.ai`):
   - `ReceiptAgent` reads the receipt image (vision) and extracts merchant,
     date, total, items, etc.
   - `PolicyAgent`, `FraudAgent`, and `BudgetAgent` run in parallel against
     that extracted data (`BudgetAgent` calls a `getCurrentBudget` tool
     backed by the `budgets` table).
   - `DecisionAgent` combines all of the above into a final
     `ExpenseDecision` (`APPROVE` / `REJECT` / `REVIEW`), which is recorded
     on the expense.
3. **Human review** — if the decision is `REVIEW`, the workflow suspends and
   waits for a `ReviewerDecisionEvent`. The Reviewer page lists expenses
   awaiting review; the reviewer approves or rejects (with an optional
   explanation), which publishes that event asynchronously and the workflow
   records the final decision.

Every decision — the AI's and any human reviewer's — is kept as a JSON
history on the `Expense` entity, so you can see the full reasoning trail.

## Stack

- **Quarkus** (Java 21) as the application framework
- **LangChain4j Agentic** (`quarkus-langchain4j-agentic`) for the multi-agent
  AI pipeline, backed by **OpenAI**
- **Serverless Workflow** (`quarkus-flow`, CNCF Serverless Workflow spec) for
  event-driven orchestration of both the submission and analysis flows
- **Redis** (`quarkus-flow-redis`) for durable workflow checkpoints, so a flow
  suspended on human review (or any other wait state) survives an application
  restart. Runs via the included `docker-compose.yml` rather than Dev
  Services, to make that durability demonstrable.
- **Hibernate ORM with Panache** + **PostgreSQL** for persistence (decisions
  are stored as native `json` columns), also run via the included
  `docker-compose.yml` instead of Dev Services
- **Amazon S3** for receipt storage, via presigned URLs
- **OpenTelemetry** (`quarkus-opentelemetry`, `quarkus-flow-opentelemetry`) for
  distributed tracing, exported to **Jaeger** from the included `docker-compose.yml`
- A single-page vanilla HTML/CSS/JS frontend (`src/main/resources/META-INF/resources/index.html`)
  with three views: Submit, All Expenses, and Reviewer

## Architecture

C4 container diagram of the system:

```mermaid
flowchart TB
    classDef person fill:#08427b,stroke:#052e56,color:#fff
    classDef container fill:#1168bd,stroke:#0b4884,color:#fff
    classDef external fill:#999999,stroke:#6b6b6b,color:#fff

    Employee["<b>Employee</b><br/><sub>[Person]</sub><br/>Submits expenses with receipts"]:::person
    Reviewer["<b>Reviewer</b><br/><sub>[Person]</sub><br/>Approves or rejects REVIEW cases"]:::person

    subgraph system["Expense Flow"]
        direction TB
        Frontend["<b>Web App</b><br/><sub>[Container: HTML / CSS / JS]</sub><br/>Submit, All Expenses, and Reviewer views"]:::container
        Backend["<b>Quarkus Backend</b><br/><sub>[Container: Java 21 / Quarkus]</sub><br/>REST API, Serverless Workflow orchestration (ProcessExpenseFlow, AnalyzeExpenseFlow), LangChain4j agents (Receipt, Policy, Fraud, Budget, Decision)"]:::container
        Database["<b>Database</b><br/><sub>[Container: PostgreSQL]</sub><br/>Expenses, budgets, decision history"]:::container
        Redis["<b>Redis</b><br/><sub>[Container: Redis]</sub><br/>Durable workflow checkpoints (quarkus-flow-redis), incl. flows suspended on human review"]:::container
    end

    OpenAI["<b>OpenAI API</b><br/><sub>[External System]</sub><br/>Vision + LLM analysis for the agent pipeline"]:::external
    S3["<b>Amazon S3</b><br/><sub>[External System]</sub><br/>Receipt image/PDF storage"]:::external

    Employee -->|"Submits expenses, views status<br/>[HTTPS]"| Frontend
    Reviewer -->|"Reviews pending expenses<br/>[HTTPS]"| Frontend

    Frontend -->|"Calls<br/>[JSON/HTTPS]"| Backend
    Frontend -->|"Uploads / views receipt via presigned URL<br/>[HTTPS]"| S3

    Backend -->|"Reads/writes expenses & budgets<br/>[JDBC]"| Database
    Backend -->|"Persists/restores workflow checkpoints<br/>[Redis protocol]"| Redis
    Backend -->|"Generates presigned upload/view URLs<br/>[HTTPS]"| S3
    Backend -->|"Sends receipt image + prompts, gets analysis<br/>[HTTPS]"| OpenAI
```

## Prerequisites

- Java 21 and Maven (or just use the included `./mvnw`)
- An OpenAI API key
- AWS credentials with access to an S3 bucket (the bucket name and region are
  hardcoded in `application.properties`; adjust `expense.s3.bucket-name` and
  `quarkus.s3.aws.region` if needed)
- Docker (or another Compose-compatible runtime) to run PostgreSQL and Redis
  via the included `docker-compose.yml`. Both Dev Services are disabled
  (`quarkus.datasource.devservices.enabled=false`,
  `quarkus.redis.devservices.enabled=false`) so that expense data and
  workflow checkpoints persist across restarts, which is what makes the
  human-in-the-loop demo durable.

Set these environment variables before running:

```shell script
export OPENAI_API_KEY=...
export AWS_ACCESS_KEY_ID=...
export AWS_SECRET_ACCESS_KEY=...
```

## Running the application in dev mode

Start PostgreSQL and Redis first:

```shell script
docker compose up -d
```

Then run the app:

```shell script
./mvnw quarkus:dev
```

The app is served at <http://localhost:8080>, and the Quarkus Dev UI is
available at <http://localhost:8080/q/dev/>.

> **Note:** schema management uses `update`, so data in PostgreSQL (expenses,
> budgets) and checkpoints in Redis survive an application restart — that's
> what makes the human-in-the-loop demo durable: suspend a flow on `REVIEW`,
> restart the app, and resume the reviewer decision later. The seed data in
> `import.sql` only runs the first time the schema is created against an
> empty database.

## Simulating a crash while a flow waits for the reviewer

The `gdg` profile (`application-gdg.properties`) runs the packaged app against
the docker-compose services: PostgreSQL on port 5433 and LocalStack on port
4566, with no AWS credentials. Workflow state is stored in PostgreSQL by
`quarkus-flow-jpa`, so an instance waiting in `waitHuman` survives a crash.

1. Start PostgreSQL and LocalStack, and stop dev mode if it is running (both
   use port 8080):

   ```shell script
   docker-compose up -d
   ```

2. Package and start the app from the project root, so the `.env` file with
   `GEMINI_API_KEY` is picked up:

   ```shell script
   ./mvnw clean package
   java -Dquarkus.profile=gdg -jar target/quarkus-app/quarkus-run.jar
   ```

   Or run steps 1 and 2 in one go with `make gdg`. To restart after the crash
   without rebuilding, use `make run-gdg`. To work on the code against the same
   services with live reload, use `make dev-gdg` (dev mode with the `gdg` profile).

3. Open <http://localhost:8080>, submit the receipt in `usecases/suspicious/`
   with the amount and description from its `expense.json`, and wait until the
   expense shows `REQUIRES_HUMAN_REVIEW`.

4. Kill the app abruptly. `Ctrl+C` is a graceful shutdown, so it does not
   simulate a crash:

   ```shell script
   kill -9 $(pgrep -f quarkus-run.jar)
   ```

5. Optionally, check that the waiting instance is still stored:

   ```shell script
   docker exec expense-flow-postgres psql -U expense_flow -d expense_flow \
     -c "select instanceid, workflowname from workflowinstanceentity"
   ```

6. Start the app again with the same command as in step 2.

7. In the **Reviewer** tab, approve or reject the expense. The restored
   instance resumes, the expense moves to `APPROVED` or `REJECTED`, and the
   instance is removed from `workflowinstanceentity`.

## Live workflow progress

The expense detail, the reviewer detail and the Submit page (after a
submission) draw the `analyzeExpense` workflow and light up each task as it
runs, waits for the reviewer, completes or fails. A `WorkflowExecutionListener`
bean (`ExpenseProgressListener`) receives the task changes from Quarkus Flow and
the page follows them over Server-Sent Events:

| Method | Path                           | Purpose                                              |
|--------|--------------------------------|------------------------------------------------------|
| `GET`  | `/api/expenses/progress`       | SSE stream of task state changes of all expenses     |
| `GET`  | `/api/expenses/{id}/progress`  | Current task states of an expense                    |

Task states are kept in memory. After a restart, the earlier tasks of an
expense are derived from its status, so an instance restored in `waitHuman`
still shows the path it took.

## Tracing with Jaeger

The app exports traces over OTLP to the Jaeger container from
`docker-compose.yml` (`docker-compose up -d` or `make services` starts it).
Open the Jaeger UI at <http://localhost:16686> and pick the `expense-flow`
service. A trace shows:

- the incoming REST request
- the Flow workflows and each of their tasks (`quarkus-flow-opentelemetry`)
- the agent calls to Gemini, with the completion and tool calls
  (prompts are left out because they carry the receipt image)
- the JDBC queries and the S3 calls

Traces are exported in dev mode and with the `gdg` profile, and disabled in
tests. A flow resumed after a crash, or by a reviewer's decision, starts a new
trace, since the trace context is not stored with the workflow state.

See the [OpenTelemetry guide](https://quarkus.io/guides/opentelemetry) and the
[Quarkus Flow OpenTelemetry guide](https://docs.quarkiverse.io/quarkus-flow/dev/opentelemetry.html).

## API

All endpoints are under `/api`:

| Method  | Path                       | Purpose                                           |
|---------|----------------------------|----------------------------------------------------|
| `POST`  | `/api/receipts`            | Get a presigned S3 URL to upload a receipt         |
| `POST`  | `/api/expenses`             | Submit an expense, kicking off the AI analysis     |
| `GET`   | `/api/expenses`             | List all expenses                                  |
| `GET`   | `/api/expenses/{id}/image`  | Get a presigned URL to view an expense's receipt   |
| `PATCH` | `/api/expenses/{id}`        | Record a human reviewer's decision                 |

## Code formatting and CI

The code follows the Quarkus code style: the
[formatter-maven-plugin](https://code.revelc.net/formatter-maven-plugin/) applies the Eclipse
config from `io.quarkus:quarkus-ide-config`, and the
[impsort-maven-plugin](https://code.revelc.net/impsort-maven-plugin/) sorts imports and removes
unused ones. Both run on every build, and the `Makefile` runs them on their own:

```shell script
make format   # format the code and sort imports
make check    # only check, without changing files
```

CI runs the same check as part of the build, with `./mvnw verify -Dvalidate-format`.

GitHub Actions (`.github/workflows/build.yml`) builds every push to `main` and every pull
request, and Dependabot (`.github/dependabot.yml`) opens weekly PRs for Maven dependencies and
GitHub Actions.

## Packaging and running the application

The application can be packaged using:

```shell script
./mvnw package
```

It produces the `quarkus-run.jar` file in the `target/quarkus-app/` directory.
Be aware that it's not an _über-jar_ as the dependencies are copied into the
`target/quarkus-app/lib/` directory.

The application is now runnable using `java -jar target/quarkus-app/quarkus-run.jar`.

If you want to build an _über-jar_, execute the following command:

```shell script
./mvnw package -Dquarkus.package.jar.type=uber-jar
```

The application, packaged as an _über-jar_, is now runnable using `java -jar target/*-runner.jar`.

## Creating a native executable

You can create a native executable using:

```shell script
./mvnw package -Dnative
```

Or, if you don't have GraalVM installed, you can run the native executable build in a container using:

```shell script
./mvnw package -Dnative -Dquarkus.native.container-build=true
```

You can then execute your native executable with: `./target/expense-flow-1.0.0-SNAPSHOT-runner`

If you want to learn more about building native executables, please consult <https://quarkus.io/guides/maven-tooling>.
