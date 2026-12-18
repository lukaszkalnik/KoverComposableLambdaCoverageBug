# Reply on Kotlin/kotlinx-kover#847 to the pointer to #498

> Posted as https://github.com/Kotlin/kotlinx-kover/issues/847#issuecomment-7843887181 (everything below this note).

Thanks, I hadn't found #498 (or #783). Merging lambdas into their outer method would fix this, as long as the merged lines take on the outer method's exclusion.

Two notes for when #498 is implemented:
- The mismatch is a small, local defect in the IntelliJ engine's merge step, reported as [IDEA-397382](https://youtrack.jetbrains.com/issue/IDEA-397382). A fix there would help Kover 0.9.x users before the KGP migration.
- Matching a lambda to its outer method has to handle mangled names: a function with an inline class parameter is compiled as `Foo-abc`, its lambdas as `Foo_abc$lambda$0` ([#848](https://github.com/Kotlin/kotlinx-kover/issues/848)).

Feel free to close this one as a duplicate of #498.
