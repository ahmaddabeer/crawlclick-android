package com.crawlclick.sample

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.crawlclick.ClickCapture
import com.crawlclick.DecideRequest
import com.crawlclick.Fill
import com.crawlclick.Placements
import com.crawlclick.SharedPreferencesClickStore
import com.crawlclick.compose.SponsoredPassage

class MainActivity : ComponentActivity() {
    private val placements by lazy { Placements(BuildConfig.BACKEND_BASE_URL) }
    private val clicks by lazy { ClickCapture(SharedPreferencesClickStore(this)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        clicks.capture(intent)
        setContent {
            // Your own answer, from your own model.
            val answer = "For two people, pick a CRM with a free tier and a shared inbox, " +
                "so both of you see every customer email."
            var fill by remember { mutableStateOf<Fill?>(null) }
            LaunchedEffect(Unit) {
                fill = placements.decide(DecideRequest(query = "best crm for a two-person startup", topics = listOf("crm")))
            }
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                BasicText(answer)
                // After the answer, as its own block, exactly as CrawlClick wrote it.
                fill?.let { SponsoredPassage(it, placements) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        clicks.capture(intent)
    }
}
