package com.myplayer.app.ui.myplayer

import com.myplayer.app.ui.theme.LiquidGlassBackdropLayer
import com.myplayer.app.ui.theme.liquidGlassIfActive







import android.content.Context



import androidx.compose.animation.*



import androidx.compose.animation.core.*



import androidx.compose.foundation.*



import androidx.activity.compose.BackHandler



import androidx.compose.foundation.gestures.detectDragGestures



import androidx.compose.foundation.gestures.detectHorizontalDragGestures



import androidx.compose.foundation.gestures.detectTapGestures



import androidx.compose.foundation.interaction.MutableInteractionSource



import androidx.compose.foundation.layout.*



import androidx.compose.foundation.lazy.*



import androidx.compose.foundation.lazy.grid.GridCells



import androidx.compose.foundation.lazy.grid.LazyVerticalGrid



import androidx.compose.foundation.lazy.grid.items



import androidx.compose.foundation.pager.HorizontalPager



import androidx.compose.foundation.pager.rememberPagerState



import androidx.compose.foundation.shape.CircleShape



import androidx.compose.foundation.shape.RoundedCornerShape



import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight



import androidx.compose.material.icons.automirrored.filled.ArrowBack



import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.MenuBook



import androidx.compose.material.icons.filled.*



import androidx.compose.material3.*



import androidx.compose.runtime.*



import androidx.compose.ui.Alignment



import androidx.compose.ui.Modifier



import androidx.compose.ui.draw.alpha



import androidx.compose.ui.draw.clip



import androidx.compose.ui.draw.rotate



import androidx.compose.ui.draw.scale



import androidx.compose.ui.draw.shadow



import androidx.compose.ui.geometry.CornerRadius



import androidx.compose.ui.geometry.Offset



import androidx.compose.ui.geometry.Size



import androidx.compose.ui.graphics.*



import androidx.compose.ui.graphics.drawscope.DrawScope



import androidx.compose.ui.graphics.drawscope.Stroke



import androidx.compose.ui.graphics.drawscope.rotate



import androidx.compose.ui.graphics.vector.ImageVector



import androidx.compose.ui.input.pointer.pointerInput



import androidx.compose.ui.layout.ContentScale



import androidx.compose.ui.layout.boundsInWindow



import androidx.compose.ui.layout.onGloballyPositioned



import androidx.compose.ui.platform.LocalView



import com.myplayer.app.myplayerfx.audio.MyPlayerAudioTap



import kotlinx.coroutines.flow.first



import androidx.compose.ui.platform.LocalContext



import androidx.compose.ui.text.font.FontFamily



import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight



import androidx.compose.ui.text.style.TextAlign



import androidx.compose.ui.text.style.TextOverflow



import androidx.compose.ui.unit.Dp



import androidx.compose.ui.unit.dp



import androidx.compose.ui.unit.sp



import androidx.compose.ui.window.Dialog



import androidx.compose.ui.window.DialogProperties



import com.myplayer.app.data.local.entity.SongEntity



import com.myplayer.app.data.recommendation.model.RecommendationSong



import com.myplayer.app.data.spotify.SpotifyIntegrationManager
import com.myplayer.app.data.youtube.YouTubeIntegrationManager



import com.myplayer.app.playback.AudioOutputRouterManager

import com.myplayer.app.playback.AudioQualityInfo

import com.myplayer.app.myplayerfx.EightDSettings
import com.myplayer.app.myplayerfx.LoudnessSettings
import com.myplayer.app.myplayerfx.PlaybackSettings
import com.myplayer.app.myplayerfx.ReverbSettings
import com.myplayer.app.myplayerfx.SpatialSettings
import com.myplayer.app.myplayerfx.VolumeSettings
import com.myplayer.app.ui.myplayer.audiolab.AudioLabPage
import com.myplayer.app.ui.myplayer.audiolab.FxCardStack
import com.myplayer.app.ui.myplayer.audiolab.FxPresetsSection
import com.myplayer.app.ui.myplayer.audiolab.LabChip
import com.myplayer.app.ui.myplayer.audiolab.LabChips
import com.myplayer.app.ui.myplayer.audiolab.LabCollapsible
import com.myplayer.app.ui.myplayer.audiolab.LabPanel
import com.myplayer.app.ui.myplayer.audiolab.LabSlider
import com.myplayer.app.ui.myplayer.audiolab.LabStage
import com.myplayer.app.ui.myplayer.audiolab.LabTitle
import com.myplayer.app.ui.myplayer.audiolab.SpeedPicture
import com.myplayer.app.ui.myplayer.audiolab.VolumeCurvePicture
import com.myplayer.app.ui.myplayer.audiolab.activeEffects
import com.myplayer.app.ui.myplayer.mixer.BusScreen
import com.myplayer.app.ui.myplayer.mixer.LiveprogEditorScreen
import com.myplayer.app.ui.myplayer.mixer.MixerCard
import com.myplayer.app.ui.myplayer.mixer.MixerScreen
import com.myplayer.app.ui.myplayer.stage.StageCard
import com.myplayer.app.ui.myplayer.stage.StageScreen



import com.myplayer.app.ui.common.AlbumArtImage



import androidx.hilt.navigation.compose.hiltViewModel



import androidx.lifecycle.compose.collectAsStateWithLifecycle



import androidx.media3.common.Player



import com.myplayer.app.ui.screens.nowplaying.CustomLyricsDialog



import com.myplayer.app.ui.screens.nowplaying.NowPlayingVisual



import com.myplayer.app.ui.screens.nowplaying.LyricsTab



import com.myplayer.app.ui.screens.nowplaying.LyricsUiState



import com.myplayer.app.ui.screens.nowplaying.LyricsViewModel



import com.myplayer.app.ui.screens.nowplaying.SleepTimerDialog



import com.myplayer.app.ui.screens.settings.SpotifyLoginDialog
import com.myplayer.app.ui.screens.settings.YouTubeLoginDialog



import com.myplayer.app.ui.theme.*



import kotlinx.coroutines.delay



import kotlinx.coroutines.launch



import java.text.SimpleDateFormat



import java.util.*



import kotlin.math.*



import kotlin.random.Random

private val ONBOARDING_ARTISTS = listOf(



    "Arijit Singh", "Karan Aujla", "Diljit Dosanjh", "Sidhu Moose Wala", "Atif Aslam",



    "Pritam", "Shreya Ghoshal", "Dhanda Nyoliwala", "Masoom Sharma", "AP Dhillon",



    "Seedhe Maut", "KR\$NA", "Yo Yo Honey Singh", "Badshah", "KK", "A.R. Rahman",



    "Vishal Mishra", "Anuv Jain", "The Weeknd", "Eminem", "Shubh", "Talha Anjum",



    "Nusrat Fateh Ali Khan", "Anirudh Ravichander", "Neha Kakkar", "Jubin Nautiyal",



    "Darshan Raval", "B Praak", "Armaan Malik", "Sonu Nigam", "Mohit Chauhan",



    "Kishore Kumar", "Lata Mangeshkar", "Mohammed Rafi", "Ed Sheeran", "Taylor Swift",



    "Drake", "Imagine Dragons", "BTS"



)







@Composable



