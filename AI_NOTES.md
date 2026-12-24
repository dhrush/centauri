# AI notes

- 2026-12-24: The supplied seed files were nested under `seed/seed/`. I preserved the originals and copied them to the planned `seed/users.json` and `seed/messages.json` paths as well as the backend classpath resources.
- 2026-12-24: The first SSN warning assertion failed because the seed loader did not detect the subject pattern. I corrected the detector from a word-boundary regex to a direct SSN shape match and reran the suite successfully.
