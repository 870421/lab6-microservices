# Lab 6 Replicas & Ops -- Project Report

## What I predicted

- With two `accounts` instances there are four registered clients (config, web, accounts-3333, accounts-2222). The threshold is `int((4 + 1) × 2 × 0.85) = int(8.5) = 8`. With everything healthy they send `4 × 2 = 8` heartbeats a minute, and 8 is not greater than 8, so lease expiration is **already disabled** before the crash.
- After the crash only three clients renew: `3 × 2 = 6` per minute, which is still not greater than 8. The threshold does not go down, because the dead instance is still registered.
- **Prediction: Eureka will never remove accounts-3333** while the system stays like this, not after 90 seconds and not after five minutes. The red EMERGENCY line will appear once Eureka has been up for five minutes.
- `web` round-robins over two instances, one of them dead, so **about one request in two will fail** (an error page after a connection refused, which should be fast because nothing listens on 3333). The failures will go on indefinitely, until someone takes an operation (Task 6).

## What I observed

[Per task, the evidence: your screenshots under `docs/screenshots/`, `labList` and `labProbe` output, the two System Status numbers before and after the crash, and the times you measured. Not the images from the guide.]

![Registration](docs/screenshots/registration.png)

![Dashboard](docs/screenshots/dashboard.png)

![Two accounts instances](docs/screenshots/two-instances.png)

![After the crash](docs/screenshots/crash.png)

![After your operation](docs/screenshots/recovery.png)

## What I changed

[Configuration files, the operation you chose in Task 6, and why. Not a restatement of the starter README.]

## Technical decisions

[Why Eureka kept the dead instance, from the numbers you recorded. What self-preservation protects against in production. What your operation would cost in production, and what `labStop` would have changed. Where your prediction was wrong, and why.]

## How I verified

[Commands you ran, how you measured each time, what you repeated. You remain accountable for correctness.]

## AI disclosure

Fill **either** the list **or** the no-AI line.

- **Tools / skills:** …
- **Purpose:** …
- **Representative prompts:** … (or appendix)
- **Affected files/sections:** …
- **Validation steps:** …
- **Citations:** … (external snippets you adapted)
- **Human-reviewed:** what you checked, changed, or rejected

Or: **No AI assistance** was used for this lab.