fun MyPlayerOnboardingFlow(



    myplayerState: MyPlayerUiStateHolder,
    spotifyManager: SpotifyIntegrationManager? = null,
    youtubeManager: YouTubeIntegrationManager? = null,
    onComplete: (username: String, selectedArtists: Set<String>) -> Unit
) {
    var step by remember { mutableIntStateOf(0) } // 0..5 matching 00:04..00:39
    var showSpotifyLogin by remember { mutableStateOf(false) }
    var showYouTubeLogin by remember { mutableStateOf(false) }
    BackHandler(enabled = step in 1..5 && !showSpotifyLogin && !showYouTubeLogin) { step -= 1 }

    if (showSpotifyLogin && spotifyManager != null) {
        SpotifyLoginDialog(
            spotifyManager = spotifyManager,
            onDismiss = { showSpotifyLogin = false },
            onLoginSuccess = { step = 2 }
        )
    }

    if (showYouTubeLogin && youtubeManager != null) {
        YouTubeLoginDialog(
            youtubeManager = youtubeManager,
            onDismiss = { showYouTubeLogin = false },
            onLoginSuccess = { step = 2 }
        )
    }



    var nameInput by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf(com.myplayer.app.telemetry.MyPlayerTelemetry.getSavedUserEmail().orEmpty()) }



    var artistQuery by remember { mutableStateOf("") }



    var selectedArtists by remember { mutableStateOf(setOf<String>()) }







    val allArtists = remember(selectedArtists) {



        (ONBOARDING_ARTISTS + selectedArtists).distinct()



    }



    val filteredArtists = remember(artistQuery, allArtists) {



        val q = artistQuery.trim()



        if (q.isBlank()) allArtists



        else {



            val matches = allArtists.filter { it.contains(q, ignoreCase = true) }



            if (matches.none { it.equals(q, ignoreCase = true) }) listOf(q) + matches else matches



        }



    }







    Box(modifier = Modifier.fillMaxSize()) {
        if (ThemeState.isLiquidGlassTheme) {
            LiquidGlassBackdropLayer(modifier = Modifier.fillMaxSize())
        }
        Surface(



            modifier = Modifier.fillMaxSize(),



            color = MyPlayerBlack



        ) {



        AnimatedContent(



            targetState = step,



            transitionSpec = {



                (fadeIn(tween(260)) + slideInHorizontally { it / 4 })



                    .togetherWith(fadeOut(tween(200)) + slideOutHorizontally { -it / 4 })



            },



            label = "myplayerOnboardingStep"



        ) { currentStep ->



            when (currentStep) {



                // STEP 0 (00:04 - 00:06): "Welcome to MyPlayer!" + Vinyl Tonearm Animation



                0 -> {



                    val infiniteTransition = rememberInfiniteTransition(label = "vinylOnboarding")



                    val rotation by infiniteTransition.animateFloat(



                        initialValue = 0f,



                        targetValue = 360f,



                        animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing)),



                        label = "vinylSpin"



                    )



                    val armAngle by animateFloatAsState(



                        targetValue = 22f,



                        animationSpec = tween(1200, easing = FastOutSlowInEasing),



                        label = "toneArmSwing"



                    )







                    Box(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {



                        // Top-right giant vinyl + tonearm (exact match to 00:04 - 00:06)



                        Canvas(modifier = Modifier.fillMaxSize()) {



                            val cx = size.width * 0.92f



                            val cy = size.height * 0.30f



                            val radius = size.width * 0.62f







                            // Soft green glow behind vinyl



                            drawCircle(



                                brush = Brush.radialGradient(



                                    colors = listOf(MyPlayerAccentGreen.copy(alpha = 0.16f), Color.Transparent),



                                    center = Offset(cx * 0.6f, cy * 1.2f),



                                    radius = radius * 1.2f



                                ),



                                center = Offset(cx * 0.6f, cy * 1.2f),



                                radius = radius * 1.2f



                            )







                            rotate(rotation, pivot = Offset(cx, cy)) {



                                drawCircle(color = Color(0xFF1F1F22), radius = radius, center = Offset(cx, cy))



                                drawCircle(



                                    color = Color(0xFF2D2D32),



                                    radius = radius * 0.78f,



                                    center = Offset(cx, cy),



                                    style = Stroke(width = 3.dp.toPx())



                                )



                                drawCircle(



                                    color = Color(0xFF2D2D32),



                                    radius = radius * 0.56f,



                                    center = Offset(cx, cy),



                                    style = Stroke(width = 2.dp.toPx())



                                )



                                drawCircle(color = Color(0xFF121214), radius = radius * 0.24f, center = Offset(cx, cy))



                                drawCircle(color = Color(0xFF2B2B30), radius = radius * 0.08f, center = Offset(cx, cy))



                            }







                            // Tonearm swinging in from bottom-left toward vinyl



                            rotate(armAngle, pivot = Offset(size.width * 0.1f, size.height * 0.48f)) {



                                drawLine(



                                    color = Color(0xFF3E3E44),



                                    start = Offset(size.width * 0.05f, size.height * 0.50f),



                                    end = Offset(size.width * 0.58f, size.height * 0.33f),



                                    strokeWidth = 8.dp.toPx(),



                                    cap = StrokeCap.Round



                                )



                                drawRoundRect(



                                    color = Color(0xFF5A5A62),



                                    topLeft = Offset(size.width * 0.54f, size.height * 0.31f),



                                    size = Size(54.dp.toPx(), 24.dp.toPx()),



                                    cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())



                                )



                            }



                        }







                        Column(



                            modifier = Modifier



                                .align(Alignment.BottomStart)



                                .padding(horizontal = 24.dp, vertical = 28.dp)



                        ) {



                            Text(



                                text = "Welcome to\nMyPlayer!",



                                fontSize = 40.sp,



                                lineHeight = 44.sp,



                                fontWeight = FontWeight.ExtraBold,



                                color = MyPlayerTextPrimary



                            )



                            Spacer(Modifier.height(10.dp))



                            Text(



                                text = "A way to listen and own your\nmusic, differently.",



                                fontSize = 16.sp,



                                color = MyPlayerTextSecondary



                            )



                            Spacer(Modifier.height(44.dp))



                            MyPlayerPrimaryPillButton(



                                text = "Next",



                                onClick = { step = 1 }



                            )



                        }



                    }



                }







                // STEP 1 (00:07 - 00:09): "Importing music"



                1 -> {



                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState())
                        ) {



                            Spacer(Modifier.height(24.dp))



                            Box(



                                modifier = Modifier



                                    .size(48.dp)



                                    .clip(CircleShape)



                                    .background(MyPlayerSurfaceHigh),



                                contentAlignment = Alignment.Center



                            ) {



                                Icon(Icons.Default.Download, contentDescription = null, tint = MyPlayerTextPrimary)



                            }



                            Spacer(Modifier.height(20.dp))



                            Text(



                                text = "Importing music",



                                fontSize = 32.sp,



                                fontWeight = FontWeight.ExtraBold,



                                color = MyPlayerTextPrimary



                            )



                            Spacer(Modifier.height(12.dp))



                            Text(



                                text = "Do you want to import music from other platforms like Spotify, Apple Music, Tidal or SoundCloud, or sync your data with YouTube Music?",



                                fontSize = 15.sp,



                                lineHeight = 22.sp,



                                color = MyPlayerTextSecondary



                            )



                        }







                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            MyPlayerPrimaryPillButton(
                                text = "Connect YouTube Music",
                                onClick = {
                                    if (youtubeManager != null) showYouTubeLogin = true else step = 2
                                }
                            )
                            MyPlayerPrimaryPillButton(
                                text = "Connect Spotify",
                                onClick = {
                                    if (spotifyManager != null) showSpotifyLogin = true else step = 2
                                }
                            )
                            MyPlayerSecondaryPillButton(
                                text = "Skip",
                                onClick = { step = 2 }
                            )
                        }



                    }



                }







                // STEP 2 (00:10 - 00:15): "Let's create your profile!" + Live ID Card



                2 -> {



                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState())
                        ) {



                            Spacer(Modifier.height(16.dp))



                            Box(



                                modifier = Modifier



                                    .size(48.dp)



                                    .clip(CircleShape)



                                    .background(MyPlayerSurfaceHigh),



                                contentAlignment = Alignment.Center



                            ) {



                                Icon(Icons.Default.PersonOutline, contentDescription = null, tint = MyPlayerTextPrimary)



                            }



                            Spacer(Modifier.height(18.dp))



                            Text(



                                text = "Let's create your\nprofile!",



                                fontSize = 32.sp,



                                lineHeight = 38.sp,



                                fontWeight = FontWeight.ExtraBold,



                                color = MyPlayerTextPrimary



                            )



                            Spacer(Modifier.height(22.dp))



                            Text("what's your username?", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MyPlayerTextPrimary)



                            Spacer(Modifier.height(10.dp))



                            OutlinedTextField(



                                value = nameInput,



                                onValueChange = { nameInput = it },



                                singleLine = true,



                                placeholder = { Text("your name", color = MyPlayerTextSecondary) },



                                shape = themeShape(18.dp),



                                modifier = Modifier.fillMaxWidth(),



                                colors = OutlinedTextFieldDefaults.colors(



                                    focusedContainerColor = MyPlayerSurface,



                                    unfocusedContainerColor = MyPlayerSurface,



                                    focusedBorderColor = MyPlayerCardBorder,



                                    unfocusedBorderColor = Color.Transparent,



                                    focusedTextColor = MyPlayerTextPrimary,



                                    unfocusedTextColor = MyPlayerTextPrimary,



                                    cursorColor = MyPlayerTextPrimary



                                )



                            )



                            Spacer(Modifier.height(14.dp))

                            val isEmailValid = com.myplayer.app.telemetry.MyPlayerTelemetry.isValidEmail(emailInput)

                            Text(
                                "your email (required)",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MyPlayerTextPrimary
                            )

                            Spacer(Modifier.height(8.dp))

                            OutlinedTextField(
                                value = emailInput,
                                onValueChange = { emailInput = it },
                                singleLine = true,
                                isError = emailInput.isNotBlank() && !isEmailValid,
                                placeholder = { Text("you@example.com", color = MyPlayerTextSecondary) },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (nameInput.isNotBlank() && isEmailValid) {
                                            com.myplayer.app.telemetry.MyPlayerTelemetry.registerUser(
                                                name = nameInput,
                                                email = emailInput
                                            )
                                            step = 3
                                        }
                                    }
                                ),
                                shape = themeShape(18.dp),
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MyPlayerSurface,
                                    unfocusedContainerColor = MyPlayerSurface,
                                    focusedBorderColor = MyPlayerCardBorder,
                                    unfocusedBorderColor = Color.Transparent,
                                    errorBorderColor = Color(0xFFFF5B5B),
                                    focusedTextColor = MyPlayerTextPrimary,
                                    unfocusedTextColor = MyPlayerTextPrimary,
                                    cursorColor = MyPlayerTextPrimary
                                )
                            )

                            if (emailInput.isNotBlank() && !isEmailValid) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Please enter a valid email address",
                                    fontSize = 12.sp,
                                    color = Color(0xFFFF6B6B)
                                )
                            } else if (emailInput.isBlank() && nameInput.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Enter your email address to enable Next",
                                    fontSize = 12.sp,
                                    color = MyPlayerTextSecondary
                                )
                            }

                            Spacer(Modifier.height(16.dp))



                            Text("Set a profile picture here!", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MyPlayerTextPrimary)



                            Spacer(Modifier.height(12.dp))



                            MyPlayerProfileIdCard(



                                username = nameInput,



                                profileId = myplayerState.profileId,



                                joinedDate = myplayerState.joinedDate,



                                metallicLight = !ThemeState.isDarkMode



                            )



                        }







                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Spacer(Modifier.height(12.dp))



                            Text(



                                text = "Email is used only for bug support & feedback — never spam!",



                                fontSize = 12.sp,



                                color = MyPlayerTextSecondary



                            )



                            Spacer(Modifier.height(12.dp))

                            val canContinueProfile = nameInput.isNotBlank() &&
                                com.myplayer.app.telemetry.MyPlayerTelemetry.isValidEmail(emailInput)

                            MyPlayerPrimaryPillButton(



                                text = "Next",

                                enabled = canContinueProfile,

                                onClick = {
                                    if (canContinueProfile) {
                                        com.myplayer.app.telemetry.MyPlayerTelemetry.registerUser(
                                            name = nameInput,
                                            email = emailInput
                                        )
                                        step = 3
                                    }
                                }



                            )



                        }



                    }



                }







                // STEP 3 (00:16 - 00:18): Confetti + Tilted Metallic ID Card ("Hello! Welcome to MyPlayer!")



                3 -> {



                    LaunchedEffect(Unit) {



                        delay(2200)



                        step = 4



                    }



                    MyPlayerConfettiCardScreen(



                        username = nameInput,



                        profileId = myplayerState.profileId,



                        joinedDate = myplayerState.joinedDate,



                        bottomTitle = "Hello!",



                        bottomSubtitle = "welcome to MyPlayer!",



                        onTapContinue = { step = 4 }



                    )



                }







                // STEP 4 (00:19 - 00:33): "Let's build your home" (Pick 3+ Artists with Search)



                4 -> {



                    val remaining = (3 - selectedArtists.size).coerceAtLeast(0)



                    val buttonLabel = when {



                        remaining >= 2 -> "you need to pick $remaining artists"



                        remaining == 1 -> "one more artist to pick"



                        else -> "next"



                    }







                    Column(



                        modifier = Modifier



                            .fillMaxSize()



                            .statusBarsPadding()



                            .navigationBarsPadding()



                            .padding(24.dp)



                    ) {



                        Box(



                            modifier = Modifier



                                .size(48.dp)



                                .clip(CircleShape)



                                .background(MyPlayerSurfaceHigh),



                            contentAlignment = Alignment.Center



                        ) {



                            Icon(Icons.Default.Home, contentDescription = null, tint = MyPlayerTextPrimary)



                        }



                        Spacer(Modifier.height(16.dp))



                        Text(



                            text = "Let's build your home",



                            fontSize = 30.sp,



                            fontWeight = FontWeight.ExtraBold,



                            color = MyPlayerTextPrimary



                        )



                        Spacer(Modifier.height(4.dp))



                        Text(



                            text = "Select any artist you really like",



                            fontSize = 15.sp,



                            color = MyPlayerTextSecondary



                        )



                        Spacer(Modifier.height(16.dp))







                        OutlinedTextField(



                            value = artistQuery,



                            onValueChange = { artistQuery = it },



                            singleLine = true,



                            placeholder = { Text("Search artists", color = MyPlayerTextSecondary) },



                            shape = themeShape(24.dp),



                            modifier = Modifier.fillMaxWidth(),



                            colors = OutlinedTextFieldDefaults.colors(



                                focusedContainerColor = MyPlayerSurface,



                                unfocusedContainerColor = MyPlayerSurface,



                                focusedBorderColor = MyPlayerCardBorder,



                                unfocusedBorderColor = Color.Transparent,



                                focusedTextColor = MyPlayerTextPrimary,



                                unfocusedTextColor = MyPlayerTextPrimary,



                                cursorColor = MyPlayerTextPrimary



                            )



                        )







                        Spacer(Modifier.height(18.dp))







                        // 3-Column Circular Artist Grid (exact match to 00:21 - 00:33)



                        LazyVerticalGrid(



                            columns = GridCells.Fixed(3),



                            modifier = Modifier.weight(1f),



                            verticalArrangement = Arrangement.spacedBy(18.dp),



                            horizontalArrangement = Arrangement.spacedBy(12.dp)



                        ) {



                            items(filteredArtists, key = { it }) { artist ->



                                val isPicked = artist in selectedArtists



                                val isDark = ThemeState.isDarkMode



                                Column(



                                    horizontalAlignment = Alignment.CenterHorizontally,



                                    modifier = Modifier.clickable {



                                        selectedArtists = if (isPicked) selectedArtists - artist else selectedArtists + artist



                                    }



                                ) {



                                    Box(



                                        modifier = Modifier



                                            .size(92.dp)



                                            .clip(CircleShape)



                                            .background(



                                                if (isDark) {



                                                    Brush.linearGradient(



                                                        listOf(



                                                            Color(0xFF283048),



                                                            Color(0xFF181B24)



                                                        )



                                                    )



                                                } else {



                                                    Brush.linearGradient(



                                                        listOf(



                                                            Color(0xFFE6E9F0),



                                                            Color(0xFFCFD5E1)



                                                        )



                                                    )



                                                }



                                            )



                                            .border(



                                                width = if (isPicked) 2.5.dp else 1.dp,



                                                color = if (isPicked) (if (isDark) Color.White else MyPlayerAccentGreen) else MyPlayerCardBorder,



                                                shape = CircleShape



                                            ),



                                        contentAlignment = Alignment.Center



                                    ) {



                                        Text(



                                            text = artist.split(" ").take(2).joinToString("") { it.take(1) },



                                            fontSize = 24.sp,



                                            fontWeight = FontWeight.Bold,



                                            color = if (isDark) Color.White.copy(alpha = 0.65f) else Color(0xFF2D313A).copy(alpha = 0.85f)



                                        )



                                        if (isPicked) {



                                            Box(



                                                modifier = Modifier



                                                    .fillMaxSize()



                                                    .background(if (isDark) Color.Black.copy(alpha = 0.48f) else Color(0xFF181B24).copy(alpha = 0.35f)),



                                                contentAlignment = Alignment.Center



                                            ) {



                                                Icon(



                                                    imageVector = Icons.Default.Check,



                                                    contentDescription = "Selected",



                                                    tint = Color.White,



                                                    modifier = Modifier.size(32.dp)



                                                )



                                            }



                                        }



                                    }



                                    Spacer(Modifier.height(8.dp))



                                    Text(



                                        text = artist,



                                        fontSize = 12.sp,



                                        fontWeight = if (isPicked) FontWeight.Bold else FontWeight.SemiBold,



                                        color = if (isPicked && !isDark) MyPlayerAccentGreen else MyPlayerTextPrimary,



                                        maxLines = 1,



                                        overflow = TextOverflow.Ellipsis,



                                        textAlign = TextAlign.Center



                                    )



                                }



                            }



                        }







                        Spacer(Modifier.height(12.dp))



                        MyPlayerPrimaryPillButton(



                            text = buttonLabel,



                            enabled = remaining == 0,



                            onClick = { step = 5 }



                        )



                    }



                }







                // STEP 5 (00:34 - 00:39): "Last one" (Auto Crossfade + AI Artist Filter) -> Finish!



                5 -> {



                    var showFinalCard by remember { mutableStateOf(false) }







                    if (showFinalCard) {



                        LaunchedEffect(Unit) {



                            delay(1600)



                            step = 6



                        }



                        MyPlayerConfettiCardScreen(



                            username = nameInput,



                            profileId = myplayerState.profileId,



                            joinedDate = myplayerState.joinedDate,



                            bottomTitle = "You're good to go",



                            bottomSubtitle = "Starting quick interactive feature tour...",



                            showTopCheck = true,



                            onTapContinue = {



                                step = 6



                            }



                        )



                    } else {



                        Column(



                            modifier = Modifier



                                .fillMaxSize()



                                .statusBarsPadding()



                                .navigationBarsPadding()



                                .padding(24.dp),



                            verticalArrangement = Arrangement.SpaceBetween



                        ) {



                            Column {



                                Spacer(Modifier.height(16.dp))



                                Box(



                                    modifier = Modifier



                                        .size(48.dp)



                                        .clip(CircleShape)



                                        .background(MyPlayerSurfaceHigh),



                                    contentAlignment = Alignment.Center



                                ) {



                                    Icon(Icons.Default.Tune, contentDescription = null, tint = MyPlayerTextPrimary)



                                }



                                Spacer(Modifier.height(16.dp))



                                Text(



                                    text = "Last one",



                                    fontSize = 32.sp,



                                    fontWeight = FontWeight.ExtraBold,



                                    color = MyPlayerTextPrimary



                                )



                                Spacer(Modifier.height(4.dp))



                                Text(



                                    text = "Disable anything that you don't like",



                                    fontSize = 15.sp,



                                    color = MyPlayerTextSecondary



                                )



                                Spacer(Modifier.height(22.dp))







                                // Auto Crossfade Card with Dual Waveform Graphic (00:35)



                                Surface(



                                    shape = themeShape(24.dp),



                                    color = MyPlayerSurface,



                                    border = BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                                    modifier = Modifier.fillMaxWidth()



                                ) {



                                    Column(modifier = Modifier.padding(16.dp)) {



                                        CrossfadeWaveformGraphic(



                                            labelLeft = "i miss you",



                                            labelRight = "aiii ai"



                                        )



                                        Spacer(Modifier.height(14.dp))



                                        Row(



                                            verticalAlignment = Alignment.CenterVertically,



                                            horizontalArrangement = Arrangement.SpaceBetween,



                                            modifier = Modifier.fillMaxWidth()



                                        ) {



                                            Column(modifier = Modifier.weight(1f)) {



                                                Text("Auto Crossfade", fontWeight = FontWeight.Bold, color = MyPlayerTextPrimary)



                                                Text(



                                                    "Automatically crossfades, analysing the pitch, tempo and more to pick the perfect moment",



                                                    fontSize = 12.sp,



                                                    color = MyPlayerTextSecondary



                                                )



                                            }



                                            Switch(



                                                checked = myplayerState.autoCrossfade,



                                                onCheckedChange = { myplayerState.autoCrossfade = it }



                                            )



                                        }



                                    }



                                }







                                Spacer(Modifier.height(14.dp))







                                // AI Artist Filter Card (00:35)



                                var aiArtistFilter by remember { mutableStateOf(true) }



                                Surface(



                                    shape = themeShape(24.dp),



                                    color = MyPlayerSurface,



                                    border = BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                                    modifier = Modifier.fillMaxWidth()



                                ) {



                                    Row(



                                        modifier = Modifier.padding(18.dp),



                                        verticalAlignment = Alignment.CenterVertically,



                                        horizontalArrangement = Arrangement.SpaceBetween



                                    ) {



                                        Column(modifier = Modifier.weight(1f)) {



                                            Text("AI Artist filter", fontWeight = FontWeight.Bold, color = MyPlayerTextPrimary)



                                            Text(



                                                "Turning this off may give you AI slop recommendations",



                                                fontSize = 12.sp,



                                                color = MyPlayerTextSecondary



                                            )



                                        }



                                        Switch(



                                            checked = aiArtistFilter,



                                            onCheckedChange = { aiArtistFilter = it }



                                        )



                                    }



                                }



                            }







                            MyPlayerPrimaryPillButton(



                                text = "next",



                                onClick = { showFinalCard = true }



                            )



                        }



                    }



                }







                // STEP 6: INTERACTIVE CLICK-THROUGH SETTINGS & FEATURES TOUR



                6 -> {



                    MyPlayerInteractiveFeatureTour(



                        myplayerState = myplayerState,



                        onFinishTour = {



                            myplayerState.completeFeatureTour()

                            com.myplayer.app.telemetry.MyPlayerTelemetry.registerUser(
                                name = nameInput,
                                email = emailInput
                            )

                            myplayerState.completeOnboarding(nameInput, selectedArtists)



                            onComplete(nameInput, selectedArtists)



                        }



                    )



                }



            }



        }



    }



}
}











