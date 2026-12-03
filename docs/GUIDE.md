---
title: "Web Engineering 2026-2027"
subtitle: "Lab 6: Replicas & Ops"
date: "2026-12-02"
format:
  html:
    toc: true
    toc-depth: 3
    number-sections: true
    code-fold: true
    code-tools: true
    code-overflow: wrap
    theme: cosmo
    css: |
      body { font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif; }
      .quarto-title-block { border-bottom: 2px solid #2c3e50; padding-bottom: 1rem; }
      h1, h2, h3 { color: #2c3e50; }
      pre { background-color: #f8f9fa; border-left: 4px solid #007acc; }
      .callout { border-left: 4px solid #28a745; }
      pre, code { white-space: pre-wrap; word-break: break-word; overflow-wrap: anywhere; }
  pdf:
    documentclass: article
    classoption: [11pt, a4paper]
    toc: true
    toc-depth: 3
    number-sections: true
    geometry: [margin=2.5cm, headheight=15pt]
    fontsize: 11pt
    linestretch: 1.15
    colorlinks: true
    breakurl: true
    urlcolor: blue
    linkcolor: blue
    citecolor: blue
    hyperrefoptions:
      - linktoc=all
      - bookmarksnumbered=true
      - bookmarksopen=true
    header-includes:
      - |
        \usepackage{helvet}
        \renewcommand{\familydefault}{\sfdefault}
        \usepackage{hyperref}
        \usepackage{fancyhdr}
        \pagestyle{fancy}
        \fancyhf{}
        \fancyhead[L]{Web Engineering 2026-2027}
        \fancyhead[R]{Lab 6: Replicas \& Ops}
        \fancyfoot[C]{\thepage}
        \renewcommand{\headrulewidth}{0.4pt}
        \usepackage{microtype}
        \usepackage{booktabs}
        \usepackage{array}
        \usepackage{longtable}
        \usepackage{xcolor}
        \definecolor{sectioncolor}{RGB}{44,62,80}
        \usepackage{sectsty}
        \allsectionsfont{\color{sectioncolor}}
        \usepackage{fvextra}
        \fvset{breaklines=true, breakanywhere=true}
        \DefineVerbatimEnvironment{Highlighting}{Verbatim}{breaklines,breakanywhere,commandchars=\\\{\}}
lang: en-GB
---

Sixth lab of 2026--2027. Command line is enough; **VS Code**, **IntelliJ IDEA**, **Eclipse**, or **GitHub Codespaces** are fine. You need **Java 25 LTS** (same pin as the group project).

**Estimated time**: 2 hours.

## Requirements

- [Kotlin 2.4.0](https://kotlinlang.org/) on **Java 25 LTS**. Do not downgrade the toolchain. The `web` module is plain Java.
- [Gradle 9.6.0](https://gradle.org/) via the wrapper (`./gradlew`).
- [Spring Boot 4.1.0](https://docs.spring.io/spring-boot/) (Spring Framework 7).
- [Spring Cloud 2026.0.0](https://spring.io/projects/spring-cloud): [Spring Cloud Netflix](https://docs.spring.io/spring-cloud-netflix/reference/) for the Eureka server and clients, [Spring Cloud Config](https://docs.spring.io/spring-cloud-config/reference/) for the configuration server.
- [Ktlint](https://pinterest.github.io/ktlint/) on the build.
- Two terminals: one for `./gradlew labProbe`, one for the other commands.

## Git and clone

1. Install [git](https://git-scm.com/).
2. GitHub education account: real name, university email.
3. Configure Git:

   ```bash
   git config --global user.name "Your Real Name"
   git config --global user.email "your_nip@unizar.es"
   ```

4. Authenticate with GitHub so you can clone this starter if Git asks. HTTPS is enough: [`gh auth login`](https://docs.github.com/en/github-cli/github-cli/quickstart) or Git Credential Manager. Do not use an account password. [Set up Git](https://docs.github.com/en/get-started/git-basics/set-up-git).

```bash
git clone \
  https://github.com/UNIZAR-30246-WebEngineering/lab6-microservices.git
cd lab6-microservices
./gradlew check
```

### Codespaces (optional)

You can do the lab in [GitHub Codespaces](https://docs.github.com/en/codespaces) instead of a local JDK. Forward ports **8761** (Eureka dashboard) and **4444** (web) to open them in your browser.

You cannot push to the course repository. If you need a remote of your own (Codespaces persistence), **fork** first and open the Codespace from that fork. A fork is not a submission: delivery is the Moodle zip only.

## Objective

Two copies of the accounts service run behind the web front end. You crash one of them. Eureka does not remove it, and `web` keeps failing. Find out why from the numbers Eureka itself shows, then choose an operation that restores the service, and measure it.

Write your prediction in **REPORT.md** before you crash anything (Task 4 says when). Then compare it with what you measured, and explain each difference.

### Oral defence (all students)

An oral defence is **possible for everyone**, not only for the bonus. The teacher may ask you to explain this lab in person.

You are expected to **know** the submission and to **justify all decisions** in it: what you predicted, what you changed, what you observed, how you measured it, and any AI use. If you cannot explain a choice, you do not own it.

## What the system already does

The starter is based on [Microservices with Spring](https://spring.io/blog/2015/07/14/microservices-with-spring) by Paul Chapman. It has four services:

| Module | Port | Role |
| --- | --- | --- |
| `discovery` | 8761 | Eureka server. Keeps the registry of running instances. Dashboard at <http://localhost:8761>. |
| `config` | 8762 | Config Server. Serves the files in `config/config/`; `accounts-service.yml` goes to the service named `accounts-service`. |
| `accounts` | 3333 | REST API over an in-memory database: `/accounts/{number}` and `/accounts/owner/{text}`. |
| `web` | 4444 | MVC front end. Calls `http://ACCOUNTS-SERVICE`, a service name, not a host. |

At startup, `accounts` and `web` read their configuration from `config`, then register with Eureka under their `spring.application.name`. A registered instance sends a heartbeat every 30 seconds to keep its lease. Eureka removes an instance when it deregisters on a clean shutdown, or when its lease expires without a heartbeat, unless **self-preservation** stops it.

`web` builds its HTTP client from a `@LoadBalanced` `RestClient.Builder` (`web/src/main/java/web/config/WebServerConfiguration.java`). Spring Cloud LoadBalancer replaces `ACCOUNTS-SERVICE` with one registered instance per request, round-robin. `web` does not ask Eureka on every request: it works from copies of the registry that it refreshes periodically.

Eureka keeps its production defaults in this starter. The [Spring Cloud Netflix reference](https://docs.spring.io/spring-cloud-netflix/reference/spring-cloud-netflix.html), the [Eureka wiki](https://github.com/Netflix/eureka/wiki) and Spring Cloud LoadBalancer's [caching](https://docs.spring.io/spring-cloud-commons/reference/spring-cloud-commons/loadbalancer.html#loadbalancer-caching) documentation explain each setting.

### Self-preservation and the red line

Eureka does not trust its own silence. Under **System Status**, the dashboard shows how many heartbeats arrived in the last minute (**Renews (last min)**) and how many Eureka needs before it lets leases expire (**Renews threshold**):

```text
Renews threshold = int(expected clients × 60 / 30 × 0.85)
```

- **expected clients**: one per registered instance, plus one. The Eureka server in this lab does not register with itself, and Spring Cloud starts the count at 1 (`defaultOpenForTrafficCount`).
- **60 / 30**: each client should send a heartbeat every 30 seconds, two per minute (`expected-client-renewal-interval-seconds`).
- **0.85**: Eureka tolerates losing 15% of the expected heartbeats (`renewal-percent-threshold`).

Eureka expires leases only while **Renews (last min)** is strictly greater than the threshold; the dashboard then shows **Lease expiration enabled: true**. Otherwise Eureka assumes that the network failed, not the instances, and keeps every instance it has. That is **self-preservation**. In production it stops a network partition, which cuts many healthy instances off from Eureka at once, from emptying the registry.

When **Renews (last min)** is not above the threshold and Eureka started more than five minutes ago (`wait-time-in-ms-when-sync-empty`), the dashboard shows the red line:

```text
EMERGENCY! EUREKA MAY BE INCORRECTLY CLAIMING INSTANCES ARE UP WHEN THEY'RE NOT.
RENEWALS ARE LESSER THAN THRESHOLD AND HENCE THE INSTANCES ARE NOT BEING EXPIRED JUST TO BE SAFE.
```

A handful of instances can trigger it with nothing broken. After `labUp`, three clients are registered (config, accounts and web): `int((3 + 1) × 2 × 0.85) = int(6.8) = 6`. The three send `3 × 2 = 6` heartbeats a minute, and 6 is not greater than 6. Five minutes after Eureka starts, the red line appears although every instance is healthy. In a fleet of hundreds the extra expected client does not matter; in this lab it decides the outcome.

### Lab tasks

The build has Gradle tasks that start, list, stop and crash instances. Each instance runs in the background from its boot jar and writes its log to `.lab/logs/<instance>.log`. `./gradlew tasks --group lab` lists them.

| Command | What it does |
| --- | --- |
| `./gradlew labUp` | Start discovery, config, accounts and web, in that order |
| `./gradlew labStart -Pservice=accounts` | Start one more instance; it takes its port from the Config Server, or the next free one. `-Pport=3333` picks the port |
| `./gradlew labList` | List the instances, whether each process is alive, and whether Eureka lists it |
| `./gradlew labStop -Pinstance=accounts-2222` | Shut an instance down cleanly; it deregisters from Eureka |
| `./gradlew labKill -Pinstance=accounts-3333` | Crash an instance; the process dies at once and cannot deregister |
| `./gradlew labProbe` | Send one request per second through `web` and print the time, the status and the duration. Ctrl+C stops it |
| `./gradlew labDown` | Kill every instance and clear the list |

## Primary task

Use two terminals: one for `labProbe`, one for the other commands. Save your screenshots under `docs/screenshots/` with the names used in **REPORT.md**. The images in this guide show what to expect; your times, ports and addresses will differ.

```bash
./gradlew labUp
./gradlew labList
```

![`labUp` starts the four services in order; `labList` shows them alive and registered](img/lab-up.png)

### Task 1: Registration

Find the line in the `accounts` and `web` logs that shows each one registered with Eureka:

```bash
grep "registration status" .lab/logs/accounts-3333.log .lab/logs/web-4444.log
```

*Windows (PowerShell):* `Select-String "registration status" .lab\logs\accounts-3333.log, .lab\logs\web-4444.log`

![Status 204 means Eureka accepted the registration](img/task1-registration.png)

### Task 2: Dashboard

Open <http://localhost:8761>. `ACCOUNTS-SERVICE`, `CONFIGSERVER` and `WEB-SERVICE` are registered. Note the numbers under **System Status**: **Lease expiration enabled**, **Renews threshold** and **Renews (last min)**. You will need them in Task 6. If you leave the services running for five minutes, the red line appears with nothing broken; [Self-preservation and the red line](#self-preservation-and-the-red-line) explains why.

![The Eureka dashboard with the three registered services](img/task2-dashboard.png)

Open <http://localhost:4444>, search for an account, and check that `web` answers. Right after `web` starts, it may answer with an error for up to half a minute: explain why in Task 6.

![`web` shows an account it fetched from `accounts`](img/task2-web-account.png)

### Task 3: Configuration

Change the port in `config/config/accounts-service.yml` from 3333 to 2222. Do not restart anything. Check what the Config Server now serves:

```bash
curl http://localhost:8762/accounts-service/default
```

![The Config Server serves the new port at once](img/task3-config-server.png)

The running `accounts` instance stays on 3333: it read its configuration once, at startup.

### Task 4: Two instances

Start a second instance. It reads the new configuration and starts on 2222:

```bash
./gradlew labStart -Pservice=accounts
./gradlew labList
```

![`labList` with two `accounts` instances](img/task4-lab-list.png)

Screenshot the dashboard with both `ACCOUNTS-SERVICE` instances. Send a few requests through `web` and use the `accounts-service byNumber() invoked` lines in each log under `.lab/logs/` to see which instance served each one. If every request goes to 3333 at first, wait a minute and try again: explain why in Task 6.

![The dashboard with both `accounts` instances](img/task4-two-instances.png)

**Now write your prediction in REPORT.md, before you read Task 5:** after you crash the 3333 instance, will Eureka remove it, and when? How many requests through `web` will fail, and for how long?

### Task 5: Crash

In the first terminal, start the probe:

```bash
./gradlew labProbe
```

In the second terminal, crash the 3333 instance. A crash gives the instance no chance to deregister:

```bash
./gradlew labKill -Pinstance=accounts-3333
```

Watch for **at least five minutes**. Every minute, run `./gradlew labList` and reload the dashboard. Record whether 3333 leaves Eureka, how the two System Status numbers change, and how many probe requests fail.

What you should see: the dead instance stays in Eureka, and about one request in two fails.

![The probe: requests routed to the dead instance fail](img/task5-probe.png)

![`labList`: the 3333 process is dead, but Eureka still lists it](img/task5-lab-list.png)

![After a few minutes the dashboard shows the red EMERGENCY line](img/task5-dashboard.png)

![A request routed to the dead instance fails in the browser](img/task5-web-error.png)

### Task 6: Operate

First, explain why Eureka keeps the dead instance. Apply the rule in [Self-preservation and the red line](#self-preservation-and-the-red-line) to your own numbers: compute the threshold with two `accounts` instances, the heartbeats a minute before and after the crash, and compare them with what the dashboard showed. Explain what self-preservation protects against in production, and why it acts in this lab.

Then restore the service. Choose one operation, predict its effect, apply it, and measure it with `labProbe` until it prints only `200` for a minute. Restarting the crashed instance on its port is one option (`./gradlew labStart -Pservice=accounts -Pport=3333`); changing the configuration of the Eureka server is another. For the one you chose, say what it would cost in production. Say also what would have changed if you had used `labStop` instead of `labKill`.

When you finish, stop everything and put `config/config/accounts-service.yml` back to 3333:

```bash
./gradlew labDown
```

### Manual verification

1. `./gradlew check` passes.
2. After `./gradlew labUp`, `./gradlew labList` shows four instances alive, and Eureka lists config, accounts and web.
3. <http://localhost:4444/accounts/123456789> shows the account of Keri Lee.

### Code quality

[Ktlint](https://pinterest.github.io/ktlint/) is on the build for the Kotlin modules. If you change Kotlin code, format before you submit:

```bash
./gradlew ktlintFormat
./gradlew ktlintCheck
```

### What to document

English, at least B1. Answer the objective with your own measurements. Commands in the report must actually work.

### Bonus

The bonus is optional. The bonus is **+0.05** on factor **k** (labs; cap **+0.10** across the six labs).

It is not extra work you add at submit time. Sequence:

1. The **student proposes** the extra (what you will do, why it is outstanding, how git history will stay readable). Propose during the lab window, **before** you treat that extra as bonus work.
2. The **instructor accepts** — or refuses if the proposal is too large, off-scope, or late.
3. **Only then** may that extra be done as bonus work.

Examples you may propose: a circuit breaker with a fallback in `web` ([Spring Cloud Circuit Breaker](https://docs.spring.io/spring-cloud-circuitbreaker/reference/) with Resilience4j); retries on another instance with [Spring Cloud LoadBalancer retries](https://docs.spring.io/spring-cloud-commons/reference/spring-cloud-commons/loadbalancer.html); an API gateway in front of `web` and `accounts` ([Spring Cloud Gateway](https://docs.spring.io/spring-cloud-gateway/reference/)); distributed tracing with Micrometer Tracing and Zipkin; configuration refresh without a restart (`@RefreshScope`, Spring Cloud Bus); a persistent database per service with schema migrations; container images and a `compose.yaml` for the four services; a load test that measures the effect of a second instance.

After acceptance implement what was agreed, with tests and documentation another student could follow, then defend it in person.

Git is **mandatory** for the bonus: imperative commit subjects, small logical commits, feature branches, no dump-everything commits. `git rebase -i` is allowed to tidy *your* unpublished history; do not rewrite commits already in a zip you submitted.

Those commits must be in the Moodle zip’s `.git`. You do not push to the course repository.

## Finish and submit

Keep the **REPORT.md** headings. It is an engineering note (predicted, observed, changed, technical decisions, verified, AI), not a restatement of the starter README.

**Only files under git control are reviewed.** Commit what you want evaluated, `docs/screenshots/` included. Untracked files do not count.

The Moodle zip must include the **`.git` directory** (the whole repository, not only the working tree).

```bash
./gradlew check
./gradlew clean
zip -r lab6-microservices-submission.zip . \
  -x ".gradle/*" ".kotlin/*" ".lab/*" "build/*" "*/build/*" ".idea/*" "*.iml" ".DS_Store"
```

*Windows:* a `\` at the end of a line continues the command in bash. Command Prompt and PowerShell do not treat it that way, so the `zip` line breaks. Run this block in [WSL](https://learn.microsoft.com/en-us/windows/wsl/) (Windows Subsystem for Linux).

Do not zip Gradle/Kotlin caches, `.lab/`, `build/`, or IDE files.

Deadline **11 December 2026, 23:59**. Submit **only on Moodle**: the zip after `./gradlew clean`, **with `.git`**. There is no GitHub delivery.

### REPORT.md

Do **not** delete the headings. Do **not** report a percentage of “AI vs original lines”.

1. **What I predicted** — what the crash in Task 5 will do to Eureka and to `web`, *before* running it
2. **What I observed** — screenshots, `labList` and probe output per task, the System Status numbers, and the times you measured
3. **What I changed** — configuration files, the operation you chose in Task 6, and why
4. **Technical decisions** — why Eureka kept the dead instance, what self-preservation protects in production, what your operation costs, and where your prediction was wrong
5. **How I verified** — the commands you ran and how you measured each time
6. **AI disclosure** — the [AI use](#ai-use) table, **or** **No AI assistance**

**Thin (fails):** `Tools: ChatGPT. Used for: the assignment.`

**Adequate:** named tool; one concrete purpose; a prompt or two; files touched; what you ran and what you changed after the model’s draft.

## AI use

The group project scores **AI use (10%)**: GenAI and agents to boost delivery, with disclosure you can defend. This lab is where you **practise that disclosure**. Lab 6 itself stays **limited**: assistive GenAI only — **not** a full or substantial generated solution. The prediction and the measurements are yours: do not generate them. You may add an `AGENTS.md` or a project skill so the agent follows this guide ([Agent instructions](#agent-instructions)).

If you cannot explain it without the tool, you do not own it. This course grades **web engineering judgment** (specify, design, verify).

### Agent instructions

You may give the agent this lab as **one** of these files.

**Always on: `AGENTS.md`.** Put it in the repository root. Cursor and Claude Code read it on every turn in this repo. Plain Markdown, with no YAML header:

```markdown
# Lab 6

The task is in `docs/GUIDE.md`.
Work only on the task I name.
Edit only files under `config/config/` unless I name another file.
After an edit, run `./gradlew check` and report the result.
```

Claude Code also reads `CLAUDE.md` from the repository root. Same text, that filename, when Claude is the tool you use.

**On demand: a skill.** The agent loads it when your request matches the `description`. Claude looks in `.claude/skills/lab6-microservices/SKILL.md`. Cursor looks in `.cursor/skills/lab6-microservices/SKILL.md`.

```markdown
---
name: lab6-microservices
description: Use when working on the Web Engineering Lab 6 Eureka and Config Server microservices in this repository.
---

# Lab 6 Replicas & Ops

The task is in `docs/GUIDE.md`.
Work only on the task I name.
Edit only files under `config/config/` unless I name another file.
After an edit, run `./gradlew check` and report the result.
```

The `description` is the trigger. The lines under the title are the orders, the same orders as in `AGENTS.md`.

The examples are a start. Rewrite them for the way you ask: the words in `description`, the file you are editing, and the checks you want run (`./gradlew check`, `./gradlew ktlintCheck`).

Record the file under **Tools / skills** in **REPORT.md**.

### Allowed (assistive)

- Brainstorming and outlines
- Debugging help: a service that does not start or register
- Explaining Eureka, Config Server and Spring Cloud LoadBalancer settings
- Scripts that help you measure (a request loop, a timer)
- Grammar and style on **REPORT.md**
- An `AGENTS.md` or a project skill that points the agent at this guide ([Agent instructions](#agent-instructions))

### Not allowed

- A full or substantial GenAI solution for this individual lab
- A generated prediction, or times you did not measure
- Fabricated results, logs, screenshots, or citations
- Prompts meant to hide assistance
- Pasting exam, personal, or third-party confidential / proprietary material into tools. Your **own** lab in a local IDE agent / Copilot is allowed.

### Minimum if you used AI

Same fields as the project **AI use** slice. Fill them in **REPORT.md**. “I used ChatGPT” is not enough.

| Field | What to write |
| --- | --- |
| **Tools / skills** | Named GenAI and agent tools |
| **Purpose** | What you asked the tool to do (a step, not “do the lab”) |
| **Representative prompts** | Short examples, or an appendix |
| **Affected files/sections** | Where assistance landed |
| **Validation steps** | What you ran (`./gradlew check`, `./gradlew labUp`, `./gradlew labProbe`) and what you changed |
| **Citations** | External snippets you adapted |
| **Human-reviewed** | What you kept, edited, or rejected |

If you used no AI, write **No AI assistance**.

We do **not** use AI detectors. We may look at commits and **REPORT.md**.
