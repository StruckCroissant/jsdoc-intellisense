package com.example.tshover

import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.dsl.builder.panel
import javax.swing.JComponent

class TsHoverSettingsConfigurable(private val project: Project) : Configurable {

    private var languageServerPathField: TextFieldWithBrowseButton? = null
    private var nodeExecutablePathField: TextFieldWithBrowseButton? = null

    override fun getDisplayName(): String = "TS Hover"

    override fun createComponent(): JComponent {
        languageServerPathField = TextFieldWithBrowseButton().apply {
            addBrowseFolderListener(
                project,
                FileChooserDescriptorFactory.createSingleFileDescriptor()
                    .withTitle("Select typescript-language-server Entry Point")
                    .withDescription("Path to typescript-language-server cli.mjs or cli.js")
            )
        }
        nodeExecutablePathField = TextFieldWithBrowseButton().apply {
            addBrowseFolderListener(
                project,
                FileChooserDescriptorFactory.createSingleFileNoJarsDescriptor()
                    .withTitle("Select Node.js Executable")
                    .withDescription("Path to the Node.js binary")
            )
        }

        val settings = TsHoverSettings.getInstance(project)
        languageServerPathField!!.text = settings.state.languageServerPath
        nodeExecutablePathField!!.text = settings.state.nodeExecutablePath

        return panel {
            group("Language Server") {
                row("typescript-language-server path:") {
                    cell(languageServerPathField!!)
                        .comment(
                            "Leave empty to auto-detect from node_modules or global npm.<br>" +
                                "Install with: <code>npm install -D typescript-language-server typescript</code>"
                        )
                }
            }
            group("Node.js Runtime") {
                row("Node executable path:") {
                    cell(nodeExecutablePathField!!)
                        .comment("Leave empty to use <code>node</code> from system PATH.")
                }
            }
            group("How It Works") {
                row {
                    text(
                        "This plugin starts <b>typescript-language-server</b> as an LSP server " +
                            "to provide TypeScript-powered hover and inlay type hints for " +
                            ".js, .mjs, .cjs, and .vue files.<br><br>" +
                            "It wraps <code>tsserver</code> internally, giving you the same " +
                            "type resolution as VSCode.<br><br>" +
                            "<b>Important:</b> A <code>jsconfig.json</code> or <code>tsconfig.json</code> with " +
                            "<code>\"checkJs\": true</code> is required for JSDoc types to resolve in .js files."
                    )
                }
            }
        }
    }

    // ...existing code...
    override fun isModified(): Boolean {
        val settings = TsHoverSettings.getInstance(project)
        return languageServerPathField?.text != settings.state.languageServerPath ||
            nodeExecutablePathField?.text != settings.state.nodeExecutablePath
    }

    override fun apply() {
        val settings = TsHoverSettings.getInstance(project)
        settings.state.languageServerPath = languageServerPathField?.text ?: ""
        settings.state.nodeExecutablePath = nodeExecutablePathField?.text ?: ""
    }

    override fun reset() {
        val settings = TsHoverSettings.getInstance(project)
        languageServerPathField?.text = settings.state.languageServerPath
        nodeExecutablePathField?.text = settings.state.nodeExecutablePath
    }

    override fun disposeUIResources() {
        languageServerPathField = null
        nodeExecutablePathField = null
    }
}
