# javachanges

[English](./README.md) | [简体中文](./README.zh-CN.md)

`javachanges` is a small Java CLI that brings a Changesets-like release planning workflow to Maven and Gradle repositories.

Documentation site: `https://javachanges.icebreaker.top`

It is designed for repositories that want:

- file-based release intents in `.changesets/*.md`
- reviewed release plans before version bumps land
- generated changelog and release notes
- CI-friendly publish checks and release helpers
- optional GitHub and GitLab variable sync helpers

## Status

This repository is the standalone source home for `javachanges`.

The current codebase focuses on:

- adding and validating changesets
- generating release plans
- updating the root Maven project version or Gradle `gradle.properties` version
- generating changelog and release notes
- preparing Maven settings from environment variables
- release preflight and publish helpers
- GitHub and GitLab environment-variable auditing
- GitHub and GitLab release PR / MR and tag automation helpers

## Quick Start

Requirements:

- Java 8+
- Maven 3.8+
- a git repository
- a Maven repository with a root `pom.xml`, or a Gradle repository with `gradle.properties`
- either Maven `<modules>`, Gradle `include(...)` entries in `settings.gradle(.kts)`, or a single root artifact/project

Recommended for target repositories: declare the Maven plugin and run the short local goals:

```xml
<plugin>
  <groupId>io.github.sonofmagic</groupId>
  <artifactId>javachanges</artifactId>
  <version><!-- latest released version --></version>
</plugin>
```

Then inside that repository:

```bash
mvn javachanges:setup
mvn javachanges:init -Djavachanges.config=true
mvn javachanges:next
mvn javachanges:modules
mvn javachanges:status
mvn javachanges:validate
mvn javachanges:plan -Djavachanges.apply=true
mvn javachanges:add -Djavachanges.summary="add release notes command" -Djavachanges.release=minor
mvn javachanges:version
mvn javachanges:write-settings -Djavachanges.settingsMode=release
mvn javachanges:doctor-publish
mvn javachanges:preflight -Djavachanges.tag=v1.2.3
mvn javachanges:publish -Djavachanges.tag=v1.2.3
mvn javachanges:manifest-field -Djavachanges.field=releaseVersion -Djavachanges.fresh=true
mvn javachanges:release-notes -Djavachanges.tag=v1.2.3 -Djavachanges.output=target/release-notes.md
```

The plugin defaults `--directory` to the current Maven project's `${project.basedir}`, so if you run it inside the target repository you usually do not need to pass `--directory` explicitly. The generic `run` goal still exists for commands that do not have a dedicated goal yet.

If you cannot modify the target repository `pom.xml`, or you are using Gradle, use the released CLI from Maven Central instead:

```bash
mvn -q dependency:copy -Dartifact=io.github.sonofmagic:javachanges:<released-version> -DoutputDirectory=.javachanges
java -jar .javachanges/javachanges-<released-version>.jar --help
```

On the current `main` branch, after installing the snapshot locally, you can also run `javachanges` as a Maven plugin:

```bash
./mvnw -q -DskipTests install
mvn io.github.sonofmagic:javachanges:1.17.0-SNAPSHOT:setup
mvn io.github.sonofmagic:javachanges:1.17.0-SNAPSHOT:init -Djavachanges.config=true
mvn io.github.sonofmagic:javachanges:1.17.0-SNAPSHOT:next
mvn io.github.sonofmagic:javachanges:1.17.0-SNAPSHOT:modules
mvn io.github.sonofmagic:javachanges:1.17.0-SNAPSHOT:status
mvn io.github.sonofmagic:javachanges:1.17.0-SNAPSHOT:validate
mvn io.github.sonofmagic:javachanges:1.17.0-SNAPSHOT:plan -Djavachanges.apply=true
mvn io.github.sonofmagic:javachanges:1.17.0-SNAPSHOT:add -Djavachanges.summary="add release notes command" -Djavachanges.release=minor
mvn io.github.sonofmagic:javachanges:1.17.0-SNAPSHOT:write-settings -Djavachanges.settingsMode=release
mvn io.github.sonofmagic:javachanges:1.17.0-SNAPSHOT:doctor-publish
mvn io.github.sonofmagic:javachanges:1.17.0-SNAPSHOT:manifest-field -Djavachanges.field=releaseVersion
mvn io.github.sonofmagic:javachanges:1.17.0-SNAPSHOT:release-notes -Djavachanges.tag=v1.2.3 -Djavachanges.output=target/release-notes.md
```

Repository-local shortcuts for working on `javachanges` itself:

```bash
pnpm ci:local
pnpm ci:local:build
pnpm ci:local:docs
pnpm ci:local:release
./mvnw -B test
./mvnw -B -Pcoverage -Dmaven.repo.local=.m2/repository test
pnpm snapshot:install
pnpm snapshot:preflight
pnpm snapshot:publish:local
pnpm docs:deploy:local
```

These map to the same phases used elsewhere in the docs:

