# AI usage

## Tools and models

- Claude Code in the VS Code extension, model Claude Sonnet 5.6.
- The first Step 1 scaffold was generated with AI assistance in an earlier session; I did not record the model for it.

## How I worked

I wrote the plan first ([PLAN.md](PLAN.md)): the stack, seven steps, how to handle particular seed records and the tests that had to exist. I had the assistant work one step at a time and stop for my review before committing. Corrections were logged in [AI_NOTES.md](AI_NOTES.md).

## Where it accelerated me

- **Review against the brief.** A review of the first loader found rules that held only because of the order and contents of the current seed file.
- **Implementation and tests.** It wrote the API, the web app and their tests (32 backend, 6 frontend).
- **Checking behaviour beyond unit tests.** It drove the running app in a headless browser, and ran a real server with TRACE logging to look for leaks.
- **Packaging and documents.** Docker Compose, the architecture diagrams and the first draft of the README.

## Where I overrode or redirected it

**Backend structure.** The assistant had left most classes in one flat package with a few feature folders. I had it reorganised into layers (controller, service, repository, entity, dto and so on), which also moved the login logic out of the controller into a service.

Why: with most classes side by side, it was hard to see where a given responsibility lived, or to tell web handling apart from business rules and data access. Layer folders are a familiar Spring convention, so a new reader knows where to look. The assistant's structure worked, but it was not one I wanted to maintain or explain.

## Where its output was wrong

These were found by the assistant's own review and testing, not by me. I include them because each one looked finished.

| What was wrong | How it showed | Fix |
|---|---|---|
| The duplicate rule kept whichever record came first. Its one test passed. | Code review | Choose DELIVERED whatever the order |
| Any inactive sender was flagged, even for messages sent before deactivation | Code review | Compare with `deactivatedAt` |
| A warning code said the SSN was masked when nothing masked it | Code review | Renamed; masking added to lists |
| List rows printed message subjects when debug logging was on | TRACE logging test | Redacted, and noisy library loggers held down |
| Old messages showed as SENT for a minute after startup | Running the app in a browser | Expire again once startup finishes |
