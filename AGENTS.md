# AGENTS.md

## Project Overview

JetBrains IDE plugin ("TS Hover") that provides VSCode-equivalent hover type info, inlay hints, and completions for `.js`, `.mjs`, `.cjs`, and `.vue` files. It launches `typescript-language-server` as an LSP server within commercial JetBrains IDEs (PhpStorm, WebStorm, IntelliJ Ultimate — **not** Community Edition).

## Architecture

All source lives in one package: `com.example.tshover` under `src/main/kotlin/`. Key components:

- **`TsHoverLspServerSupportProvider`** — Entry point. Tells IntelliJ to start the LSP server when a supported file opens. Defines `isTsHoverSupportedFile()` used everywhere.
- **`TsHoverLspServerDescriptor`** — Configures the LSP server launch: finds `typescript-language-server` and `tsdk` paths (project-local → user setting → global npm), builds the command line, sets init options including inlay hint preferences. Also filters internal `__` completion items.
- **`TsHoverTypeInfoService`** — Project-level `@Service` that sends LSP requests (`hover`, `inlayHint`). Parses hover markdown into structured `TypeInfo`. Uses reflection to check `isFileOpened` on the LSP server to avoid spurious warnings.
- **`TsHoverInlayHintsProvider`** — Bridges LSP `textDocument/inlayHint` to IntelliJ's declarative inlay hints API.
- **`TsHoverCompletionContributor`** — Suppresses non-LSP completions when the LSP server is running.
- **`TsHoverStartupActivity`** — Disables built-in `js.type.hints` inlay provider on startup to prevent duplicates.
- **`TsHoverSettings` / `TsHoverSettingsConfigurable`** — Project-level persistent settings for custom server/node paths.

Extension points are registered in `src/main/resources/META-INF/plugin.xml`.

## Build & Test

```bash
./gradlew build          # Compile + test + package
./gradlew test           # Run tests only (JUnit 4, IntelliJ test framework)
./gradlew runIde         # Launch a sandboxed IDE instance with the plugin loaded
```

- Target IDE is **PhpStorm 2025.2** (`platformType=PS` in `gradle.properties`). Change `platformType` to `WS`/`IU` to test other IDEs.
- JVM toolchain: **Java 21**
- Kotlin 2.1.20, IntelliJ Platform Gradle Plugin 2.14.0

## Conventions

- **Single package**: All classes in `com.example.tshover` — no sub-packages.
- **Supported file check**: Always use `isTsHoverSupportedFile(file)` (defined in `TsHoverLspServerSupportProvider.kt`) — don't duplicate extension checks.
- **LSP server access**: Go through `TsHoverTypeInfoService` for LSP requests; don't talk to `LspServerManager` directly from UI/hint code.
- **Settings**: Project-level (`Service.Level.PROJECT`), stored in workspace file. Access via `TsHoverSettings.getInstance(project)`.
- **Logging**: Use `Logger.getInstance(ClassName::class.java)` with `LOG.info`/`LOG.warn`/`LOG.debug`.
- **No TS/TSX handling**: This plugin only handles JS and Vue files. TypeScript files are left to the IDE's built-in support.

## Runtime Dependencies

The plugin itself has no bundled runtime deps. It expects the **user's project** to have:
- `node` on PATH (or configured in settings)
- `typescript-language-server` + `typescript` installed (project-local or global npm)
- A `jsconfig.json` or `tsconfig.json` with `checkJs: true`

The repo's `package.json` devDependencies (`typescript-language-server`, `typescript`, `@vue/language-server`) are for local development/testing only.

## Testing

Tests are in `src/test/kotlin/com/example/tshover/` using JUnit 4 + IntelliJ Platform test framework (`TestFrameworkType.Platform`). Test fixtures in `src/test/resources/testFixtures/`.