// =============================================================================



// INTERACTIVE CLICK-THROUGH SETTINGS & FEATURES TOUR (7 steps)



// Appearance -> Customize Player -> 6 Styles -> Audio Lab -> EQ -> FX -> Crossfade



// =============================================================================



@Composable



fun MyPlayerInteractiveFeatureTour(



    myplayerState: MyPlayerUiStateHolder,



    onApplyEqToEngine: (enabled: Boolean, gains10: List<Float>, preampDb: Float) -> Unit = { _, _, _ -> },



    onFinishTour: () -> Unit



) {



    // 0 = Tap "Appearance" in Settings Hub



    // 1 = Tap "Customize player" inside Appearance



    // 2 = Explore 6 Player Styles in MyPlayerPlayerStylesPickerScreen -> Tap "Next: Audio Lab"



    // 3 = Tap "Audio Lab" in Settings Hub



    // 4 = Tap "Equalizer" inside Audio Lab -> Explore 10-Band EQ & AutoEQ -> Tap "Next: Audio FX"



    // 5 = Tap "Audio Effect (FX)" inside Audio Lab -> Explore Spatial Audio, Reverb, Loudness, Dolby Atmos -> Tap "Next"



    // 6 = Final Step: Playback, Auto Crossfade & Finish Tour!



    var tourStep by remember { mutableIntStateOf(0) }



    var eqOpenedInStep4 by remember { mutableStateOf(false) }



    var fxOpenedInStep5 by remember { mutableStateOf(false) }







    val stepTitles = listOf(



        "Step 1/7 • Open Appearance Settings",



        "Step 2/7 • Open Customize Player",



        "Step 3/7 • 6 Custom Now Playing Screens",



        "Step 4/7 • Open Audio Lab",



        "Step 5/7 • 10-Band Equalizer & AutoEQ",



        "Step 6/7 • Real-Time Audio FX & Spatial Audio",



        "Step 7/7 • User Manual, Crossfade & Ready to Play!"



    )







    val stepInstructions = listOf(



        "Neeche highlighted 'Appearance' card pe click karo! Yahan se tum player ke visual effects aur styles control kar sakte ho.",



        "Yahan Lyrics Shader glow, High Quality Bloom aur Glass Blur milte hain. Ab highlighted 'Customize player' card pe click karo!",



        "Swipe karke apna favorite Now Playing style chuno — Radial (MyPlayer 3D Tilt + Neon Dial), Turntable Vinyl, Poster, Timeline ya Lyrics Stage!",



        "Ab Settings me highlighted 'Audio Lab' card pe click karo! Yahan MyPlayer ka pro sound engine aur DSP effects hain.",



        if (!eqOpenedInStep4) "Highlighted 'Equalizer' card pe click karke 10-Band Rainbow EQ aur AutoEQ open karo!"



        else "Graph nodes drag karo, 10 Bands pe finger sweep karo, ya AutoEQ me apne headphones (AirPods, Sony, Sennheiser) select karo!",



        if (!fxOpenedInStep5) "Ab highlighted 'Audio Effect (FX)' card pe click karo jisme live 60fps animations ke saath Spatial Audio aur Reverb hai!"



        else "Try karke dekho: Studio Reverb (Hall/Cathedral), Loudness Booster, Spatial Audio (Crossfeed/Speakers), 3D Dolby Atmos aur Slowed + Reverb!",



        "Badhiya! Tumne MyPlayer ke pro features dekh liye. Neeche User Manual card pe tap karke gestures (slide to skip) aur feature paths padh sakte ho!"



    )







    Column(



        modifier = Modifier



            .fillMaxSize()



            .background(MyPlayerBlack)



            .statusBarsPadding()



            .navigationBarsPadding()



    ) {



        // ── TOP INTERACTIVE TOUR COACHMARK BANNER ─────────────────────────────



        MyPlayerTourCoachmarkHeader(



            stepIndex = tourStep,



            totalSteps = 7,



            title = stepTitles[tourStep],



            instruction = stepInstructions[tourStep],



            showNextButton = when (tourStep) {



                2 -> true



                4 -> eqOpenedInStep4



                5 -> fxOpenedInStep5



                6 -> true



                else -> false



            },



            nextButtonLabel = when (tourStep) {



                2 -> "Next: Audio Lab →"



                4 -> "Next: Audio FX →"



                5 -> "Next: Final Step →"



                6 -> "Finish Tour & Start Listening 🎵"



                else -> "Next →"



            },



            onNextClick = {



                when (tourStep) {



                    2 -> tourStep = 3



                    4 -> tourStep = 5



                    5 -> tourStep = 6



                    6 -> {



                        myplayerState.completeFeatureTour()



                        onFinishTour()



                    }



                }



            },



            onSkipClick = {



                myplayerState.completeFeatureTour()



                onFinishTour()



            }



        )







        // ── INTERACTIVE TARGET SCREEN AREA ────────────────────────────────────



        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {



            when (tourStep) {



                // STEP 0: Settings Hub with Pulsing Spotlight on "Appearance"



                0 -> {



                    MyPlayerTourSettingsRootPreview(



                        highlightedRoute = "appearance",



                        highlightBadgeText = "👆 TAP TO OPEN APPEARANCE",



                        onHighlightedCardClick = { tourStep = 1 }



                    )



                }







                // STEP 1: Appearance Screen with Pulsing Spotlight on "Customize player"



                1 -> {



                    Column(



                        modifier = Modifier



                            .fillMaxSize()



                            .verticalScroll(rememberScrollState())



                            .padding(horizontal = 20.dp, vertical = 12.dp),



                        verticalArrangement = Arrangement.spacedBy(14.dp)



                    ) {



                        Text("Appearance", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = MyPlayerTextPrimary)



                        Text("Player appearance", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MyPlayerTextSecondary)







                        // Highlighted "Customize player" card that user clicks to open Step 2!



                        MyPlayerTourSpotlightBox(



                            badgeText = "👆 TAP TO OPEN PLAYER STYLES",



                            onClick = { tourStep = 2 }



                        ) {



                            Surface(



                                shape = themeShape(22.dp),



                                color = MyPlayerSurfaceHigh,



                                modifier = Modifier.fillMaxWidth()



                            ) {



                                Row(



                                    modifier = Modifier.padding(18.dp),



                                    verticalAlignment = Alignment.CenterVertically



                                ) {



                                    Icon(Icons.Default.Album, null, tint = MyPlayerAccentGreen, modifier = Modifier.size(28.dp))



                                    Spacer(Modifier.width(14.dp))



                                    Column(modifier = Modifier.weight(1f)) {



                                        Text("Customize player", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = MyPlayerTextPrimary)



                                        Text(



                                            "Active: ${myplayerState.playerStyle.title} • Tap to preview all 6 styles",



                                            fontSize = 12.sp,



                                            color = MyPlayerAccentGreen



                                        )



                                    }



                                    Icon(Icons.Default.TouchApp, null, tint = MyPlayerTextPrimary)



                                }



                            }



                        }







                        // Live interactive Appearance Switches so user sees what else is in Appearance



                        Surface(



                            shape = themeShape(24.dp),



                            color = MyPlayerSurface,



                            border = BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                            modifier = Modifier.fillMaxWidth()



                        ) {



                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {



                                MyPlayerSwitchRow(



                                    title = "Lyrics Shader",



                                    subtitle = "Glow on sung lyrics",



                                    checked = myplayerState.lyricsShader,



                                    onCheckedChange = { myplayerState.lyricsShader = it }



                                )



                                MyPlayerSwitchRow(



                                    title = "High quality bloom",



                                    subtitle = "Extra soft bloom pass on lyrics",



                                    checked = myplayerState.highQualityBloom,



                                    onCheckedChange = { myplayerState.highQualityBloom = it }



                                )



                                MyPlayerSwitchRow(



                                    title = "Audio format badge",



                                    subtitle = "Shows lossless/kbps format badge beside song title",



                                    checked = myplayerState.audioFormatBadge,



                                    onCheckedChange = { myplayerState.audioFormatBadge = it }



                                )



                                MyPlayerSwitchRow(



                                    title = "Blur & Progressive Blur",



                                    subtitle = "Glass blur across player and navigation",



                                    checked = myplayerState.glassBlur,



                                    onCheckedChange = { myplayerState.glassBlur = it }



                                )



                            }



                        }



                    }



                }







                // STEP 2: Full Live 6-Style Player Picker (Radial MyPlayer, Turntable, Poster, Timeline, Lyrics Stage, Default)



                2 -> {



                    MyPlayerPlayerStylesPickerScreen(



                        myplayerState = myplayerState,



                        onBack = { tourStep = 3 }



                    )



                }







                // STEP 3: Settings Hub with Pulsing Spotlight on "Audio Lab"



                3 -> {



                    MyPlayerTourSettingsRootPreview(



                        highlightedRoute = "audio_lab",



                        highlightBadgeText = "👆 TAP TO OPEN AUDIO LAB",



                        onHighlightedCardClick = { tourStep = 4 }



                    )



                }







                // STEP 4: Audio Lab -> User clicks "Equalizer" -> Opens Live 10-Band Equalizer & AutoEQ!



                4 -> {



                    if (!eqOpenedInStep4) {



                        Column(



                            modifier = Modifier



                                .fillMaxSize()



                                .padding(horizontal = 20.dp, vertical = 14.dp),



                            verticalArrangement = Arrangement.spacedBy(16.dp)



                        ) {



                            Text("Audio Lab", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = MyPlayerTextPrimary)







                            MyPlayerTourSpotlightBox(



                                badgeText = "👆 TAP TO OPEN 10-BAND EQUALIZER",



                                onClick = { eqOpenedInStep4 = true }



                            ) {



                                Surface(



                                    shape = themeShape(26.dp),



                                    color = MyPlayerSurfaceHigh,



                                    modifier = Modifier



                                        .fillMaxWidth()



                                        .height(122.dp)



                                ) {



                                    Box(modifier = Modifier.padding(20.dp).fillMaxSize()) {



                                        Text(



                                            text = "● 10-BAND GRAPH • SWEEP SLIDERS • AUTOEQ",



                                            fontSize = 11.sp,



                                            fontWeight = FontWeight.Bold,



                                            color = MyPlayerAccentGreen,



                                            modifier = Modifier.align(Alignment.TopStart)



                                        )



                                        Text(



                                            text = "Equalizer",



                                            fontSize = 26.sp,



                                            fontWeight = FontWeight.ExtraBold,



                                            color = MyPlayerTextPrimary,



                                            modifier = Modifier.align(Alignment.BottomStart)



                                        )



                                        Icon(



                                            imageVector = Icons.Default.Tune,



                                            contentDescription = null,



                                            tint = MyPlayerTextPrimary.copy(alpha = 0.22f),



                                            modifier = Modifier.size(84.dp).align(Alignment.CenterEnd).rotate(-14f)



                                        )



                                    }



                                }



                            }







                            Surface(



                                shape = themeShape(26.dp),



                                color = MyPlayerSurface.copy(alpha = 0.5f),



                                border = BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                                modifier = Modifier



                                    .fillMaxWidth()



                                    .height(110.dp)



                                    .alpha(0.55f)



                            ) {



                                Box(modifier = Modifier.padding(20.dp).fillMaxSize()) {



                                    Text("UP NEXT IN STEP 6", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MyPlayerTextSecondary)



                                    Text(



                                        text = "Audio Effect (FX)",



                                        fontSize = 24.sp,



                                        fontWeight = FontWeight.ExtraBold,



                                        color = MyPlayerTextPrimary,



                                        modifier = Modifier.align(Alignment.BottomStart)



                                    )



                                }



                            }



                        }



                    } else {



                        MyPlayerEqualizerScreen(



                            myplayerState = myplayerState,



                            onApplyGainsToEngine = onApplyEqToEngine,



                            onBack = { tourStep = 5 }



                        )



                    }



                }







                // STEP 5: Audio Lab -> User clicks "Audio Effect (FX)" -> Opens Full 60fps MyPlayerAudioFxScreen!



                5 -> {



                    if (!fxOpenedInStep5) {



                        Column(



                            modifier = Modifier



                                .fillMaxSize()



                                .padding(horizontal = 20.dp, vertical = 14.dp),



                            verticalArrangement = Arrangement.spacedBy(16.dp)



                        ) {



                            Text("Audio Lab", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = MyPlayerTextPrimary)







                            Surface(



                                shape = themeShape(26.dp),



                                color = MyPlayerSurface.copy(alpha = 0.5f),



                                border = BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                                modifier = Modifier



                                    .fillMaxWidth()



                                    .height(96.dp)



                                    .alpha(0.6f)



                            ) {



                                Box(modifier = Modifier.padding(18.dp).fillMaxSize()) {



                                    Text("✓ EXPLORED", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MyPlayerAccentGreen)



                                    Text(



                                        text = "Equalizer",



                                        fontSize = 22.sp,



                                        fontWeight = FontWeight.ExtraBold,



                                        color = MyPlayerTextPrimary,



                                        modifier = Modifier.align(Alignment.BottomStart)



                                    )



                                }



                            }







                            MyPlayerTourSpotlightBox(



                                badgeText = "👆 TAP TO OPEN REAL-TIME AUDIO FX",



                                onClick = { fxOpenedInStep5 = true }



                            ) {



                                Surface(



                                    shape = themeShape(26.dp),



                                    color = MyPlayerSurfaceHigh,



                                    modifier = Modifier



                                        .fillMaxWidth()



                                        .height(130.dp)



                                ) {



                                    Box(modifier = Modifier.padding(20.dp).fillMaxSize()) {



                                        Text(



                                            text = "● REVERB • SPATIAL AUDIO • DOLBY ATMOS • SLOWED+REVERB",



                                            fontSize = 11.sp,



                                            fontWeight = FontWeight.Bold,



                                            color = MyPlayerAccentGreen,



                                            modifier = Modifier.align(Alignment.TopStart)



                                        )



                                        Text(



                                            text = "Audio Effect",



                                            fontSize = 28.sp,



                                            fontWeight = FontWeight.ExtraBold,



                                            color = MyPlayerTextPrimary,



                                            modifier = Modifier.align(Alignment.BottomStart)



                                        )



                                        Text(



                                            text = "FX",



                                            fontSize = 68.sp,



                                            fontWeight = FontWeight.Black,



                                            color = MyPlayerTextPrimary.copy(alpha = 0.14f),



                                            modifier = Modifier.align(Alignment.CenterEnd).rotate(-10f)



                                        )



                                    }



                                }



                            }



                        }



                    } else {



                        MyPlayerAudioFxScreen(



                            myplayerState = myplayerState,



                            onBack = { tourStep = 6 }



                        )



                    }



                }







                // STEP 6: Final Step — Smart Crossfade, Playback & Tour Completion Summary



                6 -> {



                    Column(



                        modifier = Modifier



                            .fillMaxSize()



                            .verticalScroll(rememberScrollState())



                            .padding(horizontal = 20.dp, vertical = 14.dp),



                        verticalArrangement = Arrangement.spacedBy(14.dp)



                    ) {



                        Text("You're All Set! 🎉", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = MyPlayerTextPrimary)



                        Text(



                            "Quick recap of your active MyPlayer setup (you can change these anytime in Settings):",



                            fontSize = 13.sp,



                            color = MyPlayerTextSecondary



                        )







                        // Prominent User Manual Card in Feature Tour
                        var showManualInTour by remember { mutableStateOf(false) }
                        if (showManualInTour) {
                            com.myplayer.app.ui.screens.settings.UserManualDialog(
                                onDismiss = { showManualInTour = false }
                            )
                        }

                        Surface(
                            shape = themeShape(24.dp),
                            color = MyPlayerSurface,
                            border = BorderStroke(1.5.dp, MyPlayerAccentPurple),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showManualInTour = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(MyPlayerAccentPurple.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.MenuBook,
                                        contentDescription = null,
                                        tint = MyPlayerAccentPurple,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "User Manual & Feature Guide",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MyPlayerTextPrimary
                                    )
                                    Text(
                                        "Miniplayer slide gestures, Dual Buds, Sync Play & audio engine paths",
                                        fontSize = 12.sp,
                                        color = MyPlayerTextSecondary
                                    )
                                }
                                Surface(
                                    shape = themeShape(12.dp),
                                    color = MyPlayerAccentPurple
                                ) {
                                    Text(
                                        "Read",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        // Quick Summary Badges



                        Surface(



                            shape = themeShape(24.dp),



                            color = MyPlayerSurface,



                            border = BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                            modifier = Modifier.fillMaxWidth()



                        ) {



                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {



                                Row(verticalAlignment = Alignment.CenterVertically) {



                                    Icon(Icons.Default.Album, null, tint = MyPlayerAccentGreen)



                                    Spacer(Modifier.width(12.dp))



                                    Column {



                                        Text("Selected Now Playing Screen", fontSize = 12.sp, color = MyPlayerTextSecondary)



                                        Text(myplayerState.playerStyle.title, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MyPlayerTextPrimary)



                                    }



                                }



                                HorizontalDivider(color = MyPlayerCardBorder)



                                Row(verticalAlignment = Alignment.CenterVertically) {



                                    Icon(Icons.Default.GraphicEq, null, tint = MyPlayerAccentPurple)



                                    Spacer(Modifier.width(12.dp))



                                    Column {



                                        Text("Equalizer & Audio FX", fontSize = 12.sp, color = MyPlayerTextSecondary)



                                        Text(



                                            text = "EQ: ${if (myplayerState.eqEnabled) myplayerState.eqPreset.label else "Off"} • Spatial: ${if (myplayerState.spatialAudioEnabled) myplayerState.spatialMode else "Off"} • Reverb: ${if (myplayerState.reverbEnabled) myplayerState.reverbPreset else "Off"}",



                                            fontSize = 14.sp,



                                            fontWeight = FontWeight.Bold,



                                            color = Color.White



                                        )



                                    }



                                }



                            }



                        }







                        // Interactive Playback & Crossfade Card



                        Surface(



                            shape = themeShape(24.dp),



                            color = MyPlayerSurface,



                            border = BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                            modifier = Modifier.fillMaxWidth()



                        ) {



                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {



                                CrossfadeWaveformGraphic(labelLeft = "Track 1", labelRight = "Track 2")



                                MyPlayerSwitchRow(



                                    title = "Auto Crossfade",



                                    subtitle = "Smoothly blends outgoing and incoming songs",



                                    checked = myplayerState.autoCrossfade,



                                    onCheckedChange = { myplayerState.autoCrossfade = it }



                                )



                                MyPlayerSwitchRow(



                                    title = "Gapless albums",



                                    subtitle = "Keep live albums and transitions seamless",



                                    checked = myplayerState.keepGaplessAlbums,



                                    onCheckedChange = { myplayerState.keepGaplessAlbums = it }



                                )



                            }



                        }







                        Spacer(Modifier.height(8.dp))



                        Button(



                            onClick = {



                                myplayerState.completeFeatureTour()



                                onFinishTour()



                            },



                            shape = themeShape(28.dp),



                            colors = ButtonDefaults.buttonColors(



                                containerColor = MyPlayerAccentGreen,



                                contentColor = Color.Black



                            ),



                            modifier = Modifier



                                .fillMaxWidth()



                                .height(56.dp)



                        ) {



                            Text(



                                text = "Finish Tour & Start Listening 🎵",



                                fontSize = 16.sp,



                                fontWeight = FontWeight.ExtraBold



                            )



                        }



                        Spacer(Modifier.height(24.dp))



                    }



                }



            }



        }



    }



}







@Composable



private fun MyPlayerTourCoachmarkHeader(



    stepIndex: Int,



    totalSteps: Int,



    title: String,



    instruction: String,



    showNextButton: Boolean,



    nextButtonLabel: String,



    onNextClick: () -> Unit,



    onSkipClick: () -> Unit



) {



    val isDark = ThemeState.isDarkMode



    Surface(



        color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else if (isDark) Color(0xFF15151C) else Color(0xFFFFFFFF),



        border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(1.dp, if (isDark) MyPlayerAccentPurple.copy(alpha = 0.55f) else Color(0xFFD4D4E0)),



        shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),



        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassIfActive(
                borderRadius = 24.dp,
                shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
                elevation = 14.dp
            )



    ) {



        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {



            // Top Progress Dots + Skip Tour button



            Row(



                modifier = Modifier.fillMaxWidth(),



                horizontalArrangement = Arrangement.SpaceBetween,



                verticalAlignment = Alignment.CenterVertically



            ) {



                Row(



                    horizontalArrangement = Arrangement.spacedBy(6.dp),



                    verticalAlignment = Alignment.CenterVertically



                ) {



                    repeat(totalSteps) { idx ->



                        val active = idx == stepIndex



                        val done = idx < stepIndex



                        Box(



                            modifier = Modifier



                                .height(6.dp)



                                .width(if (active) 24.dp else 10.dp)



                                .clip(themeShape(3.dp))



                                .background(



                                    when {



                                        active -> MyPlayerAccentGreen



                                        done -> MyPlayerAccentPurple



                                        else -> if (isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.12f)



                                    }



                                )



                        )



                    }



                }



                Text(



                    text = "Skip Tour ✕",



                    fontSize = 12.sp,



                    fontWeight = FontWeight.Bold,



                    color = MyPlayerTextSecondary,



                    modifier = Modifier.clickable(onClick = onSkipClick)



                )



            }







            Spacer(Modifier.height(10.dp))







            Text(



                text = title,



                fontSize = 16.sp,



                fontWeight = FontWeight.ExtraBold,



                color = MyPlayerAccentGreen



            )



            Spacer(Modifier.height(4.dp))



            Text(



                text = instruction,



                fontSize = 13.sp,



                lineHeight = 18.sp,



                color = MyPlayerTextPrimary



            )







            if (showNextButton) {



                Spacer(Modifier.height(12.dp))



                Button(



                    onClick = onNextClick,



                    shape = themeShape(20.dp),



                    colors = ButtonDefaults.buttonColors(



                        containerColor = if (isDark) Color.White else Color(0xFF17171C),



                        contentColor = if (isDark) Color.Black else Color.White



                    ),



                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),



                    modifier = Modifier.align(Alignment.End)



                ) {



                    Text(



                        text = nextButtonLabel,



                        fontSize = 13.sp,



                        fontWeight = FontWeight.ExtraBold



                    )



                }



            }



        }



    }



}







