package com.neal.suping

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val app = applicationContext as SupingApp
            val wallpaper by app.rotationController.current.collectAsState()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF161310)),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(wallpaper?.title ?: "未加载", color = Color(0xFFE8E1D4), fontSize = 20.sp)
                Spacer(Modifier.height(16.dp))
                // TEMP 探针:Task 6 移除
                Button(onClick = { app.rotationController.rotate() }) { Text("换一张(测试)") }
            }
        }
    }
}
