---
name: changelog
description: Update CHANGELOG.md after code changes — runs automatically, not user-invoked
disable-model-invocation: true
---

# Changelog Update Rule

**This is NOT a user-invocable skill.** It is a standing instruction that MUST be followed every time code in the project is edited.

## Rule

After completing any code changes to the project (any file under `app/`, `gradle/`, `build.gradle.kts`, etc.), you MUST update `CHANGELOG.md` in the project root before considering the task done.

## How to Update

1. Read the current `CHANGELOG.md`.
2. Add entries under `## [Unreleased]` in the appropriate subsection:
   - **Added** — new features, new files, new composables, new API endpoints
   - **Changed** — modifications to existing behavior, refactors, signature changes
   - **Fixed** — bug fixes
   - **Removed** — deleted features, removed files, deprecated code
   - **Security** — vulnerability fixes
3. Each entry should be a single bullet point that:
   - Starts with **bold text** naming the change (e.g., `**Model comparison dialog**`)
   - Follows with a concise description of what changed and why
   - Mentions affected files/classes if helpful for future reference
4. Group related changes into a single bullet when they're part of the same logical change.
5. Do NOT add entries for non-code changes (docs, education files, CLAUDE.md updates).

## Format

Follow [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) format strictly:

```markdown
## [Unreleased]

### Added
- **Feature name** — description of what was added and why.

### Changed
- **What changed** — description of the modification.

### Fixed
- **Bug name** — description of what was broken and how it was fixed.
```

## When to Create a Release

When the user asks to tag a release or cut a version, move everything from `## [Unreleased]` into a new version section with the date:

```markdown
## [1.0.0] - 2026-03-13

### Added
...
```