@Composable



private fun MyPlayerTourSpotlightBox(



    badgeText: String,



    onClick: () -> Unit,



    content: @Composable () -> Unit



) {



    val infinite = rememberInfiniteTransition(label = "tourSpotlight")



    val pulseScale by infinite.animateFloat(



        initialValue = 1.0f,



        targetValue = 1.025f,



        animationSpec = infiniteRepeatable(



            animation = tween(750, easing = FastOutSlowInEasing),



            repeatMode = RepeatMode.Reverse



        ),



        label = "spotlightScale"



    )



    val badgeOffsetY by infinite.animateFloat(



        initialValue = 0f,



        targetValue = -6f,



        animationSpec = infiniteRepeatable(



            animation = tween(600, easing = FastOutSlowInEasing),



            repeatMode = RepeatMode.Reverse



        ),



        label = "badgeBounce"



    )







    Column(modifier = Modifier.fillMaxWidth()) {



        // Bouncing "TAP HERE" Indicator Pill



        Surface(



            shape = themeShape(16.dp),



            color = MyPlayerAccentGreen,



            modifier = Modifier



                .align(Alignment.End)



                .graphicsLayer { translationY = badgeOffsetY }



                .padding(bottom = 6.dp)



                .clickable(onClick = onClick)



        ) {



            Text(



                text = badgeText,



                fontSize = 11.sp,



                fontWeight = FontWeight.ExtraBold,



                color = Color.Black,



                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)



            )



        }







        Box(



            modifier = Modifier



                .fillMaxWidth()



                .scale(pulseScale)



                .clip(themeShape(24.dp))



                .border(



                    width = 2.5.dp,



                    brush = Brush.horizontalGradient(listOf(MyPlayerAccentGreen, MyPlayerAccentPurple, MyPlayerAccentGreen)),



                    shape = themeShape(24.dp)



                )



                .clickable(onClick = onClick)



        ) {



            content()



        }



    }



}







