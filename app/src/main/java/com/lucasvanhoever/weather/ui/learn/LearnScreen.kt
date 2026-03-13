package com.lucasvanhoever.weather.ui.learn

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * A single learn article with metadata for the hub card and an asset path
 * to the HTML file bundled in app/src/main/assets/.
 */
data class LearnArticle(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val assetPath: String,
)

/** All available learn articles. Add new entries here as content is created. */
val learnArticles = listOf(
    LearnArticle(
        id = "weather-models",
        title = "Weather Forecast Models",
        description = "What GFS, ECMWF, ICON, and others are — who runs them, " +
            "how they work, and which ones to trust for different regions and weather types",
        icon = Icons.Rounded.Cloud,
        assetPath = "learn/weather-models.html",
    ),
)

/**
 * Learn screen. Shows a list of article cards, or a full-screen WebView
 * when an article is selected. Back from the hub returns to weather;
 * back from an article returns to the hub.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LearnScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Track which article is open (null = hub)
    var selectedArticleId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedArticle = learnArticles.firstOrNull { it.id == selectedArticleId }

    if (selectedArticle != null) {
        // Article detail — WebView with a top bar for back navigation
        Column(modifier = modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text(selectedArticle.title, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = { selectedArticleId = null }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Learn",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
            LearnArticleWebView(
                assetPath = selectedArticle.assetPath,
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else {
        // Hub — scrollable list of article cards
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            TopAppBar(
                title = { Text("Learn") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Weather",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                ),
            )
            Text(
                text = "Understand how your weather data works",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            learnArticles.forEach { article ->
                LearnArticleCard(
                    article = article,
                    onClick = { selectedArticleId = article.id },
                )
                Spacer(Modifier.height(12.dp))
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun LearnArticleCard(
    article: LearnArticle,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = article.icon,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = article.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = article.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Loads an HTML file from app assets into a WebView.
 * The WebView uses a dark background to match the app theme and
 * handles all navigation internally (links stay in the WebView).
 */
@Composable
fun LearnArticleWebView(
    assetPath: String,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                // Handle links inside the WebView instead of launching a browser
                webViewClient = WebViewClient()
                settings.javaScriptEnabled = true
                // Dark background to avoid white flash while loading
                setBackgroundColor(android.graphics.Color.parseColor("#1a1a2e"))
                loadUrl("file:///android_asset/$assetPath")
            }
        },
        modifier = modifier,
    )
}
