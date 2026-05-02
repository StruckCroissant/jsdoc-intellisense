package com.example.tshover

import com.intellij.codeInsight.hints.declarative.DeclarativeInlayHintsSettings
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity

private val LOG = Logger.getInstance(TsHoverStartupActivity::class.java)

/**
 * Disables PhpStorm's built-in JavaScript/TypeScript type inlay hints
 * so our LSP-powered hints (which resolve JSDoc types correctly) take
 * precedence without showing duplicates.
 */
class TsHoverStartupActivity : ProjectActivity {

    companion object {
        /**
         * Built-in provider IDs from the JavaScript plugin.
         * - js.type.hints → JavaScript language (.js, .mjs, .cjs)
         * We don't touch ts.type.hints since we don't handle .ts/.tsx files.
         */
        private val BUILTIN_TYPE_HINT_PROVIDERS = listOf(
            "js.type.hints"
        )
    }

    override suspend fun execute(project: Project) {
        val settings = DeclarativeInlayHintsSettings.getInstance()

        for (providerId in BUILTIN_TYPE_HINT_PROVIDERS) {
            val isEnabled = settings.isProviderEnabled(providerId)
            if (isEnabled == null || isEnabled) {
                LOG.info("TS Hover: disabling built-in inlay provider '$providerId' (replaced by LSP-powered hints)")
                settings.setProviderEnabled(providerId, false)
            }
        }
    }
}