@Composable



private fun MyPlayerTourSettingsRootPreview(



    highlightedRoute: String,



    highlightBadgeText: String,



    onHighlightedCardClick: () -> Unit



) {



    val categories = listOf(



        Triple("General", Icons.Default.Settings, "general"),



        Triple("Appearance", Icons.Default.Contrast, "appearance"),



        Triple("Playback", Icons.Default.PlayArrow, "playback"),



        Triple("Gesture", Icons.Default.TouchApp, "gesture"),



        Triple("Storage", Icons.Default.Storage, "storage"),



        Triple("Audio Lab", Icons.Default.GraphicEq, "audio_lab"),



        Triple("Modules", Icons.Default.Widgets, "modules"),



        Triple("Integrations", Icons.Default.Extension, "integrations")



    )







    LazyColumn(



        modifier = Modifier.fillMaxSize(),



        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),



        verticalArrangement = Arrangement.spacedBy(12.dp)



    ) {



        item {



            Text("Settings", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = MyPlayerTextPrimary)



            Spacer(Modifier.height(4.dp))



            Text(



                "Tap the highlighted section below to see what's inside:",



                fontSize = 13.sp,



                color = MyPlayerTextSecondary



            )



        }







        items(categories) { (title, icon, route) ->



            val isTarget = route == highlightedRoute



            if (isTarget) {



                MyPlayerTourSpotlightBox(



                    badgeText = highlightBadgeText,



                    onClick = onHighlightedCardClick



                ) {



                    Surface(



                        shape = themeShape(22.dp),



                        color = MyPlayerSurfaceHigh,



                        modifier = Modifier.fillMaxWidth()



                    ) {



                        Row(



                            modifier = Modifier.padding(18.dp),



                            verticalAlignment = Alignment.CenterVertically



                        ) {



                            Box(



                                modifier = Modifier.size(44.dp).clip(CircleShape).background(MyPlayerAccentGreen.copy(alpha = 0.2f)),



                                contentAlignment = Alignment.Center



                            ) {



                                Icon(icon, contentDescription = null, tint = MyPlayerAccentGreen, modifier = Modifier.size(22.dp))



                            }



                            Spacer(Modifier.width(16.dp))



                            Column(modifier = Modifier.weight(1f)) {



                                Text(title, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = MyPlayerTextPrimary)



                                Text(



                                    text = if (route == "appearance") "Customize Player (6 Styles), Lyrics Shader & Blur"



                                    else "10-Band Equalizer, AutoEQ, Spatial Audio & Reverb FX",



                                    fontSize = 12.sp,



                                    color = MyPlayerAccentGreen



                                )



                            }



                            Icon(Icons.Default.TouchApp, contentDescription = null, tint = MyPlayerTextPrimary)



                        }



                    }



                }



            } else {



                Surface(



                    shape = themeShape(22.dp),



                    color = MyPlayerSurface.copy(alpha = 0.45f),



                    border = BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                    modifier = Modifier



                        .fillMaxWidth()



                        .alpha(0.45f)



                ) {



                    Row(



                        modifier = Modifier.padding(16.dp),



                        verticalAlignment = Alignment.CenterVertically



                    ) {



                        Box(



                            modifier = Modifier.size(42.dp).clip(CircleShape).background(MyPlayerSurfaceHigh),



                            contentAlignment = Alignment.Center



                        ) {



                            Icon(icon, contentDescription = null, tint = MyPlayerTextPrimary, modifier = Modifier.size(20.dp))



                        }



                        Spacer(Modifier.width(16.dp))



                        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MyPlayerTextPrimary)



                    }



                }



            }



        }



        item { Spacer(Modifier.height(40.dp)) }



    }



}



