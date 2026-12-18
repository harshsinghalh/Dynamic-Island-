package com.akira.island.ui.setup

import android.os.Build

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akira.island.core.tr
import com.akira.island.core.trf
import com.akira.island.data.SettingsRepo
import com.akira.island.island.PreviewScene
import com.akira.island.ui.Group
import com.akira.island.ui.GroupItem
import com.akira.island.ui.LocalCompactSettings
import com.akira.island.ui.Perms
import com.akira.island.ui.Pos
import com.akira.island.ui.Tile
import com.akira.island.ui.Ui
import com.akira.island.ui.screens.SettingsPreview
import com.akira.island.ui.screens.rememberOnResume
import com.akira.island.ui.screens.restrictedHelp

private enum class SetupStep { ACCESS, STYLE, ACTIVITIES, READY }

internal data class SetupAccess(val accessibility: Boolean, val notifications: Boolean, val battery: Boolean) {
    val ready: Boolean get() = accessibility && notifications
}

@Composable
internal fun SetupScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    val (access, _) = rememberOnResume {
        SetupAccess(Perms.accessibility(context), Perms.notifications(context), Perms.batteryUnrestricted(context))
    }
    var disclosure by rememberSaveable { mutableStateOf(0) }
    if (disclosure != 0) {
        val overlay = disclosure == 1
        AlertDialog(
            onDismissRequest = { disclosure = 0 },
            title = { Text(if (overlay) tr("Спец. возможности", "Accessibility") else
                tr("Доступ к уведомлениям", "Notification access")) },
            text = {
                Text(if (overlay) tr(
                    "Остров использует эту службу для показа поверх приложений. Она может читать содержимое экрана, например таймеры и суммы оплаты. Для подсказок навигатора служба может делать снимки экрана. Доступ можно отозвать в настройках Android.",
                    "This service draws the island over other apps. It can read screen content such as timers and payment amounts, and take screenshots for navigation cues. You can revoke access in Android settings.")
                else tr(
                    "Остров может читать уведомления, включая текст личных сообщений, для показа событий, управления музыкой и ответов. Доступ можно отозвать в настройках Android.",
                    "The island can read notifications, including private message text, to show live events, control music and offer replies. You can revoke access in Android settings."))
            },
            confirmButton = {
                TextButton(onClick = {
                    disclosure = 0
                    if (overlay) Perms.openAccessibility(context) else Perms.openNotifications(context)
                }) { Text(tr("Открыть настройки", "Open settings")) }
            },
            dismissButton = {
                TextButton(onClick = { disclosure = 0 }) { Text(tr("Отмена", "Cancel")) }
            },
        )
    }
    SetupFlow(access,
        { if (access.accessibility) Perms.openAccessibility(context) else disclosure = 1 },
        { if (access.notifications) Perms.openNotifications(context) else disclosure = 2 },
        { Perms.openBattery(context) }, { Perms.openAppDetails(context) }, onFinish)
}

