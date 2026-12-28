package com.example.pdfunlocker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.pdfunlocker.ui.PdfUnlockerTheme
import com.example.pdfunlocker.ui.UnlockerScreen
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PDFBoxResourceLoader.init(applicationContext)

        setContent {
            PdfUnlockerTheme {
                UnlockerScreen()
            }
        }
    }
}
