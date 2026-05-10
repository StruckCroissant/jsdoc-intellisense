package com.example.tshover

import com.intellij.openapi.components.Service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.platform.lsp.api.LspServer
import com.intellij.platform.lsp.api.LspServerManager
import org.eclipse.lsp4j.InlayHint
import org.eclipse.lsp4j.InlayHintParams
import org.eclipse.lsp4j.Position
import org.eclipse.lsp4j.Range
import org.eclipse.lsp4j.TextDocumentIdentifier

private val LOG = Logger.getInstance(TsHoverTypeInfoService::class.java)

/**
 * Service for obtaining inlay hints from the running LSP server.
 */
@Service(Service.Level.PROJECT)
class TsHoverTypeInfoService(private val project: Project) {


    /**
     * Send textDocument/inlayHint to the LSP server for a range of lines.
     */
    fun getInlayHints(file: VirtualFile, startLine: Int, endLine: Int): List<InlayHint> {
        val server = findLspServer(file) ?: return emptyList()
        val docId = safeGetDocumentIdentifier(server, file) ?: return emptyList()

        return try {
            val params = InlayHintParams(
                docId,
                Range(Position(startLine, 0), Position(endLine, Int.MAX_VALUE))
            )

            server.sendRequestSync(10000) { ls ->
                ls.textDocumentService.inlayHint(params)
            } ?: emptyList()
        } catch (e: Exception) {
            LOG.debug("TS Hover: inlayHint request failed", e)
            emptyList()
        }
    }


    private fun findLspServer(@Suppress("UNUSED_PARAMETER") file: VirtualFile): LspServer? {
        val manager = LspServerManager.getInstance(project)
        val servers = manager.getServersForProvider(TsHoverLspServerSupportProvider::class.java)
        return servers.firstOrNull { it.state == com.intellij.platform.lsp.api.LspServerState.Running }
    }

    /**
     * Safely obtain a TextDocumentIdentifier for the given file.
     *
     * The IntelliJ LSP framework logs a WARN when sendRequestSync receives an
     * error response for a file the server hasn't didOpen'd yet.  The message
     * "File not opened in the editor" appears in the IDE event log prefixed
     * with the descriptor name ("TS Hover:"), confusing users.
     *
     * To prevent this we:
     *   1. Check FileEditorManager.isFileOpen (fast fail).
     *   2. Check the server's internal openedFiles set via reflection
     *      (LspServerImpl.isFileOpened) to confirm didOpen was sent.
     *   3. Construct the URI using the descriptor's getFileUri for correctness.
     *
     * Returns null silently if the file isn't tracked yet.
     */
    private fun safeGetDocumentIdentifier(server: LspServer, file: VirtualFile): TextDocumentIdentifier? {
        // Fast path: file must at least be open in an editor
        if (!FileEditorManager.getInstance(project).isFileOpen(file)) return null

        // Check if the LSP server has actually didOpen'd this file.
        // LspServerImpl has an internal method isFileOpened$intellij_platform_lsp_impl
        // that checks the openedFiles set. We call it via reflection.
        try {
            val isOpenedMethod = server.javaClass.getMethod(
                "isFileOpened\$intellij_platform_lsp_impl",
                VirtualFile::class.java
            )
            val isOpened = isOpenedMethod.invoke(server, file) as? Boolean ?: false
            if (!isOpened) return null
        } catch (_: Exception) {
            // If reflection fails (API changed), fall through and try anyway
        }

        return server.getDocumentIdentifier(file)
    }

    companion object {
        fun getInstance(project: Project): TsHoverTypeInfoService =
            project.getService(TsHoverTypeInfoService::class.java)
    }
}

