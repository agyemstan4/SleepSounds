package com.example.sleepsounds

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.sleepsounds.ui.theme.SleepSoundsTheme

// ── Palette ────────────────────────────────────────────────────────────────────
private val BgDeep = Color(0xFF07080D)
private val BgCard = Color(0xFF0E1018)
private val BgCardAlt = Color(0xFF12151F)
private val AccentBlue = Color(0xFF4F8EFF)
private val AccentPurple = Color(0xFF9B6BFF)
private val AccentGlow = Color(0xFF6B4FFF)
private val TextPrimary = Color(0xFFE8EAF0)
private val TextSecondary = Color(0xFF6B7280)

class MainActivity : ComponentActivity() {

    // ── Service binding ───────────────────────────────────────────────────────
    private var soundService: SoundService? = null
    private var isBound = false

    private var currentSoundState = mutableStateOf("")
    private var timerRemainingState = mutableStateOf("")
    private var timerStatusState = mutableStateOf("")
    private var progressState = mutableStateOf(1f)
    private var activeTimerState = mutableStateOf<Int?>(null)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            android.util.Log.d("SoundDebug", "Service connected!")
            soundService = (binder as SoundService.SoundBinder).getService()
            isBound = true

            soundService?.onTimerTick = { time ->
                runOnUiThread {
                    timerRemainingState.value = time
                    progressState.value = calcProgress(time, activeTimerState.value ?: 1)
                }
            }
            soundService?.onTimerFinish = {
                runOnUiThread {
                    activeTimerState.value = null
                    timerStatusState.value = ""
                    timerRemainingState.value = ""
                    progressState.value = 1f
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName) {
            android.util.Log.d("SoundDebug", "Service disconnected!")
            isBound = false
            soundService = null
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestNotificationPermissionIfNeeded()

        android.util.Log.d(
            "SoundDebug",
            "onCreate: starting and binding service"
        )

        Intent(this, SoundService::class.java).also { intent ->
            startForegroundService(intent)
            bindService(
                intent,
                serviceConnection,
                Context.BIND_AUTO_CREATE
            )
        }

        setContent {
            SleepSoundsTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BgDeep)
                ) {
                    AnimatedGlowBackground()

                    SoundScreen(
                        currentSound = currentSoundState.value,
                        timerRemaining = timerRemainingState.value,
                        timerStatus = timerStatusState.value,
                        progress = progressState.value,
                        activeTimer = activeTimerState.value,
                        onSoundClick = { name, resId ->
                            playSound(name, resId)
                        },
                        onStopClick = {
                            stopSound()
                        },
                        onTimerClick = { mins ->
                            handleTimerClick(mins)
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isBound) {
            unbindService(serviceConnection)
            isBound = false
        }
    }

    // ── Actions ───────────────────────────────────────────────────────────────
    private fun playSound(name: String, resId: Int) {
        android.util.Log.d(
            "SoundDebug",
            "playSound called: $name, isBound: $isBound, service: $soundService"
        )
        currentSoundState.value = name
        soundService?.playSound(resId, name)
    }

    private fun stopSound() {
        currentSoundState.value = ""
        timerStatusState.value = ""
        timerRemainingState.value = ""
        progressState.value = 1f
        activeTimerState.value = null
        soundService?.stopSound()
    }

    private fun handleTimerClick(minutes: Int) {
        if (activeTimerState.value == minutes) {
            activeTimerState.value = null
            timerStatusState.value = ""
            timerRemainingState.value = ""
            progressState.value = 1f
        } else {
            activeTimerState.value = minutes
            timerStatusState.value = "${minutes}m timer"
        }
        soundService?.startSleepTimer(minutes)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

// ── Animated glow background ───────────────────────────────────────────────────
@Composable
fun AnimatedGlowBackground() {
    val transition = rememberInfiniteTransition(label = "glow")
    val shift by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Reverse),
        label = "shift"
    )
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .offset(x = (-40 + shift * 20).dp, y = (60 + shift * 30).dp)
                .size(260.dp)
                .clip(CircleShape)
                .background(AccentPurple.copy(alpha = 0.07f))
                .blur(80.dp)
        )
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .offset(x = (40 - shift * 20).dp, y = (-80 - shift * 20).dp)
                .size(300.dp)
                .clip(CircleShape)
                .background(AccentBlue.copy(alpha = 0.06f))
                .blur(100.dp)
        )
    }
}

