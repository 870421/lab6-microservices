# Lab 6 Replicas & Ops

Individual starter for Web Engineering 2026–27. Stack matches the group project: **Java 25 LTS**, **Kotlin 2.4.0**, **Spring Boot 4.1.0**, **Gradle 9.6.0**, plus **Spring Cloud 2026.0.0** (Eureka and Config) for this lab.

The assignment, AI rules, and deadline are in [`docs/GUIDE.md`](docs/GUIDE.md). You may add an `AGENTS.md` or a project skill so an agent follows that guide (see AI use there). Fill [`REPORT.md`](REPORT.md) before you submit. Delivery is the Moodle zip only (`docs/GUIDE.md`).

## Run

Java 25 is required (`./gradlew` uses the wrapper). GitHub Codespaces is optional (`docs/GUIDE.md`). Clone this course repository; you do not fork it to submit.

```bash
git clone https://github.com/UNIZAR-30246-WebEngineering/lab6-microservices.git
cd lab6-microservices
./gradlew check
```

Start the four services in the background and list them:

```bash
./gradlew labUp
./gradlew labList
```

| Service | Port | URL |
| --- | --- | --- |
| `discovery` (Eureka) | 8761 | <http://localhost:8761> |
| `config` (Config Server) | 8762 | <http://localhost:8762/accounts-service/default> |
| `accounts` (REST API) | 3333 | <http://localhost:3333/accounts/123456789> |
| `web` (MVC front end) | 4444 | <http://localhost:4444> |

`./gradlew tasks --group lab` lists the tasks that start, stop, crash and probe instances. Logs go to `.lab/logs/`. `./gradlew labDown` stops everything.

```bash
./gradlew ktlintCheck
```

## Layout

```
discovery/   Eureka server
config/      Config Server; config/config/*.yml are the files it serves
accounts/    Kotlin REST service with an in-memory HSQLDB database
web/         Java MVC front end that finds accounts through Eureka
gradle/lab.gradle.kts   the lab tasks
docs/GUIDE.md
```

You change configuration and run experiments. You do not need to change the code.
