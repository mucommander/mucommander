# Repository instructions

- muCommander is a cross-platform Java/Swing file manager. See `AGENTS.md` for
  project layout and further build and UI guidance.
- Run Gradle with JDK 17 or later; sources compile with `--release 11`. Core
  tests use TestNG and preferences tests use JUnit 5; check other modules.
- Run tests relevant to the change and report any that cannot be run. Add or
  update tests for changed behavior; create a test file when coverage is missing
  and the behavior can reasonably be tested. CI runs `./gradlew test`.
- Write code comments and documentation in English, regardless of the
  conversation language.
- Aim for Google Java Style in new and changed code, even in older files. Use
  braces for new `if` statements, including single statements. Project
  exceptions: four-space indentation and a 120-character line limit.
- Prefer native look and feel; scope UI workarounds to affected platforms and
  look and feels. Verify relevant transitions and report manual checks honestly.
- Update `package/readme.txt` for user-visible changes as specified in
  `specs/release-notes.md`. Don't add a separate bug entry for a regression in
  an unreleased feature; refine its existing entry only if needed.
- When preparing commits for a changed file stored with CRLF in Git, normalize
  it to LF in a separate earlier commit before the substantive change. Preserve
  unrelated work, and commit or push only when requested.
