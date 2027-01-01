# Agent instructions

## Project layout

muCommander is a cross-platform, dual-pane file manager written in Java with a
Swing UI. The application entry point is
`src/main/java/com/mucommander/main/muCommander.java`.

- `mucommander-core`: application UI and core behavior.
- `mucommander-preferences` and `mucommander-os-*`: preferences and OS integration.
- `mucommander-protocol-*`, `mucommander-format-*`, `mucommander-viewer-*`:
  protocols, archive formats and viewers.
- `settings.gradle` lists modules; `build.gradle` and module build files define
  their build and test configuration.

## Build and tests

- Use the Gradle wrapper. Running Gradle requires JDK 17 or later; Java sources
  are compiled with `--release 11`.
- CI runs `./gradlew test` on Linux and macOS. Select the affected module and
  test class for focused tests, for example:
  `./gradlew :mucommander-core:test --tests 'com.mucommander.ui.laf.AquaDarkModeTest'`.
- Run tests relevant to the change. Add or update tests for changed behavior;
  create a test file when coverage is missing and the behavior can reasonably
  be tested. Report any tests that could not be run.
- Core tests use TestNG; preferences tests use JUnit 5. Check each other
  module's build file for its test framework.
- If an incremental build fails with `module not found`, a stale core
  `module-info.class` can be the cause. Try
  `./gradlew :mucommander-core:clean` before rerunning the failed command.

## Code and UI

- Write code comments and documentation in English, regardless of the
  conversation language.
- Aim for [Google Java Style](https://google.github.io/styleguide/javaguide.html)
  in new and changed code, including changes to older files. Use braces for
  new `if` statements, even for a single statement. Project formatting
  exceptions are four-space indentation and a 120-character line limit, as in
  `mucommander-code-format.xml`. Do not reformat unrelated code.
- Prefer native look and feel. Restrict UI workarounds to the affected
  platforms and look and feels supported by evidence; check relevant
  transitions in both directions and for regressions in other look and feels.
  Distinguish automated tests from manual visual verification.
- On macOS, startup appearance must be applied before AWT initialization.
  See `muCommander.main()` before changing its initialization order.

## Wiki

- For user-visible changes, check whether the
  [wiki](https://github.com/mucommander/mucommander/wiki) also needs updating.
  Verify existing documentation against the code and preserve useful user
  guidance.
- The wiki is a separate Git repository:
  `https://github.com/mucommander/mucommander.wiki.git`. When a wiki update is
  needed, propose it on a separate wiki branch and include the branch name and
  a link to the wiki diff in the application PR. If you cannot push to the
  wiki, include the proposed changes as a patch or Markdown in the application
  PR for a maintainer to apply. Do not publish changes to the wiki's default
  branch without approval.

## Release notes and commits

- For user-visible changes, update `package/readme.txt` according to
  [specs/release-notes.md](specs/release-notes.md). Do not add a separate bug
  entry for a regression in an unreleased feature; refine its existing entry
  only if needed to describe the user-visible change.
- When preparing commits for a changed file stored with CRLF line endings,
  first normalize that file to LF in a separate commit, then commit the
  substantive changes. Check the version stored in Git rather than assuming
  checkout line endings reflect it. Preserve unrelated changes and do not
  normalize unrelated files. Only commit or push when requested.