- `ci:local` runs the local CI simulation: Java build checks, docs build, and release automation dry-runs
- `ci:local:build` mirrors the Java build steps from `.github/workflows/ci.yml`
- `ci:local:docs` installs docs dependencies and runs the VitePress build
- `ci:local:release` validates release PR/MR planning, publish readiness, and snapshot publish preflight in dry-run mode only
- `./mvnw -B test` runs the default test suite with build prerequisite checks
- `./mvnw -B -Pcoverage -Dmaven.repo.local=.m2/repository test` also generates a JaCoCo HTML report under `target/site/jacoco/`
- `snapshot:install` installs the current `1.17.0-SNAPSHOT` into local Maven
- `snapshot:preflight` previews a local snapshot publish with `local.dev.001`
- `snapshot:publish:local` publishes a unique snapshot through `central-publishing-maven-plugin`
- `docs:deploy:local` rebuilds `website/dist` and serves it through Wrangler locally

The snapshot shortcuts pin Maven's local repository to `.m2/repository` inside this repository so local bootstrap does not depend on a writable global `~/.m2`.

Snapshot verification:

- Snapshot repository: `https://central.sonatype.com/repository/maven-snapshots/`
- Snapshot metadata pattern: `https://central.sonatype.com/repository/maven-snapshots/io/github/sonofmagic/javachanges/<resolved-snapshot-version>/maven-metadata.xml`
- Snapshot artifact pattern: `https://central.sonatype.com/repository/maven-snapshots/io/github/sonofmagic/javachanges/<resolved-snapshot-version>/javachanges-<timestamped-version>.jar`

Sonatype currently does not provide a working browse UI for hosted snapshots, so the practical verification path is to open `maven-metadata.xml`, open the exact artifact URL, or resolve the dependency from Maven/Gradle.

Published package:

- Maven Central page: `https://central.sonatype.com/artifact/io.github.sonofmagic/javachanges`
- CLI jar URL pattern: `https://repo1.maven.org/maven2/io/github/sonofmagic/javachanges/<released-version>/javachanges-<released-version>.jar`

Released CLI examples against a target repository:

```bash
java -jar .javachanges/javachanges-<released-version>.jar status --directory /path/to/your/repo
java -jar .javachanges/javachanges-<released-version>.jar add --directory /path/to/your/repo
java -jar .javachanges/javachanges-<released-version>.jar plan --directory /path/to/your/repo
```

If you want to work on this repository itself from source, see [Development Guide](docs/development-guide.md).

For Maven repositories, see [Maven Usage Guide](docs/maven-guide.md). The short version is: single-module projects may use a literal root `<version>`, multi-module builds should use `${revision}`, and the Maven plugin is the shortest path for day-to-day commands.

For Gradle repositories, see [Gradle Usage Guide](docs/gradle-guide.md). The short version is: keep `version=...-SNAPSHOT` in `gradle.properties`, define projects in `settings.gradle(.kts)`, and run the released CLI jar directly.

## Changeset Format

`javachanges` now defaults to the same core markdown shape used by Node.js Changesets:

```md
---
"javachanges": minor
---

Add GitHub Actions release automation.
```

Monorepo example:

```md
---
"core": minor
"cli": patch
---

Improve CLI parsing and release planning.
```

How to read it:

- each frontmatter key is a Maven artifactId or Gradle project name
- each value is the semver bump for that artifact: `patch`, `minor`, `major`
- the markdown body is the user-facing summary and notes

Defaults and behavior:

- `javachanges add` writes the official package-map style by default
- if you use `--modules all`, `javachanges` writes all detected Maven artifactIds or Gradle project names
- the first non-empty body line becomes the summary shown in `status`, release PRs, changelogs, and release notes
- changelog sections are grouped by the aggregated release level: `major`, `minor`, `patch`

The shortest hand-written form for a single-module repository is:

```md
---
"javachanges": patch
---

Fix Windows path handling in release-notes generation.
```

Compatibility:

- the old `release` / `modules` / `summary` / `type` frontmatter format is still accepted when reading existing files
- new files should use the official package-map style above

Legacy format example:

```md
---
release: minor
type: ci
modules: javachanges
summary: automate javachanges self-release publishing via GitHub Actions
---
```

Field reference:

- `"artifactId"` / `"projectName"`
  Required in the new format.
  Each frontmatter key is a Maven artifactId or Gradle project name, usually quoted to match official Changesets style.
  For single-module repositories, this is typically the root artifactId or root project name.
  For monorepos, add one entry per affected module.
- `patch` / `minor` / `major`
  Required value for each artifactId entry.
  Controls the semver bump contributed by that module.
  Allowed values: `patch`, `minor`, `major`.
  Typical guidance:
  `patch` for backwards-compatible fixes, docs, chores, CI, or small improvements.
  `minor` for backwards-compatible features.
  `major` for breaking changes.
- body
  Recommended markdown body below the frontmatter.
  The first non-empty line is reused as the summary.
  Additional paragraphs or bullets can hold rollout notes, migration details, or context.
- `type`
  Legacy optional metadata field, only for backwards compatibility with older `javachanges` files.
  New files should generally omit it.
