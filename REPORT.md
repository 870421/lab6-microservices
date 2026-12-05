# Lab 6 Replicas & Ops -- Project Report

## What I predicted

- With two `accounts` instances there are four registered clients (config, web, accounts-3333, accounts-2222). The threshold is `int((4 + 1) × 2 × 0.85) = int(8.5) = 8`. With everything healthy they send `4 × 2 = 8` heartbeats a minute, and 8 is not greater than 8, so lease expiration is **already disabled** before the crash.
- After the crash only three clients renew: `3 × 2 = 6` per minute, which is still not greater than 8. The threshold does not go down, because the dead instance is still registered.
- **Prediction: Eureka will never remove accounts-3333** while the system stays like this, not after 90 seconds and not after five minutes. The red EMERGENCY line will appear once Eureka has been up for five minutes.
- `web` round-robins over two instances, one of them dead, so **about one request in two will fail** (an error page after a connection refused, which should be fast because nothing listens on 3333). The failures will go on indefinitely, until someone takes an operation (Task 6).

## What I observed

The raw output of every command is in [`docs/evidence/`](docs/evidence/).

**Task 1 – Registration.** Both clients got `registration status: 204` from Eureka, `web-4444` about 4 s after `accounts-3333` ([task1.txt](docs/evidence/task1.txt)).

![Registration](docs/screenshots/registration.png)

**Task 2 – Dashboard.** About two minutes after Eureka started, with config, accounts and web registered: **Lease expiration enabled = false**, **Renews threshold = 6**, **Renews (last min) = 6**. This matches `int((3 + 1) × 2 × 0.85) = 6` and `3 × 2 = 6`: lease expiration is off from the start, with nothing broken. `http://localhost:4444/accounts/123456789` showed Keri Lee ([web-account.png](docs/screenshots/web-account.png)).

![Dashboard](docs/screenshots/dashboard.png)

**Task 3 – Configuration.** After I changed `server.port` to 2222 in `config/config/accounts-service.yml`, `curl http://localhost:8762/accounts-service/default` served `"server.port":2222` at once, without a restart, while the running instance still answered on 3333 with `200` ([task3.txt](docs/evidence/task3.txt)).

**Task 4 – Two instances.** `labStart -Pservice=accounts` started `accounts-2222`. Six requests through `web` sent 6 s after it registered all went to 3333 (counted with the `byNumber() invoked` lines). Six requests sent 30 s after the registration were split 3 / 3 between 3333 and 2222 ([task4-routing.txt](docs/evidence/task4-routing.txt)). So `web` needed about 30 s after the registration to see the new instance. Dashboard right after: threshold **8**, renews **6**, rising to **7** half a minute later (the one-minute window was still filling with the heartbeats of 2222).

```text
INSTANCE         PORT    PID      PROCESS  IN EUREKA
discovery-8761   8761    18304    alive    -
config-8762      8762    2040     alive    yes
accounts-3333    3333    26348    alive    yes
web-4444         4444    3900     alive    yes
accounts-2222    2222    17648    alive    yes
```

![Two accounts instances](docs/screenshots/two-instances.png)

**Task 5 – Crash.** I started `labProbe` and, a few seconds later, crashed 3333 with `labKill`. The first failed request came 2 s after the crash. Every minute I recorded the dashboard and `labList` ([task5-timeline.txt](docs/evidence/task5-timeline.txt)):

| Since crash | Threshold | Renews (last min) | Lease expiration | Red line | 3333 in Eureka |
| --- | --- | --- | --- | --- | --- |
| before | 8 | 7 | false | no | yes (alive) |
| +1 min | 8 | 7 | false | yes | yes (dead) |
| +2 min | 8 | 6 | false | yes | yes (dead) |
| +3 min | 8 | 6 | false | yes | yes (dead) |
| +4 min | 8 | 6 | false | yes | yes (dead) |
| +5 min | 8 | 6 | false | yes | yes (dead) |
| +6 min | 8 | 6 | false | yes | yes (dead) |

```text
accounts-3333    3333    26348    dead     yes
accounts-2222    2222    17648    alive    yes
```

The dead instance never left Eureka. The probe alternated strictly between a `500` and a `200`:

```text
19:46:52 200 15ms
19:46:55 500 2053ms
19:46:55 200 15ms
19:46:58 500 2021ms
19:46:58 200 18ms
```

