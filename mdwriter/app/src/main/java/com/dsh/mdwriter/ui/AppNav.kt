package com.dsh.mdwriter.ui

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.dsh.mdwriter.MdApp
import com.dsh.mdwriter.ui.chat.ChatScreen
import com.dsh.mdwriter.ui.chat.ChatViewModel
import com.dsh.mdwriter.ui.editor.EditorScreen
import com.dsh.mdwriter.ui.editor.EditorViewModel
import com.dsh.mdwriter.ui.groups.GroupScreen
import com.dsh.mdwriter.ui.groups.GroupViewModel
import com.dsh.mdwriter.ui.list.DocumentListScreen
import com.dsh.mdwriter.ui.list.DocumentListViewModel
import com.dsh.mdwriter.ui.settings.SettingsScreen
import com.dsh.mdwriter.ui.settings.SettingsViewModel
import com.dsh.mdwriter.ui.versions.VersionsScreen
import com.dsh.mdwriter.ui.versions.VersionsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VmFactory(private val creator: () -> ViewModel) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = creator() as T
}

@Composable
fun AppNav(app: MdApp) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    val listVm: DocumentListViewModel = viewModel(
        factory = remember { VmFactory { DocumentListViewModel(app.repository, app) } }
    )

    fun createAndOpen() {
        scope.launch {
            val groupId = app.repository.defaultGroup()?.id ?: 0L
            val id = app.repository.createDocument("未命名文档", groupId, "# 未命名文档\n\n")
            navController.navigate("editor/$id")
        }
    }

    fun importAndOpen(uri: Uri) {
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        .orEmpty()
                }.getOrDefault("")
            }
            val name = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.substringAfterLast(':')
                ?.substringBeforeLast('.')
                ?.ifBlank { null }
                ?: "导入的文档"
            val groupId = app.repository.defaultGroup()?.id ?: 0L
            val id = app.repository.createDocument(name, groupId, text)
            navController.navigate("editor/$id")
        }
    }

    NavHost(
        navController = navController,
        startDestination = "list",
        enterTransition = {
            fadeIn(animationSpec = tween(180)) +
                slideInHorizontally(animationSpec = tween(220)) { it / 14 }
        },
        exitTransition = {
            fadeOut(animationSpec = tween(140)) +
                slideOutHorizontally(animationSpec = tween(220)) { -it / 14 }
        },
        popEnterTransition = {
            fadeIn(animationSpec = tween(180)) +
                slideInHorizontally(animationSpec = tween(220)) { -it / 14 }
        },
        popExitTransition = {
            fadeOut(animationSpec = tween(140)) +
                slideOutHorizontally(animationSpec = tween(220)) { it / 14 }
        }
    ) {

        composable("list") {
            DocumentListScreen(
                vm = listVm,
                onOpenDocument = { id -> navController.navigate("editor/$id") },
                onOpenGroups = { navController.navigate("groups") },
                onOpenSettings = { navController.navigate("settings") }
            )
        }

        composable(
            route = "editor/{docId}",
            arguments = listOf(navArgument("docId") { type = NavType.LongType })
        ) { entry ->
            val docId = entry.arguments?.getLong("docId") ?: 0L
            val vm: EditorViewModel = viewModel(
                factory = remember(docId) {
                    VmFactory {
                        EditorViewModel(
                            app.repository,
                            app.aiRepository,
                            app.fileStore,
                            app.settings,
                            docId
                        )
                    }
                }
            )
            EditorScreen(
                vm = vm,
                onBack = { navController.popBackStack() },
                onOpenChat = { navController.navigate("chat/$docId") },
                onOpenSettings = { navController.navigate("settings") },
                onOpenVersions = { navController.navigate("versions/$docId") },
                onNewDocument = { createAndOpen() },
                onImportDocument = { uri -> importAndOpen(uri) }
            )
        }

        composable("groups") {
            val vm: GroupViewModel = viewModel(
                factory = remember { VmFactory { GroupViewModel(app.repository) } }
            )
            GroupScreen(
                vm = vm,
                onBack = { navController.popBackStack() },
                onOpenGroup = { groupId ->
                    listVm.selectGroup(groupId)
                    navController.popBackStack()
                }
            )
        }

        composable("settings") {
            val vm: SettingsViewModel = viewModel(
                factory = remember { VmFactory { SettingsViewModel(app.settings) } }
            )
            SettingsScreen(vm = vm, onBack = { navController.popBackStack() })
        }

        composable(
            route = "versions/{docId}",
            arguments = listOf(navArgument("docId") { type = NavType.LongType })
        ) { entry ->
            val docId = entry.arguments?.getLong("docId") ?: 0L
            val vm: VersionsViewModel = viewModel(
                factory = remember(docId) {
                    VmFactory { VersionsViewModel(app.repository, docId) }
                }
            )
            VersionsScreen(vm = vm, onBack = { navController.popBackStack() })
        }

        composable(
            route = "chat/{docId}",
            arguments = listOf(navArgument("docId") { type = NavType.LongType })
        ) { entry ->
            val docId = entry.arguments?.getLong("docId") ?: 0L
            val vm: ChatViewModel = viewModel(
                factory = remember(docId) {
                    VmFactory { ChatViewModel(app.repository, app.aiRepository, docId) }
                }
            )
            ChatScreen(vm = vm, onBack = { navController.popBackStack() })
        }
    }
}
