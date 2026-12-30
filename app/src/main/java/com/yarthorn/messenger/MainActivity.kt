package com.yarthorn.messenger

import com.yarthorn.messenger.ui.i18n.t
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import com.yarthorn.messenger.calls.CallBar
import com.yarthorn.messenger.calls.callBarVisible
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import android.graphics.drawable.ColorDrawable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import com.yarthorn.messenger.ui.theme.Tg
import androidx.compose.runtime.remember
import androidx.fragment.app.FragmentActivity
import com.yarthorn.messenger.data.AppSettings
import com.yarthorn.messenger.ui.lock.LockScreen
import com.yarthorn.messenger.ui.profile.ContactProfileScreen
import com.yarthorn.messenger.ui.profile.MyProfileScreen
import com.yarthorn.messenger.ui.lock.PasscodeSetupScreen
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.navArgument
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.ui.chat.ChatScreen
import com.yarthorn.messenger.ui.HomeScreen
import com.yarthorn.messenger.ui.chats.ArchiveScreen
import com.yarthorn.messenger.ui.components.AppDialog
import com.yarthorn.messenger.ui.components.Kind
import com.yarthorn.messenger.ui.components.WideButton
import com.yarthorn.messenger.ui.settings.NotifyScreen
import com.yarthorn.messenger.ui.settings.SecurityScreen
import com.yarthorn.messenger.ui.login.LoginScreen
import com.yarthorn.messenger.ui.groups.GroupProfileScreen
import com.yarthorn.messenger.ui.groups.NewGroupScreen
import com.yarthorn.messenger.ui.theme.YarthornTheme
import com.yarthorn.messenger.ui.settings.AppearanceScreen
import com.yarthorn.messenger.ui.chat.ChatMediaScreen
import androidx.core.view.WindowCompat

/**
 * «Назад» внутри приложения. Обычный popBackStack() при быстром двойном нажатии
 * убирал и главный экран - и оставался пустой экран до перезапуска. Главный экран не трогаем.
 */
private fun NavHostController.safeBack() {
    if (previousBackStackEntry != null) popBackStack()
}

// FragmentActivity (а не ComponentActivity) - нужна для системного окна отпечатка/лица.
class MainActivity : FragmentActivity() {