Between the crash and the recovery (6 min 41 s) the probe got **129 × 200 and 134 × 500 (51 % failed)**. The failed requests took **2020 ms on average** and the good ones 21 ms. `web` logged `ResourceAccessException ... java.net.SocketTimeoutException: Connect timed out`. The red line appeared about one minute after the crash, when Eureka had been up for about five minutes.

![After the crash](docs/screenshots/crash.png)

**Task 6 – Operation.** I restarted the crashed instance on its port. It registered with Eureka 14 s after the command, when `labStart` returned. The last `500` came 3 s before that. From then on, the probe printed only `200` (128 requests, no failure, over two minutes until I stopped it; the first one took 1371 ms because the JVM was cold):

```text
19:53:32 500 2005ms
19:53:32 200 8ms
19:53:35 200 1371ms
19:53:35 200 7ms
19:53:36 200 16ms
```

So the service was back **14 s after I gave the command**, and with no delay once the new process was listening. Dashboard after the recovery: threshold 8, renews 7 and then **8** once all four clients had a full minute of heartbeats; lease expiration still false and the red line still shown.

![After your operation](docs/screenshots/recovery.png)

## What I changed

- `config/config/accounts-service.yml`: `server.port` from 3333 to 2222 for Tasks 3 and 4, so the second instance started on 2222. I put it back to 3333 at the end (`git checkout` of the file), so the committed version is unchanged.
- **Operation in Task 6: restart the crashed instance on its old port** (`./gradlew labStart -Pservice=accounts -Pport=3333`). I chose it because the real problem is a dead process, not Eureka's settings. The restart fixes the cause and needs no change to the Eureka server and no restart of any other service. `web` already had `localhost:3333` in its cached instance list, so the new process got traffic as soon as it listened; there was no need to wait for any cache.
- No Java or Kotlin code was changed.

## Technical decisions

**Why Eureka kept the dead instance.** Eureka expires leases only while `Renews (last min) > Renews threshold`. With two `accounts` instances the expected clients are 4 + 1 = 5, so the threshold is `int(5 × 2 × 0.85) = 8`. Healthy, the four clients send `4 × 2 = 8` heartbeats a minute; 8 is not greater than 8, so expiration was already off before the crash (and in Task 2 too, 6 vs 6). After the crash the dashboard showed 6 heartbeats a minute (`3 × 2`), further below 8. The threshold stays at 8 because the dead instance is still counted as expected. So Eureka is in self-preservation: it assumes the missing heartbeats come from a network problem and keeps every instance, the dead one included. The extra "+1" client and the small number of instances decide this: in a fleet of hundreds the healthy renewals would be well above 85 %.

**What self-preservation protects against in production.** A network partition between Eureka and many healthy instances: if Eureka expired them all, clients would get an empty registry and the whole system would stop, although the services are still running. It is safer to keep some stale entries than to delete healthy ones. The cost is what we saw: a crashed instance stays listed and clients must deal with it (timeouts, retries, circuit breakers).

**Cost of my operation in production.** Restarting the instance needs a person or an orchestrator to notice the crash and act, and it works only if the cause of the crash is gone (otherwise it crashes again). It keeps self-preservation on, which is good for safety, but until someone acts, every second request fails. In production a supervisor (systemd, Kubernetes) would do this restart automatically. The other option, changing the Eureka server (for example `eureka.server.enable-self-preservation: false` or a lower `renewal-percent-threshold`), would remove the dead instance after its lease (90 s) but needs a Eureka restart, which empties the in-memory registry for a while, and in production it removes the protection against partitions.

**What `labStop` would have changed.** `labStop` shuts the instance down cleanly, so it deregisters from Eureka. The instance leaves the registry at once and the renewals and the expected clients both go down, so nothing is stale. `web` would stop sending traffic to 3333 when its cached copy is refreshed (about 30–35 s, from the Eureka client fetch interval and the LoadBalancer cache), so only a few requests, if any, would fail.

**The other delays.** Right after `web` starts, and right after a new instance registers (Task 4: about 30 s here), `web` does not see the current registry because it uses a local copy fetched from Eureka every 30 s (`registry-fetch-interval-seconds`) and a LoadBalancer cache (35 s TTL by default). Right after `web` starts, its copy may still be empty, so requests fail with no instance available.

**Where the prediction was wrong.**