- `release`, `modules`, `summary`
  Legacy fields from the older `javachanges` format.
  Still accepted for parsing existing files, but no longer recommended for new changesets.

## Repository Layout

- `src/main/java`: the CLI source code
- `docs/`: public documentation pages
- `examples/basic-monorepo/`: a minimal Maven example repository with CI templates and generated release-plan snapshots
- `examples/basic-gradle-monorepo/`: a minimal Gradle example repository with CI templates and generated release-plan snapshots
- `website/`: the VitePress site published as static assets with Workers + Wrangler
- Cloudflare can connect this repository directly through Workers Builds, so GitHub does not need a dedicated docs deploy workflow
- `env/release.env.example`: a generic env template for release automation

## Commands

High-value commands:

- `init`
- `setup`
- `add`
- `next`
- `modules`
- `status`
- `validate`
- `plan`
- `sync-snapshot`
- `manifest-field`
- `version`
- `write-settings`
- `init-gradle-tasks`
- `init-env`
- `auth-help`
- `render-vars`
- `doctor-local`
- `doctor-platform`
- `sync-vars`
- `audit-vars`
- `doctor-publish`
- `preflight`
- `publish`
- `gradle-publish`
- `release-notes`
- `ensure-gpg-public-key`
- `release-version-from-tag`
- `release-module-from-tag`
- `assert-module`
- `assert-snapshot`
- `assert-release-tag`
- `module-selector-args`

GitHub-specific helpers:

- `github-release-plan`
- `github-tag-from-plan`
- `github-release-publish-state`
- `github-release-from-plan`
- `init-github-actions`

GitLab-specific helpers:

- `gitlab-release-plan`
- `gitlab-tag-from-plan`
- `gitlab-release`
- `init-gitlab-ci`

## Docs

- [Overview](docs/index.md)
- [Overview (zh-CN)](docs/index.zh-CN.md)
- [Getting Started](docs/getting-started.md)
- [Getting Started (zh-CN)](docs/getting-started.zh-CN.md)
- [Maven Usage Guide](docs/maven-guide.md)
- [Maven Usage Guide (zh-CN)](docs/maven-guide.zh-CN.md)
- [Gradle Usage Guide](docs/gradle-guide.md)
- [Gradle Usage Guide (zh-CN)](docs/gradle-guide.zh-CN.md)
- [Examples Guide](docs/examples-guide.md)
- [Examples Guide (zh-CN)](docs/examples-guide.zh-CN.md)
- [Command Cookbook](docs/command-cookbook.md)
- [Command Cookbook (zh-CN)](docs/command-cookbook.zh-CN.md)
- [Configuration Reference](docs/configuration-reference.md)
- [Configuration Reference (zh-CN)](docs/configuration-reference.zh-CN.md)
- [CLI Reference](docs/cli-reference.md)
- [CLI Reference (zh-CN)](docs/cli-reference.zh-CN.md)
- [Output Contracts](docs/output-contracts.md)
- [Output Contracts (zh-CN)](docs/output-contracts.zh-CN.md)
- [Development Guide](docs/development-guide.md)
- [Development Guide (zh-CN)](docs/development-guide.zh-CN.md)
- [Release Plan Manifest](docs/release-plan-manifest.md)
- [Release Plan Manifest (zh-CN)](docs/release-plan-manifest.zh-CN.md)
- [Troubleshooting Guide](docs/troubleshooting-guide.md)
- [Troubleshooting Guide (zh-CN)](docs/troubleshooting-guide.zh-CN.md)
- [Cloudflare Workers Builds](docs/cloudflare-workers-builds.md)
- [Cloudflare Workers Builds (zh-CN)](docs/cloudflare-workers-builds.zh-CN.md)
- [GitHub Actions Release Flow](docs/github-actions-release.md)
- [GitHub Actions Release Flow (zh-CN)](docs/github-actions-release.zh-CN.md)
- [GitHub Actions Usage Guide](docs/github-actions-guide.md)
- [GitHub Actions Usage Guide (zh-CN)](docs/github-actions-guide.zh-CN.md)
- [GitLab CI/CD Usage Guide](docs/gitlab-ci-guide.md)
- [GitLab CI/CD Usage Guide (zh-CN)](docs/gitlab-ci-guide.zh-CN.md)
- [Publish To Maven Central](docs/publish-to-maven-central.md)
- [Publish To Maven Central (zh-CN)](docs/publish-to-maven-central.zh-CN.md)
- [Use Cases](docs/use-cases.md)
- [Use Cases (zh-CN)](docs/use-cases.zh-CN.md)

## CI release tag protection

`publish`, `gradle-publish`, and `gitlab-release` provide the opt-in `--skip-unrelated-tags true` flag. Independent-versioning repositories can skip whole-repository tags while retaining strict module release validation. Maven goals use `-Djavachanges.skipUnrelatedTags=true`. Enable the option on both publication and Release page creation. See the [GitLab CI/CD guide](docs/gitlab-ci-guide.md). This feature starts with `1.18.0-RELEASE`.

## License

Apache-2.0
