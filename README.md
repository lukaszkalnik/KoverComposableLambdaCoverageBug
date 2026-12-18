# Kover: lambdas of `annotatedBy`-excluded composables leak into the report

`tools/run.sh <label> [-P switches]` cleans, runs `:lib:koverXmlReportDebug` and lists every method of `repro.*` in the XML report
(`results/<label>.txt`). Switches:

- `-PloadComposables` — the plain JVM test loads `LambdasKt`, `MultilineLambdasKt` and `MangledLambdasKt`
- `-Probolectric` — run `RenderTest`, which renders some composables with Robolectric
- `-PlambdasClass` — compile with `-Xlambdas=class`
- `-PexcludeSingletons` — add `classes("*.ComposableSingletons$*")` to the Kover excludes
- `-Pjacoco` — `useJacoco()`
- `-PengineVersion=<v>` — force `intellij-coverage-*` on the buildscript classpath (the reporter; the agent is shaded into
  `kover-jvm-agent` and stays 1.0.765)
- `-PkoverVersion=<v>` — Kover plugin version

Reported as https://github.com/Kotlin/kotlinx-kover/issues/847 (text in `ISSUE_DRAFT.md`) and, for the coverage engine, as
https://youtrack.jetbrains.com/issue/IDEA-397382 (text in `YOUTRACK_DRAFT.md`). The lambdas of a composable with a mangled name
(`MangledLambdas.kt`) are reported as https://github.com/Kotlin/kotlinx-kover/issues/848 (text in `ISSUE_DRAFT_2.md`) and
https://youtrack.jetbrains.com/issue/IDEA-397392 (text in `YOUTRACK_DRAFT_2.md`).