- I expected the failures to be fast ("connection refused"). They took about 2 s each: on this Windows machine a connection to a closed localhost port is retried until `web`'s 2-second connect timeout (`WebServerConfiguration.java`), so the error was `Connect timed out`. This also made the probe slower: about 263 requests in 6 min 41 s instead of one per second.
- I did not predict that the red line and `Lease expiration enabled: false` would **stay after the recovery**. With four healthy clients the renewals are 8, equal to the threshold, so Eureka stays in self-preservation even when nothing is broken.
- The rest matched: the dead instance was never removed, one request in two failed (51 %), and the failures lasted until the operation.

## How I verified

- `./gradlew check` → `BUILD SUCCESSFUL` before starting.
- `./gradlew labUp` and `./gradlew labList`: four instances alive; config, accounts and web in Eureka. `curl http://localhost:4444/accounts/123456789` contained "Keri Lee".
- Task 1: `grep "registration status" .lab/logs/accounts-3333.log .lab/logs/web-4444.log`.
- System Status: read from `http://localhost:8761/` with `curl`, filtering the *Lease expiration*, *Renews* and *EMERGENCY* lines, before the crash and once a minute for six minutes after it (script loop with `sleep 60`, output in [task5-timeline.txt](docs/evidence/task5-timeline.txt)).
- Task 3: `curl http://localhost:8762/accounts-service/default`.
- Task 4: groups of six `curl` requests through `web` every 15 s, counting new `byNumber() invoked` lines in each instance log, until both instances received traffic.
- Task 5/6: `./gradlew labProbe` ran for the whole experiment with its output saved to [probe.txt](docs/evidence/probe.txt). Times come from the timestamps of the probe, the logs and the timeline. The counts and averages were computed with `awk` over `probe.txt` for the crash window (from the `labKill` to the restart).
- At the end: `./gradlew labDown` and the port back to 3333.
- Each experiment was run once; the per-minute values were stable (renews 6 from +2 min on, strict 500/200 alternation).

## AI disclosure

- **Tools / skills:** Claude Code (Anthropic, model Claude Opus 5.5) in the VS Code extension and ChatGPT. No `AGENTS.md`, `CLAUDE.md` or project skill was used.

- **Purpose:**
  - Claude Code was used to help me understand the assignment and concepts such as Eureka self-preservation, the renewal threshold and the Spring Cloud LoadBalancer cache.
  - It also helped me prepare measurement scripts and understand the results obtained from the logs and probe output.
  - ChatGPT was used to review the final report, check that the AI disclosure matched the lab requirements, and improve some wording and explanations.
  - The prediction, measurements, screenshots and experimental results were produced and recorded by me.

- **Representative prompts** (translated from Spanish):
  - "Explain step by step what I have to do in this lab and what I have to measure."
  - "Help me understand why Eureka keeps the dead instance when the renewals are below the threshold."
  - "Help me interpret these `labProbe` results and the Eureka System Status values."
  - "Review the measurements I obtained and tell me if my explanation is consistent with them."
  - "Review this section of my report and tell me what I can improve in the wording."

- **Affected files/sections:**
  - `REPORT.md`: AI assistance was used to review explanations, wording and conclusions.
  - Measurement scripts/commands used during the experiment were prepared with AI assistance, but the measurements themselves came from my own runs.
  - No application Java or Kotlin source code was changed with AI assistance.

- **Validation steps:**
  - I ran `./gradlew check`, `./gradlew labUp`, `./gradlew labList`, `./gradlew labProbe`, `./gradlew labKill`, `./gradlew labStart` and `./gradlew labDown`.
  - I checked the Eureka dashboard, application logs and saved outputs in `docs/evidence/`.
  - I compared the report values with the saved probe output and screenshots before keeping the final conclusions.
  - All reported times, counts and renewal values come from my own experiment and were not generated by AI.

- **Citations:** `docs/GUIDE.md` for the threshold formula and the Spring Cloud Netflix / Spring Cloud LoadBalancer reference documentation for the default intervals used in the explanation.

- **Human-reviewed:**
  - I wrote the crash prediction before running Task 5.
  - I ran the experiment and collected the screenshots, logs and timing data myself.
  - I checked the calculated failure percentage, response times and renewal values against the saved evidence.
  - I reviewed the AI explanations and changed or rejected them when they did not match my measurements.
  - I reviewed the final wording of `REPORT.md` before including it in the submission.