@Composable



private fun MyPlayerConfettiCardScreen(



    username: String,



    profileId: String,



    joinedDate: String,



    bottomTitle: String,



    bottomSubtitle: String,



    showTopCheck: Boolean = false,



    onTapContinue: () -> Unit



) {



    val infinite = rememberInfiniteTransition(label = "confettiFall")



    val progress by infinite.animateFloat(



        initialValue = 0f,



        targetValue = 1f,



        animationSpec = infiniteRepeatable(tween(3000, easing = LinearEasing)),



        label = "confettiY"



    )



    val particles = remember {



        List(36) {



            Triple(Random.nextFloat(), Random.nextFloat(), Random.nextFloat() * 360f)



        }



    }







    Box(



        modifier = Modifier



            .fillMaxSize()



            .clickable(onClick = onTapContinue)



            .padding(24.dp)



    ) {



        if (!showTopCheck) {



            Canvas(modifier = Modifier.fillMaxSize()) {



                particles.forEach { (rx, ry, rot) ->



                    val x = rx * size.width



                    val y = ((ry + progress) % 1f) * size.height



                    rotate(rot + progress * 180f, pivot = Offset(x, y)) {



                        drawRect(



                            color = if (ThemeState.isDarkMode) Color.White.copy(alpha = 0.75f) else Color(0xFF2C2C35).copy(alpha = 0.6f),



                            topLeft = Offset(x, y),



                            size = Size(7.dp.toPx(), 4.dp.toPx())



                        )



                    }



                }



            }



        }







        Column(



            modifier = Modifier.align(Alignment.Center),



            horizontalAlignment = Alignment.CenterHorizontally



        ) {



            if (showTopCheck) {



                Box(



                    modifier = Modifier



                        .size(64.dp)



                        .clip(CircleShape)



                        .background(Color(0xFFDCE0E6)),



                    contentAlignment = Alignment.Center



                ) {



                    Icon(



                        Icons.Default.Check,



                        contentDescription = null,



                        tint = Color.Black,



                        modifier = Modifier.size(30.dp)



                    )



                }



                Spacer(Modifier.height(14.dp))



                Text(



                    text = bottomTitle,



                    fontSize = 18.sp,



                    fontWeight = FontWeight.Bold,



                    color = MyPlayerTextPrimary



                )



                Spacer(Modifier.height(24.dp))



            }







            Box(modifier = Modifier.graphicsLayer { rotationZ = -6f }) {



                MyPlayerProfileIdCard(



                    username = username,



                    profileId = profileId,



                    joinedDate = joinedDate,



                    metallicLight = true



                )



            }



        }







        if (!showTopCheck) {



            Column(



                modifier = Modifier



                    .align(Alignment.BottomStart)



                    .padding(bottom = 28.dp)



            ) {



                Text(



                    text = bottomTitle,



                    fontSize = 48.sp,



                    fontWeight = FontWeight.ExtraBold,



                    color = MyPlayerTextPrimary



                )



                if (bottomSubtitle.isNotBlank()) {



                    Text(



                        text = bottomSubtitle,



                        fontSize = 18.sp,



                        fontWeight = FontWeight.SemiBold,



                        color = MyPlayerTextSecondary



                    )



                }



            }



        }



    }



}







