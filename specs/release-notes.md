# Spec: Keep `package/readme.txt` release notes up to date

## Purpose
`package/readme.txt` is shipped with every distribution and contains the
"What's new since vX.Y.Z ?" section. It must reflect every user-visible change
merged for the upcoming release.

## Rule
Any change that is visible to users MUST add or update an entry in the
"What's new" section of `package/readme.txt` in the **same change** (commit/PR)
that introduces it.

## Sections
Place the entry under exactly one of these headings, keeping this order. Create
the heading if it does not exist yet; omit headings that have no entries.

| Heading          | Use for                                                           |
|------------------|-------------------------------------------------------------------|
| `New features:`  | New capabilities, actions, menus, protocols, formats, look & feels |
| `Improvements:`  | Better behavior/performance/UX of something that already existed  |
| `Localization:`  | Added languages or substantial translation updates                |
| `Bug fixes:`     | Corrections of incorrect behavior, crashes, regressions           |

## Entry format
- One line per entry, starting with `- `.
- Written from the user's perspective, in plain language; say what changed for
  the user, not which class or method was touched.
- Full sentence, starts with a capital letter, ends with a period.
- Mention the platform when the change is platform-specific
  (e.g. "on KDE/Wayland", "on Windows").
- No issue/commit hashes, no file paths, no internal jargon.
- Don't duplicate: if an entry already covers the change, refine it instead of
  adding another. If a bug fix is for a feature that is new in this same
  release, don't add a bug-fix entry; fold it into the feature entry.

## What does NOT need an entry
Refactoring, build/CI changes, dependency bumps with no visible effect, tests,
code comments, and documentation-only changes.

A follow-up to unreleased work needs no new entry only when an existing entry
already describes that specific change. If the existing entry does not cover a
later user-visible improvement, refine that entry to include it.

## Version header
- The heading `What's new since vX.Y.Z ?` (and the dashed underline, which must
  match its length) refers to the previous released version. Don't change it
  unless cutting a new release.
- The banner version (`muCommander vX.Y.Z`) at the top is the upcoming release;
  don't bump it as part of a feature/fix change.

## Agent checklist (before finishing a task)
1. Does the change affect what a user sees or experiences? If no, stop.
2. Open `package/readme.txt` and find the "What's new" section.
3. Pick the correct heading from the table above.
4. Add (or refine) a one-line entry in the required format.
5. Mention the readme update in the commit message/PR description.
