package com.example.tshover

import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.platform.lsp.api.LspServer
import com.intellij.platform.lsp.api.LspServerSupportProvider
import com.intellij.platform.lsp.api.LspServerSupportProvider.LspServerStarter
import com.intellij.platform.lsp.api.lsWidget.LspServerWidgetItem

private val SUPPORTED_EXTENSIONS = setOf("js", "mjs", "cjs", "vue")

internal fun isTsHoverSupportedFile(file: VirtualFile): Boolean {
    val ext = file.extension?.lowercase() ?: return false
    return ext in SUPPORTED_EXTENSIONS
}

/**
 * Tells IntelliJ when to start the Vue/TypeScript language server.
 *
 * When a supported file (.js, .mjs, .cjs, .vue) is opened, this provider
 * ensures the LSP server is started. The IntelliJ LSP framework then
 * automatically handles:
 *   - Quick Documentation / hover (textDocument/hover)
 *   - Code completion (textDocument/completion)
 *   - Go to Definition (textDocument/definition)
 *   - Diagnostics (textDocument/publishDiagnostics)
 *   - And other LSP features supported by the platform version
 */
class TsHoverLspServerSupportProvider : LspServerSupportProvider {

    override fun fileOpened(
        project: Project,
        file: VirtualFile,
        serverStarter: LspServerStarter
    ) {
        if (isTsHoverSupportedFile(file)) {
            serverStarter.ensureServerStarted(TsHoverLspServerDescriptor(project))
        }
    }

    override fun createLspServerWidgetItem(
        lspServer: LspServer,
        currentFile: VirtualFile?
    ) = LspServerWidgetItem(lspServer, currentFile, settingsPageClass = TsHoverSettingsConfigurable::class.java)
}
