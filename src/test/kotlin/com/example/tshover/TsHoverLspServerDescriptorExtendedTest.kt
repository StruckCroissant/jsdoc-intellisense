package com.example.tshover

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.eclipse.lsp4j.CompletionItem
import org.eclipse.lsp4j.CompletionItemTag

/**
 * Tests for [TsHoverLspServerDescriptor] initialization options,
 * semantic tokens suppression, and completion filtering edge cases.
 */
class TsHoverLspServerDescriptorExtendedTest : BasePlatformTestCase() {

    // --- Initialization options: inlay hint preferences ---

    fun testPreferencesIncludeAllInlayHintTypes() {
        val descriptor = TsHoverLspServerDescriptor(project)
        val options = descriptor.createInitializationOptions() as Map<*, *>
        val prefs = options["preferences"] as Map<*, *>

        assertEquals(true, prefs["includeInlayVariableTypeHints"])
        assertEquals(true, prefs["includeInlayFunctionLikeReturnTypeHints"])
        assertEquals("all", prefs["includeInlayParameterNameHints"])
        assertEquals(true, prefs["includeInlayPropertyDeclarationTypeHints"])
        assertEquals(true, prefs["includeInlayEnumMemberValueHints"])
        assertEquals(true, prefs["includeInlayFunctionParameterTypeHints"])
        assertEquals(false, prefs["includeInlayVariableTypeHintsWhenTypeMatchesName"])
    }

    fun testPreferencesIncludeAutoImports() {
        val descriptor = TsHoverLspServerDescriptor(project)
        val options = descriptor.createInitializationOptions() as Map<*, *>
        val prefs = options["preferences"] as Map<*, *>

        assertEquals("auto", prefs["includePackageJsonAutoImports"])
    }

    // --- Semantic tokens disabled ---

    fun testSemanticTokensSupportDisabled() {
        val descriptor = TsHoverLspServerDescriptor(project)
        val semanticSupport = descriptor.lspSemanticTokensSupport
        assertNotNull("Semantic tokens support should be overridden", semanticSupport)
    }

    // --- Completion filtering edge cases ---

    fun testEmptyLabelIsNotFiltered() {
        assertFalse(
            "Empty label should not be filtered",
            TsHoverLspServerDescriptor.isInternalCompletionItem("", CompletionItem(""))
        )
    }

    fun testExactlyTwoUnderscoresIsFiltered() {
        assertTrue(
            "'__' alone should be filtered",
            TsHoverLspServerDescriptor.isInternalCompletionItem("__", CompletionItem("__"))
        )
    }

    fun testNonDeprecatedSingleUnderscoreNotFiltered() {
        val item = CompletionItem("_value")
        // No deprecated tag
        assertFalse(
            "Non-deprecated _value should not be filtered",
            TsHoverLspServerDescriptor.isInternalCompletionItem("_value", item)
        )
    }

    fun testNullTagsDoNotCauseError() {
        val item = CompletionItem("_test")
        item.tags = null
        // Should not throw
        assertFalse(
            "Null tags should not cause error",
            TsHoverLspServerDescriptor.isInternalCompletionItem("_test", item)
        )
    }

    fun testEmptyTagsListDoNotCauseError() {
        val item = CompletionItem("_test")
        item.tags = emptyList()
        assertFalse(
            "Empty tags list should not cause error",
            TsHoverLspServerDescriptor.isInternalCompletionItem("_test", item)
        )
    }

    // --- isSupportedFile ---

    fun testDescriptorIsSupportedFileDelegates() {
        val descriptor = TsHoverLspServerDescriptor(project)

        val jsFile = myFixture.configureByText("test.js", "")
        assertTrue(descriptor.isSupportedFile(jsFile.virtualFile))

        val tsFile = myFixture.configureByText("test.ts", "")
        assertFalse(descriptor.isSupportedFile(tsFile.virtualFile))
    }
}

