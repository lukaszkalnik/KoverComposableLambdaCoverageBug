# Kover: lambdas of `annotatedBy`-excluded composables leak into the report

`tools/run.sh <label> [-P switches]` cleans, runs `:lib:koverXmlReportDebug` and lists every method of `repro.*` in the XML report
(`results/<label>.txt`). Switches:

- `-PloadComposables` — the plain JVM test loads `LambdasKt`, `MultilineLambdasKt` and `MangledLambdasKt`
- `-Probolectric` — run `RenderTest`, which renders some composables with Robolectric
- `-PlambdasClass` — compile with `-Xlambdas=class`
- `-PexcludeSingletons` — add `classes("*.ComposableSingletons$*")` to the Kover excludes
- `-Pjacoco` — `useJacoco()`
- `-PengineVersion=<v>` — force `intellij-coverage-*` on the buildscript classpath. On its own this swaps less than it seems,
  see "Which engine classes run" below.
- `-PkoverVersion=<v>` — Kover plugin version
- `-PlocalEngine` — use `kover-jvm-agent:0.9.11-patched` from Maven local instead of `0.9.11`, both for the test JVM and on
  the buildscript classpath (see below). Install the jar under test there first, as described at the end.

Reported as https://github.com/Kotlin/kotlinx-kover/issues/847 (text in `ISSUE_DRAFT.md`) and, for the coverage engine, as
https://youtrack.jetbrains.com/issue/IDEA-397382 (text in `YOUTRACK_DRAFT.md`). The lambdas of a composable with a mangled name
(`MangledLambdas.kt`) are reported as https://github.com/Kotlin/kotlinx-kover/issues/848 (text in `ISSUE_DRAFT_2.md`) and
https://youtrack.jetbrains.com/issue/IDEA-397392 (text in `YOUTRACK_DRAFT_2.md`).

## Which engine classes run

Kover 0.9.11 has `kover-jvm-agent-0.9.11.jar` in two places, and it holds a full copy of the engine classes (1.0.765,
not relocated: `com.intellij.rt.coverage.*` and the shaded `org.*`):

- the test JVM gets it as `-javaagent` (copied to `lib/build/kover/kover-jvm-agent-0.9.11.jar`; its manifest's
  `Boot-Class-Path` names that file, so a swapped jar must keep the name, which Kover's copy does);
- the plugin's buildscript classpath has it too, and there it comes before `intellij-coverage-agent`. The report runs in the
  Gradle daemon with the plugin's classloader.

So `-PengineVersion=<v>` replaces only what `intellij-coverage-reporter` alone contains (`aggregate`, `report.api`,
`instrument`, `verify`, …). The filters, `ProjectContext`, `UnloadedUtil`, `ClassData`/`LineData` and the XML writer
still come from the 1.0.765 copy in `kover-jvm-agent`. That was checked by asking the report task's classloader where it loads
`FilteredMethodStorage` from: `kover-jvm-agent-0.9.11.jar`, also with `-PengineVersion=1.0.777`. `-PlocalEngine` swaps
both copies for `0.9.11-patched`.

Consequences:

- `results/engine777.*` was made with only the reporter part at 1.0.777. A rerun with all engine classes at 1.0.777
  (`kover-jvm-agent` with `com/**` and `org/**` from `intellij-coverage-agent-1.0.777.jar`, `-PlocalEngine
  -PengineVersion=1.0.777`) gives exactly the same methods and lines: `results/engine777-full-load.*` equals
  `results/engine777.*`, and `results/engine777-full-noload.*` equals `results/mangled-noload.*`. The statements
  "same result with 1.0.777" in the issue texts hold.
- The fix for IDEA-397392 (https://github.com/JetBrains/intellij-coverage/pull/69) was checked
  with `kover-jvm-agent` 0.9.11 with only its two changed classes swapped in (`FilteredMethodStorage`,
  `KotlinLocalFunctionInsideIgnoredMethodFilter`, both unchanged between 1.0.765 and the fix's base), with
  `-PlocalEngine -PengineVersion=1.0.SNAPSHOT`:
  - `results/fix-noload.*`: neither `MangledLambdas_8Feqmps$lambda$0$0` nor `MangledLambdas-8Feqmps` is reported; only line 12
    is left of `MangledLambdas.kt`.
  - `results/fix-load.*`: `MangledLambdas-8Feqmps` and line 24 are gone. `MangledLambdas_8Feqmps$lambda$0$0` with lines 21 and
    22 stays, just like every non-mangled lambda in the loaded case (#847 / IDEA-397382, not fixed by it). All other methods
    are the same as in a control run with the original classes.

To build such a jar: copy `kover-jvm-agent-0.9.11.jar`, `zip` the replacement classes into it under their own paths, and
install it as `~/.m2/repository/org/jetbrains/kotlinx/kover-jvm-agent/0.9.11-patched/kover-jvm-agent-0.9.11-patched.jar`
next to a copy of the 0.9.11 POM with the version changed. Leave the manifest alone.
