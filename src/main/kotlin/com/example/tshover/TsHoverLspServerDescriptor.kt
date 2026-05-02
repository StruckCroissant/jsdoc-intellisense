package com.example.tshover

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.platform.lsp.api.ProjectWideLspServerDescriptor
import com.intellij.platform.lsp.api.customization.LspCompletionSupport
import com.intellij.platform.lsp.api.customization.LspSemanticTokensSupport
import com.intellij.psi.PsiFile
import java.io.File

private val LOG = Logger.getInstance(TsHoverLspServerDescriptor::class.java)

/**
 * Configures how to launch typescript-language-server and what initialization
 * options to pass.
 *
 * typescript-language-server is the standard LSP wrapper around TypeScript's
 * tsserver. It provides hover, completion, go-to-definition, and diagnostics
 * for .js, .ts, .tsx, .mjs, .cjs, and .vue files.
 *
 * It correctly resolves JSDoc type annotations such as:
 *   @type {ReturnType<typeof getItem<Book>>}
 */
class TsHoverLspServerDescriptor(project: Project) :
    ProjectWideLspServerDescriptor(project, "TS Hover") {


    /** Cached result of Vue plugin availability check (expensive disk I/O). */
    private val vuePluginAvailable: Boolean by lazy { findVueTypeScriptPluginPath() != null }

    override fun isSupportedFile(file: VirtualFile): Boolean {
        if (!isTsHoverSupportedFile(file)) return false
        // Don't claim Vue file support if @vue/typescript-plugin isn't installed —
        // typescript-language-server would reject didOpen and log noisy errors.
        if (file.extension?.lowercase() == "vue" && !vuePluginAvailable) return false
        return true
    }

    /**
     * Explicitly map file extensions to LSP language IDs.
     * The platform's default mapping doesn't include "vue", which causes
     * typescript-language-server to reject the didOpen notification.
     */
    override fun getLanguageId(file: VirtualFile): String {
        return when (file.extension?.lowercase()) {
            "vue" -> "vue"
            "mjs", "cjs" -> "javascript"
            else -> super.getLanguageId(file)
        }
    }

    /**
     * Disable LSP semantic tokens so the server doesn't override the IDE's
     * built-in syntax highlighting (which would make the editor appear white).
     */
    @Suppress("DEPRECATION")
    override val lspSemanticTokensSupport = object : LspSemanticTokensSupport() {
        override fun shouldAskServerForSemanticTokens(psiFile: PsiFile): Boolean = false
    }

    /**
     * Filter LSP completions to remove internal TypeScript/Vue properties
     * (e.g. __proto__, __esModule, __vue__componentAutoImport) that leak
     * into the completion list.
     *
     * Note: createLookupElement is @NotNull so we cannot return null.
     * Instead we return a LookupElement with an unmatchable lookup string.
     */
    @Suppress("DEPRECATION")
    override val lspCompletionSupport = object : LspCompletionSupport() {
        override fun createLookupElement(
            parameters: com.intellij.codeInsight.completion.CompletionParameters,
            item: org.eclipse.lsp4j.CompletionItem
        ): com.intellij.codeInsight.lookup.LookupElement {
            val label = item.label ?: ""
            if (isInternalCompletionItem(label, item)) {
                // Return a LookupElement that will never match any user input
                return com.intellij.codeInsight.lookup.LookupElementBuilder
                    .create("\u0000__filtered__${label}")
                    .withLookupString("\u0000__filtered__${label}")
            }
            return super.createLookupElement(parameters, item)!!
        }
    }

    companion object {
        /** Prefixes and exact names of internal TS/JS/Vue runtime properties to filter */
        private val INTERNAL_PREFIXES = listOf("__")
        private val INTERNAL_NAMES = setOf(
            "__proto__", "__esModule", "__defineGetter__", "__defineSetter__",
            "__lookupGetter__", "__lookupSetter__", "__vue__componentAutoImport"
        )

        fun isInternalCompletionItem(label: String, item: org.eclipse.lsp4j.CompletionItem): Boolean {
            // Filter known internal names
            if (label in INTERNAL_NAMES) return true
            // Filter all dunder (__) prefixed properties — these are always internal
            if (label.startsWith("__")) return true
            // Filter items explicitly marked as deprecated with internal-looking tags
            val tags = item.tags ?: emptyList()
            if (tags.contains(org.eclipse.lsp4j.CompletionItemTag.Deprecated) && label.startsWith("_")) return true
            return false
        }
    }

    override fun createCommandLine(): GeneralCommandLine {
        val serverPath = findLanguageServerPath()
        val nodePath = findNodeExecutable()

        LOG.info("TS Hover: starting language server at $serverPath with node=$nodePath")

        return GeneralCommandLine(nodePath, serverPath, "--stdio").apply {
            withWorkDirectory(project.basePath)
            withEnvironment("NODE_OPTIONS", "--max-old-space-size=3072")
        }
    }

    override fun createInitializationOptions(): Any {
        val tsdk = findTsdkPath()
        LOG.info("TS Hover: using tsdk=$tsdk")

        warnIfNoProjectConfig()

        val options = mutableMapOf<String, Any>(
            "tsserver" to mapOf(
                "path" to "$tsdk/tsserver.js"
            ),
            "preferences" to mapOf(
                "includePackageJsonAutoImports" to "auto",
                // Enable inlay type hints — same types shown on hover
                "includeInlayVariableTypeHints" to true,
                "includeInlayFunctionLikeReturnTypeHints" to true,
                "includeInlayParameterNameHints" to "all",
                "includeInlayPropertyDeclarationTypeHints" to true,
                "includeInlayEnumMemberValueHints" to true,
                "includeInlayFunctionParameterTypeHints" to true,
                "includeInlayVariableTypeHintsWhenTypeMatchesName" to false
            )
        )

        // Configure @vue/typescript-plugin so typescript-language-server can
        // handle .vue files. Without this, didOpen with languageId "vue" is
        // rejected by the server, causing "Cannot open document" errors.
        val vuePluginPath = findVueTypeScriptPluginPath()
        if (vuePluginPath != null) {
            LOG.info("TS Hover: enabling Vue support via @vue/typescript-plugin at $vuePluginPath")
            options["plugins"] = listOf(
                mapOf(
                    "name" to "@vue/typescript-plugin",
                    "location" to vuePluginPath,
                    "languages" to listOf("vue")
                )
            )
        } else {
            LOG.warn(
                "TS Hover: @vue/typescript-plugin not found — Vue SFC support disabled. " +
                    "Install with: npm install -D @vue/language-server"
            )
        }

        return options
    }

    /**
     * Warn the user if there's no jsconfig.json or tsconfig.json in the project root.
     * Without one, TypeScript won't process JSDoc type annotations and everything
     * resolves to `any`.
     */
    private fun warnIfNoProjectConfig() {
        val projectBase = project.basePath ?: return
        val hasJsConfig = File("$projectBase/jsconfig.json").exists()
        val hasTsConfig = File("$projectBase/tsconfig.json").exists()

        if (!hasJsConfig && !hasTsConfig) {
            LOG.warn("TS Hover: no jsconfig.json or tsconfig.json found — JSDoc types may not resolve")
            try {
                NotificationGroupManager.getInstance()
                    .getNotificationGroup("TS Hover")
                    .createNotification(
                        "TS Hover: No jsconfig.json found",
                        "JSDoc type annotations (like <code>@type</code>) require a " +
                            "<code>jsconfig.json</code> or <code>tsconfig.json</code> with " +
                            "<code>\"checkJs\": true</code> to resolve properly.<br><br>" +
                            "Create a minimal <code>jsconfig.json</code>:<br>" +
                            "<code>{\"compilerOptions\":{\"checkJs\":true,\"allowJs\":true," +
                            "\"strict\":true,\"target\":\"ESNext\",\"module\":\"ESNext\"," +
                            "\"moduleResolution\":\"bundler\"}}</code>",
                        NotificationType.WARNING
                    )
                    .notify(project)
            } catch (e: Exception) {
                LOG.warn("Could not show notification: ${e.message}")
            }
        }
    }

    /**
     * Locate typescript-language-server entry point.
     *
     * Search order:
     *   1. Project-local: node_modules/typescript-language-server/lib/cli.mjs
     *   2. User setting (custom path from plugin settings)
     *   3. Global npm installation
     */
    private fun findLanguageServerPath(): String {
        val projectBase = project.basePath
            ?: throw IllegalStateException("No project base path")

        // 1. Project-local
        for (entry in listOf("lib/cli.mjs", "lib/cli.js")) {
            val localPath = "$projectBase/node_modules/typescript-language-server/$entry"
            if (File(localPath).exists()) return localPath
        }

        // 2. User-configured custom path
        val settings = TsHoverSettings.getInstance(project)
        val customPath = settings.state.languageServerPath
        if (customPath.isNotBlank() && File(customPath).exists()) return customPath

        // 3. Global npm
        val globalPath = resolveGlobalPackagePath()
        if (globalPath != null) return globalPath

        throw IllegalStateException(
            "Cannot find typescript-language-server. Install it with:\n" +
                "  npm install -D typescript-language-server typescript\n" +
                "Or set the path in Settings → Tools → TS Hover."
        )
    }

    /**
     * Find the Node.js executable.
     */
    private fun findNodeExecutable(): String {
        val settings = TsHoverSettings.getInstance(project)
        val customNode = settings.state.nodeExecutablePath
        if (customNode.isNotBlank() && File(customNode).exists()) return customNode
        return "node"
    }

    /**
     * Find the TypeScript SDK (lib/) directory.
     * The language server needs this to locate tsserver.js and TypeScript's
     * type-checking libraries (lib.d.ts, lib.es2017.d.ts, etc.).
     *
     * Search order:
     *   1. Project-local node_modules/typescript/lib
     *   2. Global npm typescript installation
     */
    internal fun findTsdkPath(): String {
        val projectBase = project.basePath ?: ""

        // 1. Project-local
        val localTsdk = "$projectBase/node_modules/typescript/lib"
        if (File(localTsdk).isDirectory) return localTsdk

        // 2. Global npm
        val globalTsdk = resolveGlobalTsdkPath()
        if (globalTsdk != null) return globalTsdk

        LOG.warn("TS Hover: could not find TypeScript SDK — types will not resolve")
        return localTsdk
    }

    /**
     * Find the @vue/typescript-plugin package, which enables Vue SFC support
     * in typescript-language-server via tsserver's plugin mechanism.
     *
     * This plugin is bundled with @vue/language-server (Volar). Search order:
     *   1. Project-local node_modules/@vue/typescript-plugin
     *   2. Global npm installation
     *
     * Returns the directory path, or null if not found.
     */
    private fun findVueTypeScriptPluginPath(): String? {
        val projectBase = project.basePath ?: return null

        // 1. Project-local
        val localPath = "$projectBase/node_modules/@vue/typescript-plugin"
        if (File(localPath).isDirectory) return localPath

        // 2. Global npm
        return try {
            val process = ProcessBuilder("npm", "root", "-g")
                .redirectErrorStream(true)
                .start()
            val exitCode = process.waitFor()
            if (exitCode != 0) return null

            val globalRoot = process.inputStream.bufferedReader().readText().trim()
            val globalPath = "$globalRoot/@vue/typescript-plugin"
            if (File(globalPath).isDirectory) globalPath else null
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveGlobalTsdkPath(): String? {
        return try {
            val process = ProcessBuilder("npm", "root", "-g")
                .redirectErrorStream(true)
                .start()
            val exitCode = process.waitFor()
            if (exitCode != 0) return null

            val globalRoot = process.inputStream.bufferedReader().readText().trim()
            val path = "$globalRoot/typescript/lib"
            if (File(path).isDirectory) path else null
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveGlobalPackagePath(): String? {
        return try {
            val process = ProcessBuilder("npm", "root", "-g")
                .redirectErrorStream(true)
                .start()
            val exitCode = process.waitFor()
            if (exitCode != 0) return null

            val globalRoot = process.inputStream.bufferedReader().readText().trim()
            for (entry in listOf("lib/cli.mjs", "lib/cli.js")) {
                val path = "$globalRoot/typescript-language-server/$entry"
                if (File(path).exists()) return path
            }
            null
        } catch (_: Exception) {
            null
        }
    }
}
