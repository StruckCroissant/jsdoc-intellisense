package com.example.tshover

import com.intellij.codeInsight.hints.declarative.*
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile

/**
 * Bridges LSP textDocument/inlayHint to IntelliJ's declarative inlay hints.
 *
 * Uses the same LSP server and TypeScript analysis as hover, so inlay
 * hints always show consistent type information.
 */
class TsHoverInlayHintsProvider : InlayHintsProvider {

    override fun createCollector(file: PsiFile, editor: Editor): InlayHintsCollector? {
        val vFile = file.virtualFile ?: return null
        if (!isTsHoverSupportedFile(vFile)) return null
        return TsHoverInlayCollector(file.project, vFile, editor)
    }

    private class TsHoverInlayCollector(
        private val project: Project,
        private val vFile: VirtualFile,
        private val editor: Editor
    ) : SharedBypassCollector {

        override fun collectFromElement(element: PsiElement, sink: InlayTreeSink) {
            // Only process at file level to avoid redundant LSP calls per element
            if (element != element.containingFile) return

            // Don't request inlay hints unless the file is actually open in an editor
            // (the LSP server only tracks files that have been opened via didOpen)
            val fem = FileEditorManager.getInstance(project)
            if (!fem.isFileOpen(vFile)) return

            val document = editor.document
            val startLine = 0
            val endLine = document.lineCount - 1

            val service = TsHoverTypeInfoService.getInstance(project)
            val hints = service.getInlayHints(vFile, startLine, endLine)

            val seenOffsets = mutableSetOf<Int>()

            for (hint in hints) {
                val position = hint.position
                val offset = try {
                    document.getLineStartOffset(position.line) + position.character
                } catch (_: Exception) {
                    continue
                }

                if (offset < 0 || offset > document.textLength) continue
                if (!seenOffsets.add(offset)) continue

                // Extract display label
                val label = hint.label?.let { l ->
                    when {
                        l.isLeft -> l.left?.takeIf { it.isNotBlank() }
                        l.isRight -> l.right?.joinToString("") { it.value }
                            ?.takeIf { it.isNotBlank() }
                        else -> null
                    }
                } ?: continue

                val isParam = hint.kind == org.eclipse.lsp4j.InlayHintKind.Parameter

                // Build tooltip — shows expanded type info on hover over the hint
                val tooltip = hint.tooltip?.let { t ->
                    when {
                        t.isLeft -> t.left
                        t.isRight -> t.right?.value
                        else -> null
                    }
                } ?: "TypeScript: $label\nHover over the symbol for full type details."

                sink.addPresentation(
                    position = InlineInlayPosition(offset, isParam, 0),
                    payloads = null,
                    tooltip = tooltip,
                    hintFormat = HintFormat.default
                ) {
                    text(label)
                }
            }
        }
    }
}