    /** Чат, который нужно открыть (пришли из уведомления). */
    private var pendingChat by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) pendingChat = intent.getStringExtra(Notifier.EXTRA_CHAT)

        setContent {
            val dark = AppSettings.darkTheme ?: isSystemInDarkTheme()

            // С блокировкой - не показывать содержимое в списке недавних приложений (Android 13+).
            LaunchedEffect(AppSettings.lockEnabled) {
                if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!AppSettings.lockEnabled)
            }

            // Фоновый сервис работает, пока есть аккаунт.
            LaunchedEffect(XmppClient.hasAccount) {
                val service = Intent(this@MainActivity, XmppService::class.java)
                if (XmppClient.hasAccount) {
                    ContextCompat.startForegroundService(this@MainActivity, service)
                } else {
                    stopService(service)
                }
            }

            YarthornTheme(dark = dark) {
                // значки в строке состояния и панели навигации - под цвет темы; на плашке звонка всегда светлые
                val base = Tg.colors.base
                val lightBar = !dark && !(XmppClient.hasAccount && callBarVisible)
                SideEffect {
                    window.setBackgroundDrawable(ColorDrawable(base.toArgb()))
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = lightBar
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                Box(Modifier.fillMaxSize()) {
                    if (!XmppClient.hasAccount) {
                        LoginScreen()
                    } else {
                        // Android 13+: разрешение на уведомления спрашиваем после входа.
                        val askNotifications = rememberLauncherForActivityResult(
                            ActivityResultContracts.RequestPermission()
                        ) { }
                        LaunchedEffect(Unit) {
                            if (Build.VERSION.SDK_INT >= 33 &&
                                ContextCompat.checkSelfPermission(
                                    this@MainActivity, Manifest.permission.POST_NOTIFICATIONS,
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }

                        // Звонки поверх блокировки: на Android 14+ нужно отдельное разрешение - спрашиваем один раз
                        var askLockCalls by remember {
                            mutableStateOf(!Notifier.canShowCallsOnLockScreen(this@MainActivity) && !AppSettings.lockCallsAsked)
                        }
                        if (askLockCalls) {
                            AppDialog(
                                t("Звонки на экране блокировки"), { askLockCalls = false; AppSettings.markLockCallsAsked() },
                                t("Чтобы входящий звонок открывался на весь экран, даже когда телефон заблокирован, ") +
                                    t("разрешите приложению «Полноэкранные уведомления»."),
                                buttons = {
                                    WideButton(t("Разрешить")) {
                                        askLockCalls = false
                                        AppSettings.markLockCallsAsked()
                                        runCatching { startActivity(Notifier.lockScreenCallsSettingsIntent(this@MainActivity)) }
                                    }
                                    WideButton(t("Позже"), kind = Kind.PLAIN) { askLockCalls = false; AppSettings.markLockCallsAsked() }
                                },
                            )
                        }

                        val nav = rememberNavController()
                        LaunchedEffect(pendingChat) {
                            val id = pendingChat ?: return@LaunchedEffect
                            pendingChat = null
                            nav.navigate("chat/" + Uri.encode(id)) {
                                popUpTo("chats")
                                launchSingleTop = true
                            }
                        }
                        // Фон под цвет темы: во время перехода между экранами не просвечивает белое окно
                        val bg = Tg.colors.base
                        // Плашка «Идёт звонок» над всеми экранами
                        Column(Modifier.fillMaxSize().background(bg)) {
                        CallBar()
                        NavHost(
                            navController = nav,
                            startDestination = "chats",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                // строку состояния уже закрыла плашка - экранам отступ сверху не нужен
                                .then(if (callBarVisible) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier)
                                .background(bg),
                            enterTransition = { slideInHorizontally(tween(220)) { it / 4 } + fadeIn(tween(220)) },
                            exitTransition = { fadeOut(tween(120)) },
                            popEnterTransition = { fadeIn(tween(160)) },
                            popExitTransition = { slideOutHorizontally(tween(220)) { it / 4 } + fadeOut(tween(220)) },
                        ) {
                            composable("chats") {
                                HomeScreen(
                                    open = { route -> nav.navigate(route) { launchSingleTop = true } },
                                    onOpenChat = { id -> nav.navigate("chat/" + Uri.encode(id)) },
                                    onOpenMessage = { id, msg -> nav.navigate("chat/" + Uri.encode(id) + "?msg=" + msg) },
                                )
                            }
                            composable("about") { com.yarthorn.messenger.ui.settings.AboutScreen(onBack = { nav.safeBack() }) }
                            composable("newgroup") {
                                NewGroupScreen(
                                    onBack = { nav.safeBack() },
                                    onOpened = { id ->
                                        nav.navigate("chat/" + Uri.encode(id)) { popUpTo("chats") }
                                    },
                                )
                            }
                            composable("group/{id}") { entry ->
                                GroupProfileScreen(
                                    chatId = entry.arguments?.getString("id").orEmpty(),
                                    onBack = { nav.safeBack() },
                                    onLeft = { nav.popBackStack("chats", inclusive = false) },
                                    onOpenChat = { id -> nav.navigate("chat/" + Uri.encode(id)) },
                                    onOpenMedia = { nav.navigate("media/" + Uri.encode(entry.arguments?.getString("id").orEmpty())) { launchSingleTop = true } },
                                )
                            }
                            composable("archive") {
                                ArchiveScreen(
                                    onBack = { nav.safeBack() },
                                    onOpenChat = { id -> nav.navigate("chat/" + Uri.encode(id)) },
                                )
                            }
                            composable("requests") {
                                com.yarthorn.messenger.ui.contacts.RequestsScreen(
                                    onBack = { nav.safeBack() },
                                    onOpenChat = { id -> nav.navigate("chat/" + Uri.encode(id)) },
                                )
                            }
                            composable("blocked") { com.yarthorn.messenger.ui.contacts.BlockedScreen(onBack = { nav.safeBack() }) }
                            composable("notify") { NotifyScreen(onBack = { nav.safeBack() }) }
                            composable("security") {
                                SecurityScreen(onBack = { nav.safeBack() }, onSetPasscode = { nav.navigate("passcode") { launchSingleTop = true } }, onBlocked = { nav.navigate("blocked") { launchSingleTop = true } })
                            }
                            composable("appearance") { AppearanceScreen(onBack = { nav.safeBack() }) }
                            composable("backup") { com.yarthorn.messenger.ui.settings.BackupScreen(onBack = { nav.safeBack() }) }
                            composable("media/{id}") { entry ->
                                val id = entry.arguments?.getString("id").orEmpty()
                                ChatMediaScreen(
                                    chatId = id,
                                    onBack = { nav.safeBack() },
                                    onShowInChat = { msgId ->
                                        nav.navigate("chat/" + Uri.encode(id) + "?msg=" + msgId) {
                                            popUpTo("chats")
                                        }
                                    },
                                )
                            }
                            composable("profile") {
                                MyProfileScreen(onBack = { nav.safeBack() })
                            }
                            composable("contact/{id}") { entry ->
                                ContactProfileScreen(
                                    chatId = entry.arguments?.getString("id").orEmpty(),
                                    onBack = { nav.safeBack() },
                                    onGone = { nav.popBackStack("chats", inclusive = false) },
                                    onOpenMedia = { nav.navigate("media/" + Uri.encode(entry.arguments?.getString("id").orEmpty())) { launchSingleTop = true } },
                                )
                            }
                            composable("passcode") {
                                PasscodeSetupScreen(
                                    onDone = { nav.safeBack() },
                                    onBack = { nav.safeBack() },
                                )
                            }
                            composable(
                                "chat/{id}?msg={msg}",
                                arguments = listOf(
                                    navArgument("msg") {
                                        type = NavType.LongType
                                        defaultValue = -1L
                                    },
                                ),
                            ) { entry ->
                                ChatScreen(
                                    chatId = entry.arguments?.getString("id").orEmpty(),
                                    onBack = { nav.safeBack() },
                                    focusMessageId = entry.arguments?.getLong("msg")?.takeIf { it >= 0 },
                                    onOpenContact = {
                                        val id = entry.arguments?.getString("id").orEmpty()
                                        val route = if (XmppClient.isGroup(id)) "group/" else "contact/"
                                        nav.navigate(route + Uri.encode(id)) { launchSingleTop = true }
                                    },
                                    onOpenMedia = {
                                        val id = entry.arguments?.getString("id").orEmpty()
                                        nav.navigate("media/" + Uri.encode(id)) { launchSingleTop = true }
                                    },
                                )
                            }
                        }
                        }
                    }

                    // Экран блокировки - поверх всего.
                    if (XmppClient.hasAccount && AppLock.locked) {
                        LockScreen(activity = this@MainActivity)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(Notifier.EXTRA_CHAT)?.let { pendingChat = it }
    }

    override fun onStart() {
        super.onStart()
        AppLock.onForeground()
        XmppClient.appVisible = true
    }

    override fun onStop() {
        super.onStop()
        AppLock.onBackground()
        XmppClient.appVisible = false
    }
}