// ── Main Screen ────────────────────────────────────────────────────────────────
@Composable
fun SoundScreen(
    currentSound: String,
    timerRemaining: String,
    timerStatus: String,
    progress: Float,
    activeTimer: Int?,
    onSoundClick: (String, Int) -> Unit,
    onStopClick: () -> Unit,
    onTimerClick: (Int) -> Unit
) {
    val sounds = listOf(
        Triple("Rain", Icons.Default.Nightlight, R.raw.rain),
        Triple("Ocean", Icons.Default.Waves, R.raw.ocean),
        Triple("Brown Noise", Icons.Default.SurroundSound, R.raw.brown_noise),
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Spacer(Modifier.height(56.dp))
            Text(
                "Sleep Sounds",
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                letterSpacing = 0.5.sp
            )
            Text(
                "Drift into a deeper rest",
                fontSize = 13.sp,
                color = TextSecondary,
                letterSpacing = 0.3.sp
            )
            Spacer(Modifier.height(32.dp))
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(BgCard)
                    .border(
                        1.dp,
                        Brush.linearGradient(
                            listOf(
                                AccentPurple.copy(alpha = 0.3f),
                                AccentBlue.copy(alpha = 0.15f)
                            )
                        ),
                        RoundedCornerShape(28.dp)
                    )
                    .padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                TimerRing(timerRemaining, progress, timerStatus, currentSound)
            }
            Spacer(Modifier.height(24.dp))
        }

        item {
            Row(Modifier.fillMaxWidth()) {
                Text(
                    "SOUNDS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary,
                    letterSpacing = 1.5.sp
                )
            }
            Spacer(Modifier.height(10.dp))
        }

        items(sounds) { (name, icon, resId) ->
            SoundCard(title = name, icon = icon, isActive = currentSound == name) {
                onSoundClick(name, resId)
            }
            Spacer(Modifier.height(10.dp))
        }

        item {
            StopCard { onStopClick() }
            Spacer(Modifier.height(28.dp))
        }

        item {
            Row(Modifier.fillMaxWidth()) {
                Text(
                    "SLEEP TIMER",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary,
                    letterSpacing = 1.5.sp
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        item {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(listOf(15, 30, 60)) { mins ->
                    TimerChip(label = "$mins min", isActive = activeTimer == mins) {
                        onTimerClick(
                            mins
                        )
                    }
                }
            }
            Spacer(Modifier.height(60.dp))
        }
    }
}

// ── Timer Ring ─────────────────────────────────────────────────────────────────
@Composable
fun TimerRing(time: String, progress: Float, status: String, currentSound: String) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(500),
        label = "progress"
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(150.dp)) {
            CircularProgressIndicator(
                progress = { 1f },
                modifier = Modifier.size(150.dp),
                color = Color.White.copy(alpha = 0.05f),
                strokeWidth = 5.dp
            )
            CircularProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.size(150.dp),
                color = AccentBlue,
                strokeWidth = 5.dp,
                trackColor = Color.Transparent
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = time.ifEmpty { "—" },
                    color = if (time.isEmpty()) TextSecondary else TextPrimary,
                    fontSize = if (time.isEmpty()) 26.sp else 28.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = 1.sp
                )
                if (currentSound.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        currentSound,
                        color = AccentBlue.copy(alpha = 0.8f),
                        fontSize = 11.sp,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = status.ifEmpty { "No timer set" },
            color = TextSecondary,
            fontSize = 12.sp,
            letterSpacing = 0.3.sp
        )
    }
}

// ── Sound Card ─────────────────────────────────────────────────────────────────
@Composable
fun SoundCard(title: String, icon: ImageVector, isActive: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (isActive) BgCardAlt else BgCard)
            .border(
                1.dp,
                if (isActive) AccentBlue.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.05f),
                RoundedCornerShape(20.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isActive) AccentBlue.copy(alpha = 0.15f) else Color.White.copy(
                            alpha = 0.04f
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (isActive) AccentBlue else TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Text(
                title,
                color = if (isActive) TextPrimary else TextSecondary,
                fontSize = 15.sp,
                fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal
            )
            if (isActive) {
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(AccentBlue)
                )
            }
        }
    }
}

// ── Stop Card ──────────────────────────────────────────────────────────────────
@Composable
fun StopCard(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF1A0A0A))
            .border(1.dp, Color(0xFFFF4444).copy(alpha = 0.2f), RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFFF4444).copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Stop,
                    contentDescription = null,
                    tint = Color(0xFFFF6666),
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Text("Stop", color = Color(0xFFFF6666), fontSize = 15.sp)
        }
    }
}

// ── Timer Chip ─────────────────────────────────────────────────────────────────
@Composable
fun TimerChip(label: String, isActive: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50.dp))
            .background(if (isActive) AccentGlow.copy(alpha = 0.2f) else BgCard)
            .border(
                1.dp,
                if (isActive) AccentGlow.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(50.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 22.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (isActive) AccentBlue else TextSecondary,
            fontSize = 13.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            letterSpacing = 0.3.sp
        )
    }
}

fun calcProgress(time: String, totalMin: Int): Float {
    if (time.isEmpty()) return 1f
    val parts = time.split(":")
    val secondsLeft = parts[0].toInt() * 60 + parts[1].toInt()
    return secondsLeft / (totalMin * 60f)
}