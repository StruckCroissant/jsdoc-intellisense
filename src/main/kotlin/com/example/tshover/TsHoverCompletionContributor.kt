package com.example.tshover

import com.intellij.codeInsight.completion.*
import com.intellij.codeInsight.lookup.LookupElementDecorator
import com.intellij.platform.lsp.api.LspServerManager
import com.intellij.platform.lsp.api.LspServerState

/**
 * Suppresses non-LSP completions (emmet, built-in JS, etc.) for JS/Vue
 * files where our LSP server is active.
 *
 * Registered with order="first" so it runs before other contributors.
 * It collects results from all remaining contributors, keeps only those
 * originating from the LSP framework, and calls stopHere() to prevent
 * further contributors from adding irrelevant items.
 */
class TsHoverCompletionContributor : CompletionContributor() {

    override fun fillCompletionVariants(parameters: CompletionParameters, result: CompletionResultSet) {
        val file = parameters.originalFile.virtualFile ?: return
        if (!isTsHoverSupportedFile(file)) return

        // Only suppress if our LSP server is actually running
        val project = parameters.editor.project ?: return
        val manager = LspServerManager.getInstance(project)
        val servers = manager.getServersForProvider(TsHoverLspServerSupportProvider::class.java)
        val hasRunningServer = servers.any { it.state == LspServerState.Running }
        if (!hasRunningServer) return

        // Collect all remaining completions, only keep LSP-originated ones
        result.runRemainingContributors(parameters) { completionResult ->
            if (isLspCompletion(completionResult)) {
                result.passResult(completionResult)
            }
        }
        result.stopHere()
    }

    private fun isLspCompletion(completionResult: CompletionResult): Boolean {
        val element = completionResult.lookupElement
        // LSP completions are wrapped in LspLookupElementDecorator
        // which extends LookupElementDecorator
        if (element is LookupElementDecorator<*>) {
            val className = element.javaClass.name
            if (className.contains("Lsp")) return true
        }
        return false
    }
}