@Composable
internal fun SetupFlow(
    access: SetupAccess,
    openAccessibility: () -> Unit,
    openNotifications: () -> Unit,
    openBattery: () -> Unit,
    openAppDetails: () -> Unit,
    onFinish: () -> Unit,
) {
    val settings by SettingsRepo.state.collectAsState()
    var requestedStep by rememberSaveable { mutableStateOf(SetupStep.ACCESS) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var scene by rememberSaveable { mutableStateOf(PreviewScene.MUSIC) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(access.ready) { if (!access.ready) requestedStep = SetupStep.ACCESS }
    val step = if (access.ready) requestedStep else SetupStep.ACCESS
    val back = { requestedStep = SetupStep.entries[step.ordinal - 1] }
    BackHandler(enabled = step != SetupStep.ACCESS, onBack = back)
    if (showHelp && step == SetupStep.ACCESS) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text(tr("Ограниченные настройки", "Restricted settings")) },
            text = { Text(restrictedHelp()) },
            confirmButton = {
                TextButton(onClick = { showHelp = false; openAppDetails() }) {
                    Text(tr("Открыть настройки приложения", "Open app settings"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showHelp = false }) { Text(tr("Закрыть", "Close")) }
            },
        )
    }

    val palette = Ui
    val animate = com.akira.island.ui.LocalReactions.current
    Box(Modifier.fillMaxSize().background(palette.Bg)) {
        Column(
            Modifier.fillMaxHeight().fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 22.dp),
        ) {
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step != SetupStep.ACCESS) {
                    IconButton(onClick = back) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Назад", "Back"), tint = Ui.Text)
                    }
                }
                Text("Dynamic Island", modifier = Modifier.weight(1f), color = Ui.Text,
                    fontSize = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.6).sp)
                if (step != SetupStep.READY) Text(
                    trf("Шаг {0} из 3", "Step {0} of 3", step.ordinal + 1),
                    color = Ui.Sub, style = MaterialTheme.typography.labelMedium,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(3) { index ->
                    val tint by animateColorAsState(if (index <= step.ordinal) Ui.Primary else Ui.IconBg,
                        tween(240), label = "setup progress")
                    Box(Modifier.weight(1f).height(3.dp).background(tint, CircleShape))
                }
            }
            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val direction = if (!animate) 0 else if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (fadeIn(tween(220)) + slideInHorizontally(tween(240)) { direction * it / 10 }) togetherWith
                        (fadeOut(tween(130)) + slideOutHorizontally(tween(190)) { -direction * it / 12 })
                },
                label = "setup screen",
            ) { current ->
                CompositionLocalProvider(LocalCompactSettings provides true) {
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 22.dp, bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        when (current) {
                            SetupStep.ACCESS -> {
                                com.akira.island.ui.VoiceShowcase()
                                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(tr("Настройте остров", "Set up your island"), color = Ui.Text,
                                        fontSize = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.5).sp)
                                    Text(tr("Включите два разрешения, чтобы видеть события поверх приложений.",
                                        "Enable the first two permissions to see live updates over your apps."),
                                        color = Ui.Sub, style = MaterialTheme.typography.bodyMedium)
                                }
                                Group {
                                    PermissionRow(Pos.First, Icons.Rounded.AccessibilityNew,
                                        tr("Спец. возможности", "Accessibility"),
                                        tr("Показывает остров поверх приложений", "Shows the overlay and reads screen events"),
                                        access.accessibility, openAccessibility)
                                    PermissionRow(Pos.Middle, Icons.Rounded.Notifications,
                                        tr("Доступ к уведомлениям", "Notification access"),
                                        tr("Музыка, сообщения и поездки", "Music, messages and rides"),
                                        access.notifications, openNotifications)
                                    PermissionRow(Pos.Last, Icons.Rounded.BatterySaver,
                                        tr("Работа в фоне", "Background use"),
                                        tr("Необязательно · помогает, если система закрывает остров",
                                            "Optional · Keeps the island available"),
                                        access.battery, openBattery)
                                }
                                if (!access.ready && Build.VERSION.SDK_INT >= 33) TextButton(onClick = { showHelp = true }) {
                                    Text(tr("Не удаётся включить разрешение?", "Can't grant access?"), color = Ui.Primary)
                                }
                            }
                            SetupStep.STYLE -> {
                                SetupTitle(tr("Ваш остров", "Your island"),
                                    tr("Пример меняется вместе с оформлением.", "The preview updates as you customize the island."))
                                SettingsPreview(card = expanded, scene = scene, onScene = { scene = it },
                                    onExpand = { expanded = !expanded })
                                MaterialPicker(settings)
                                CapsuleSizeControls(settings)
                                SetupStyleDetails(settings)
                            }
                            SetupStep.ACTIVITIES -> {
                                SetupEmblem(Icons.Rounded.Widgets)
                                SetupTitle(tr("Ваши активности", "Your activities"),
                                    tr("Выберите, какие события показывать в острове.", "Choose what appears in your island."))
                                SetupActivities(settings)
                            }
                            SetupStep.READY -> {
                                Box(Modifier.padding(top = 48.dp)) { SetupEmblem(Icons.Rounded.Check) }
                                SetupTitle(tr("Остров готов!", "Your island is ready!"),
                                    tr("Включите музыку или дождитесь уведомления, чтобы увидеть остров в деле.",
                                        "Play music or wait for a notification to see the island in action."))
                            }
                        }
                    }
                }
            }
            Button(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp).heightIn(min = 54.dp)
                    .testTag("setup-next"),
                onClick = {
                    if (access.ready) {
                        if (step == SetupStep.READY) onFinish()
                        else requestedStep = SetupStep.entries[step.ordinal + 1]
                    }
                },
                enabled = access.ready,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Ui.Primary, contentColor = Ui.OnPrimary,
                    disabledContainerColor = Ui.IconBg, disabledContentColor = Ui.Sub),
            ) {
                Text(if (step == SetupStep.READY) tr("На главную", "Go to Home") else tr("Далее", "Next"),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SetupTitle(title: String, text: String) {
    Text(title, color = Ui.Text, fontSize = 30.sp, lineHeight = 34.sp,
        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Text(text, color = Ui.Sub, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
}

@Composable
private fun SetupEmblem(icon: ImageVector) {
    val palette = Ui
    val disc = palette.ValueBg
    Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(Brush.radialGradient(listOf(palette.Primary.copy(alpha = 0.28f), Color.Transparent)))
            drawCircle(disc, radius = size.minDimension * 0.37f)
        }
        Icon(icon, contentDescription = null, tint = palette.Primary, modifier = Modifier.size(38.dp))
    }
}

@Composable
private fun PermissionRow(
    position: Pos,
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    open: () -> Unit,
) {
    val status = if (granted) tr("Разрешено", "Granted") else tr("Открыть настройки", "Open settings")
    GroupItem(position, icon, title, subtitle, color = Ui.Primary, onClick = open) {
        Box(Modifier.size(32.dp).background(if (granted) Ui.Primary.copy(alpha = 0.16f) else Ui.IconBg,
            CircleShape).semantics { contentDescription = status }, contentAlignment = Alignment.Center) {
            if (granted) Icon(Icons.Rounded.Check, null, tint = Ui.Primary, modifier = Modifier.size(22.dp))
            else Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Ui.Sub, modifier = Modifier.size(24.dp))
        }
    }
}
