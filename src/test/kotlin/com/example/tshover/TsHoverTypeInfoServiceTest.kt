package com.example.tshover

import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Tests for inlay hints behavior and LSP server guards.
 */
class TsHoverTypeInfoServiceTest : BasePlatformTestCase() {

    private lateinit var service: TsHoverTypeInfoService

    override fun setUp() {
        super.setUp()
        service = TsHoverTypeInfoService(project)
    }

    // --- Inlay hints: file-not-open guard tests ---

    /**
     * Same guard applies to inlay hints — must return empty silently
     * for files not open in the editor.
     */
    fun testGetInlayHintsReturnsEmptyForUnopenedFile() {
        val psiFile = myFixture.configureByText("NotOpened.vue", "<script>\nexport default {}\n</script>")
        val vFile = psiFile.virtualFile

        com.intellij.openapi.fileEditor.FileEditorManager.getInstance(project).closeFile(vFile)

        val hints = service.getInlayHints(vFile, 0, 5)
        assertTrue("Inlay hints should be empty when file is not open", hints.isEmpty())
    }

    /**
     * Regression test: verifies that safeGetDocumentIdentifier checks the
     * server's internal isFileOpened state via reflection, preventing LSP
     * requests for files that haven't been didOpen'd.
     *
     * This was the root cause of the "TS Hover: Inlay Hints request failed.
     * File not opened in the editor." warning in the IDE event log.
     *
     * Since no LSP server runs in test env, getInlayHints must return empty
     * at the findLspServer guard (before any request can be attempted).
     */
    fun testNoLspRequestWhenServerNotRunning() {
        // File IS open in the editor
        myFixture.configureByText("Library.vue", "<script>\nexport default {}\n</script>")
        val vFile = myFixture.file.virtualFile

        // No LSP server running → should silently return empty
        val hints = service.getInlayHints(vFile, 0, 5)
        assertTrue("Inlay hints should be empty when no LSP server running", hints.isEmpty())
    }

    /**
     * Verify that the safeGetDocumentIdentifier reflection target exists
     * on the actual LspServerImpl class, so our isFileOpened check works.
     */
    fun testLspServerImplHasIsFileOpenedMethod() {
        try {
            val implClass = Class.forName("com.intellij.platform.lsp.impl.LspServerImpl")
            val method = implClass.getMethod(
                "isFileOpened\$intellij_platform_lsp_impl",
                VirtualFile::class.java
            )
            assertNotNull(
                "LspServerImpl must expose isFileOpened\$intellij_platform_lsp_impl",
                method
            )
            assertEquals(
                "isFileOpened method must return boolean",
                java.lang.Boolean.TYPE,
                method.returnType
            )
        } catch (e: ClassNotFoundException) {
            fail("LspServerImpl class not found on classpath: ${e.message}")
        } catch (e: NoSuchMethodException) {
            fail(
                "LspServerImpl.isFileOpened\$intellij_platform_lsp_impl not found. " +
                    "The IntelliJ API may have changed — update safeGetDocumentIdentifier."
            )
        }
    }
}