@Composable



fun CrossfadeWaveformGraphic(



    labelLeft: String = "i miss you",



    labelRight: String = "aiii ai",



    modifier: Modifier = Modifier



) {



    val isDark = ThemeState.isDarkMode



    Box(



        modifier = modifier



            .fillMaxWidth()



            .height(110.dp)



            .clip(themeShape(16.dp))



            .background(if (isDark) Color(0xFF0E0E12) else Color(0xFFEFEFF2))



            .border(1.dp, MyPlayerCardBorder, themeShape(16.dp))



            .padding(12.dp)



    ) {



        Canvas(modifier = Modifier.fillMaxSize()) {



            val bars = 68



            val stepX = size.width / bars



            val midY = size.height / 2f



            val baseColor = if (isDark) Color.White else Color(0xFF17171C)



            for (i in 0 until bars) {



                val t = i.toFloat() / bars



                // Outgoing envelope (fades out) & Incoming envelope (fades in)



                val outEnv = (1f - t).coerceIn(0f, 1f)



                val inEnv = t.coerceIn(0f, 1f)



                val wave = (sin(i * 0.55f) * 0.4f + 0.6f)



                val hOut = midY * 0.85f * outEnv * wave



                val hIn = midY * 0.85f * inEnv * wave



                val x = i * stepX



                drawLine(



                    color = baseColor.copy(alpha = 0.35f),



                    start = Offset(x, midY - hOut),



                    end = Offset(x, midY + hOut),



                    strokeWidth = 2.dp.toPx()



                )



                drawLine(



                    color = baseColor.copy(alpha = 0.75f),



                    start = Offset(x, midY - hIn),



                    end = Offset(x, midY + hIn),



                    strokeWidth = 2.dp.toPx()



                )



            }



        }



        Text(



            text = labelLeft,



            fontSize = 10.sp,



            color = MyPlayerTextSecondary,



            modifier = Modifier.align(Alignment.BottomStart)



        )



        Text(



            text = labelRight,



            fontSize = 10.sp,



            fontWeight = FontWeight.Bold,



            color = MyPlayerTextPrimary,



            modifier = Modifier.align(Alignment.TopEnd)



        )



    }



}







