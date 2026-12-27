package com.rollinkxx.allhands.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.rollinkxx.allhands.di.AppContainer
import com.rollinkxx.allhands.ui.conversation.ConversationDetailRoute
import com.rollinkxx.allhands.ui.conversation.ConversationListRoute
import com.rollinkxx.allhands.ui.conversation.NewConversationRoute
import com.rollinkxx.allhands.ui.onboarding.OnboardingRoute
import com.rollinkxx.allhands.ui.onboarding.OnboardingScreen
import com.rollinkxx.allhands.data.secure.AuthIdentity
import kotlinx.coroutines.launch

private enum class AppRoute { Onboarding, List, Detail, New }

@Composable
fun AllHandsApp(container: AppContainer) {
    val authRepository = container.authRepository
    var route by rememberSaveable {
        mutableStateOf(
            if (authRepository.storedApiKey() != null) AppRoute.List else AppRoute.Onboarding,
        )
    }
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var identity by remember { mutableStateOf(authRepository.storedIdentity()) }
    var listRefreshKey by rememberSaveable { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    val signOut: () -> Unit = {
        scope.launch {
            authRepository.signOut()
            identity = null
            detailId = null
            route = AppRoute.Onboarding
        }
    }

    when (route) {
        AppRoute.Onboarding -> OnboardingRoute(
            authRepository = authRepository,
            onSignedIn = {
                identity = authRepository.storedIdentity()
                route = AppRoute.List
            },
        )

        AppRoute.List -> ConversationListRoute(
            repository = container.conversationRepository,
            identity = identity,
            onOpenConversation = {
                detailId = it
                route = AppRoute.Detail
            },
            onNewConversation = { route = AppRoute.New },
            onSignOut = signOut,
            onSessionExpired = signOut,
            refreshKey = listRefreshKey,
        )

        AppRoute.New -> NewConversationRoute(
            repository = container.creationRepository,
            onBack = { route = AppRoute.List },
            onConversationCreated = { conversationId ->
                detailId = conversationId
                listRefreshKey += 1
                route = AppRoute.Detail
            },
            onSessionExpired = signOut,
        )

        AppRoute.Detail -> {
            val currentId = detailId
            if (currentId != null) {
                ConversationDetailRoute(
                    conversationId = currentId,
                    repository = container.conversationRepository,
                    filesRepository = container.filesRepository,
                    onBack = {
                        detailId = null
                        listRefreshKey += 1
                        route = AppRoute.List
                    },
                    onSessionExpired = signOut,
                )
            } else {
                LaunchedEffect(Unit) { route = AppRoute.List }
            }
        }
    }
}
