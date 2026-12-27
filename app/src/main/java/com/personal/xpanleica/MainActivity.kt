package com.personal.xpanleica

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.personal.xpanleica.model.CameraBodyMode
import com.personal.xpanleica.model.ColorLookLibrary
import com.personal.xpanleica.ui.CameraScreen
import com.personal.xpanleica.widget.XPanQuickBarWidget

class MainActivity : ComponentActivity() {

    private var launchBodyMode by mutableStateOf(CameraBodyMode.XPAN)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleLaunchIntent(intent)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = ColorLookLibrary.LeicaRed)) {
                PermissionGate(initialBodyMode = launchBodyMode)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        val modeStr = intent?.getStringExtra(XPanQuickBarWidget.EXTRA_LAUNCH_BODY) ?: return
        launchBodyMode = runCatching { CameraBodyMode.valueOf(modeStr) }.getOrDefault(CameraBodyMode.XPAN)
    }
}

@Composable
private fun PermissionGate(initialBodyMode: CameraBodyMode) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted -> granted = isGranted }

    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(Manifest.permission.CAMERA)
    }

    if (granted) {
        key(initialBodyMode) {
            CameraScreen(initialBodyMode = initialBodyMode)
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF09090B))
                .padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("XPAN × LEICA PRO", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Ứng dụng cần quyền Camera để mở ống ngắm 65:24 trực tiếp, áp bộ màu Leica thời gian thực và chụp ảnh.",
                    color = Color(0xFFA1A1AA),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = { launcher.launch(Manifest.permission.CAMERA) },
                    colors = ButtonDefaults.buttonColors(containerColor = ColorLookLibrary.LeicaRed)
                ) {
                    Text("Cấp quyền Camera", color = Color.White)
                }
            }
        }
    }
}
