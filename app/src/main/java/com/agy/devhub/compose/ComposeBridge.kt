package com.agy.devhub.compose

import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy

/**
 * Interop bridge between Java MainActivity and Kotlin Jetpack Compose screens.
 */
object ComposeBridge {

    class DashboardStateHolder {
        val uiState: MutableState<SystemUiState> = mutableStateOf(SystemUiState())
        @JvmField @Volatile var isScrollAtTop: Boolean = true
    }

    class ShieldStateHolder {
        val uiState: MutableState<ShieldUiState> = mutableStateOf(ShieldUiState())
        @JvmField @Volatile var isScrollAtTop: Boolean = true
    }

    class SettingsStateHolder {
        val uiState: MutableState<SettingsUiState> = mutableStateOf(SettingsUiState())
    }

    class OsintStateHolder {
        val uiState: MutableState<OsintUiState> = mutableStateOf(OsintUiState())
    }

    class AiChatStateHolder {
        val uiState: MutableState<AiChatUiState> = mutableStateOf(AiChatUiState())
    }

    class DockStateHolder {
        val selectedSection: MutableState<Int> = mutableIntStateOf(0)
    }

    class AiOrbStateHolder {
        val uiState: MutableState<AiOrbUiState> = mutableStateOf(AiOrbUiState())
    }

    @JvmStatic
    fun createFloatingAiOrbView(
        context: Context,
        orbHolder: AiOrbStateHolder,
        chatHolder: AiChatStateHolder,
        orbActions: AiOrbActions,
        chatActions: AiChatComposeActions
    ): ComposeView {
        return ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MsfComposeTheme {
                    FloatingAiOrbOverlay(
                        orbState = orbHolder.uiState.value,
                        chatState = chatHolder.uiState.value,
                        orbActions = orbActions,
                        chatActions = chatActions
                    )
                }
            }
        }
    }

    @JvmStatic
    fun updateAiOrbState(holder: AiOrbStateHolder, newState: AiOrbUiState) {
        holder.uiState.value = newState
    }

    @JvmStatic
    fun notifyThemeChanged() {
        MsfColors.notifyChanged()
    }

    @JvmStatic
    fun createShieldDashboardView(
        context: Context,
        holder: ShieldStateHolder,
        actions: ShieldDashboardActions
    ): ComposeView {
        return ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MsfComposeTheme {
                    ShieldDashboardScreen(
                        state = holder.uiState.value,
                        actions = actions,
                        onScrollAtTopChanged = { holder.isScrollAtTop = it }
                    )
                }
            }
        }
    }

    @JvmStatic
    fun updateShieldState(holder: ShieldStateHolder, newState: ShieldUiState) {
        holder.uiState.value = newState
    }

    @JvmStatic
    fun createSettingsVaultView(
        context: Context,
        holder: SettingsStateHolder,
        actions: SettingsVaultActions
    ): ComposeView {
        return ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MsfComposeTheme {
                    SettingsVaultScreen(
                        state = holder.uiState.value,
                        actions = actions
                    )
                }
            }
        }
    }

    @JvmStatic
    fun updateSettingsState(holder: SettingsStateHolder, newState: SettingsUiState) {
        holder.uiState.value = newState
    }

    @JvmStatic
    fun createOsintDashboardView(
        context: Context,
        holder: OsintStateHolder,
        actions: OsintComposeActions
    ): ComposeView {
        return ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MsfComposeTheme {
                    OsintDashboardScreen(
                        state = holder.uiState.value,
                        actions = actions
                    )
                }
            }
        }
    }

    @JvmStatic
    fun updateOsintState(holder: OsintStateHolder, newState: OsintUiState) {
        holder.uiState.value = newState
    }

    @JvmStatic
    fun createAiChatView(
        context: Context,
        holder: AiChatStateHolder,
        actions: AiChatComposeActions
    ): ComposeView {
        return ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MsfComposeTheme {
                    AiChatStandaloneScreen(
                        state = holder.uiState.value,
                        actions = actions
                    )
                }
            }
        }
    }

    @JvmStatic
    fun updateAiChatState(holder: AiChatStateHolder, newState: AiChatUiState) {
        holder.uiState.value = newState
    }

    @JvmStatic
    fun createSystemDashboardView(
        context: Context,
        holder: DashboardStateHolder,
        actions: SystemDashboardActions
    ): ComposeView {
        return ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MsfComposeTheme {
                    SystemDashboardScreen(
                        state = holder.uiState.value,
                        actions = actions,
                        onScrollAtTopChanged = { holder.isScrollAtTop = it }
                    )
                }
            }
        }
    }

    @JvmStatic
    fun updateSystemState(holder: DashboardStateHolder, newState: SystemUiState) {
        holder.uiState.value = newState
    }

    @JvmStatic
    fun createFloatingDockView(
        context: Context,
        holder: DockStateHolder,
        onSelectTab: (Int) -> Unit
    ): ComposeView {
        return ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MsfComposeTheme {
                    FloatingBottomDock(
                        selectedTab = holder.selectedSection.value,
                        onSelectTab = onSelectTab
                    )
                }
            }
        }
    }

    @JvmStatic
    fun updateSelectedDockTab(holder: DockStateHolder, section: Int) {
        holder.selectedSection.value = section
    }
}
