# core (BGSCore + core-api)

BGSCore is the shared engine of the Battlegrounds (BGS) Paper 1.21.8 server. It is a two-module Gradle build:
- `core-api/`: the public API (`me.remag501:core-api`), service interfaces plus `BGSApi`. Every other BGS plugin compiles against it (`compileOnly`).
- `core-plugin/`: the BGSCore server plugin (`BGSCore.jar`). It implements the services and bundles the core-api classes.

Build and test (Java 21; GitHub Packages needs a token):
```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
export GITHUB_ACTOR=<github-user> GITHUB_TOKEN=$(gh auth token)
./gradlew build    # both modules: compile, tests, Checkstyle, plugin.yml validation, jar
```

Before adding or changing a class in `core-plugin`, follow "How Core code is wired" in `.claude/knowledge/architecture.md`: pass in only what a class uses, no static `Bukkit.*`, scheduling only through `TaskManager`, listeners registered in `CorePlugin`. Commands and static helpers follow "Code structure" in `.claude/knowledge/conventions.md`.

Knowledge files (read the relevant ones before changing code):
- `.claude/knowledge/architecture.md`: modules, services, threading, lifecycle, how plugins consume core-api, release flow
- `.claude/knowledge/decisions.md`: settled owner decisions for core
- `.claude/knowledge/gotchas.md`: known pitfalls with file:line
- `.claude/knowledge/conventions.md`: org-wide conventions (same in every repo)
