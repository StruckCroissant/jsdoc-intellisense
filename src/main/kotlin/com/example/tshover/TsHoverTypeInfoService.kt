package com.example.tshover

import com.intellij.openapi.components.Service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.platform.lsp.api.LspServer
import com.intellij.platform.lsp.api.LspServerManager
import org.eclipse.lsp4j.*

private val LOG = Logger.getInstance(TsHoverTypeInfoService::class.java)

/**
 * Shared service for obtaining type information from the running LSP server.
 *
 * Both hover tooltips and inlay hints use this service so they always show
 * consistent type data from the same underlying TypeScript analysis.
 */
@Service(Service.Level.PROJECT)
class TsHoverTypeInfoService(private val project: Project) {

    /**
     * Structured type information parsed from LSP hover responses.
     */
    data class TypeInfo(
        val shortType: String,
        val declaration: String,
        val expandedType: String?,
        val jsdocComment: String?,
        val rawMarkdown: String
    )

    /**
     * Get type information at a specific position by sending textDocument/hover.
     */
    fun getTypeInfo(file: VirtualFile, document: Document, offset: Int): TypeInfo? {
        val line = document.getLineNumber(offset)
        val character = offset - document.getLineStartOffset(line)
        return getTypeInfoAtPosition(file, line, character)
    }

    /**
     * Get type information at a specific LSP position (0-based line/character).
     */
    fun getTypeInfoAtPosition(file: VirtualFile, line: Int, character: Int): TypeInfo? {
        val server = findLspServer(file) ?: return null
        val docId = safeGetDocumentIdentifier(server, file) ?: return null

        return try {
            val params = HoverParams(docId, Position(line, character))

            val hover = server.sendRequestSync(5000) { ls ->
                ls.textDocumentService.hover(params)
            } ?: return null

            parseHoverResult(hover)
        } catch (e: Exception) {
            LOG.debug("TS Hover: hover request failed", e)
            null
        }
    }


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

    /**
     * Parse the Hover result into structured TypeInfo.
     *
     * typescript-language-server returns Markdown like:
     * ```typescript
     * const result: Book
     * ```
     * *@type* — {ReturnType<typeof getItem<Book>>}
     */
    internal fun parseHoverResult(hover: Hover): TypeInfo? {
        val contents = hover.contents ?: return null

        // contents is Either<List<Either<String, MarkedString>>, MarkupContent>
        val markdown: String = if (contents.isRight) {
            // MarkupContent (most common for typescript-language-server)
            contents.right.value
        } else {
            // List<Either<String, MarkedString>> (legacy format)
            val parts = contents.left ?: return null
            parts.joinToString("\n\n") { part ->
                if (part.isLeft) part.left else part.right?.value ?: ""
            }
        }

        if (markdown.isBlank()) return null

        // Extract declaration from fenced code block
        val codeBlockRegex = Regex("```\\w*\\n(.*?)\\n```", RegexOption.DOT_MATCHES_ALL)
        val codeMatch = codeBlockRegex.find(markdown)
        val declaration = codeMatch?.groupValues?.get(1)?.trim() ?: markdown.trim()

        // Extract short type from declaration
        val typeRegex = Regex(":\\s*(.+?)$", RegexOption.MULTILINE)
        val typeMatch = typeRegex.find(declaration)
        val shortType = typeMatch?.groupValues?.get(1)?.trim() ?: declaration

        // Extract JSDoc comment (after the code block)
        val jsdocComment = codeMatch?.let {
            val afterBlock = markdown.substring(it.range.last + 1).trim()
            afterBlock.ifBlank { null }
        }

        val expandedType = if (shortType.startsWith("{") || shortType.contains("\n")) {
            shortType
        } else {
            null
        }

        return TypeInfo(
            shortType = shortType,
            declaration = declaration,
            expandedType = expandedType,
            jsdocComment = jsdocComment,
            rawMarkdown = markdown
        )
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