// ═════════════════════════════════════════════════════════════════════════════



// 4. MULTI-STYLE NOW PLAYING SCREEN & CUSTOMIZE PLAYER CAROUSEL (FIXED!)



//    - Fixed: No button on NowPlayingScreen ever opens Customize Styles unexpectedly!



//    - Fixed: Real Synced Lyrics (`LyricsViewModel` + `LyricsTab` + `CustomLyricsDialog`)



//      work across ALL styles (Radial, Default, Turntable, Poster, Lyrics Stage)!



//    - Fixed: Vinyl LP & Album Art center alignment on Turntable + Poster layout bounds



//    - Fixed: `styleOverride` in `MyPlayerPlayerStylesPickerScreen` so each card in the



//      HorizontalPager previews its own distinct style!



// ═════════════════════════════════════════════════════════════════════════════

/**
 * Full-screen mandatory email gate shown on app launch to existing users who completed
 * onboarding on an older version before email became required.
 * Hardware Back is blocked and there is no Skip/Close action until a valid email is submitted.
 */
@Composable
fun MyPlayerExistingUserEmailGateScreen(
    initialName: String,
    email: String,
    onEmailChange: (String) -> Unit,
    onSubmit: (String) -> Unit
) {
    // Strictly block hardware back button until a valid email is entered.
    BackHandler(enabled = true) { }

    val isEmailValid = com.myplayer.app.telemetry.MyPlayerTelemetry.isValidEmail(email)
    val greeting = if (initialName.isNotBlank()) "Welcome back, $initialName!" else "Welcome back to MyPlayer!"

    Box(modifier = Modifier.fillMaxSize()) {
        if (ThemeState.isLiquidGlassTheme) {
            LiquidGlassBackdropLayer(modifier = Modifier.fillMaxSize())
        }
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MyPlayerBlack
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(24.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    Spacer(Modifier.height(24.dp))

                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MyPlayerSurface)
                            .border(1.dp, MyPlayerCardBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Email,
                            contentDescription = null,
                            tint = MyPlayerTextPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Spacer(Modifier.height(20.dp))

                    Text(
                        text = greeting,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MyPlayerTextPrimary,
                        lineHeight = 32.sp
                    )

                    Spacer(Modifier.height(10.dp))

                    Text(
                        text = "Please enter your email address to verify your MyPlayer account and continue. You cannot skip this step.",
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = MyPlayerTextSecondary
                    )

                    Spacer(Modifier.height(28.dp))

                    Text(
                        text = "your email (required)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MyPlayerTextPrimary
                    )

                    Spacer(Modifier.height(8.dp))

                    OutlinedTextField(
                        value = email,
                        onValueChange = onEmailChange,
                        singleLine = true,
                        isError = email.isNotBlank() && !isEmailValid,
                        placeholder = { Text("you@example.com", color = MyPlayerTextSecondary) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (isEmailValid) {
                                    onSubmit(email.trim().lowercase())
                                }
                            }
                        ),
                        shape = themeShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MyPlayerSurface,
                            unfocusedContainerColor = MyPlayerSurface,
                            focusedBorderColor = MyPlayerCardBorder,
                            unfocusedBorderColor = Color.Transparent,
                            errorBorderColor = Color(0xFFFF5B5B),
                            focusedTextColor = MyPlayerTextPrimary,
                            unfocusedTextColor = MyPlayerTextPrimary,
                            cursorColor = MyPlayerTextPrimary
                        )
                    )

                    if (email.isNotBlank() && !isEmailValid) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Please enter a valid email address",
                            fontSize = 12.sp,
                            color = Color(0xFFFF6B6B)
                        )
                    } else if (email.isBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Enter your email address to unlock MyPlayer",
                            fontSize = 12.sp,
                            color = MyPlayerTextSecondary
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Email is used only for bug support & feedback — never spam!",
                        fontSize = 12.sp,
                        color = MyPlayerTextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    MyPlayerPrimaryPillButton(
                        text = "Continue to MyPlayer",
                        enabled = isEmailValid,
                        onClick = {
                            if (isEmailValid) {
                                onSubmit(email.trim().lowercase())
                            }
                        }
                    )
                }
            }
        }
    }
}
