package com.example.tshover

import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.StoragePathMacros
import com.intellij.openapi.project.Project

@Service(Service.Level.PROJECT)
@State(
    name = "com.example.tshover.TsHoverSettings",
    storages = [Storage(StoragePathMacros.WORKSPACE_FILE)]
)
class TsHoverSettings : PersistentStateComponent<TsHoverSettings.State> {

    data class State(
        /** Custom path to vue-language-server.js (empty = auto-detect) */
        var languageServerPath: String = "",

        /** Custom path to Node.js executable (empty = use system PATH) */
        var nodeExecutablePath: String = "",
    )

    private var myState = State()

    override fun getState(): State = myState

    override fun loadState(state: State) {
        myState = state
    }

    companion object {
        fun getInstance(project: Project): TsHoverSettings =
            project.getService(TsHoverSettings::class.java)
    }
}
