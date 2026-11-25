package de.florian500.familyinfo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.florian500.familyinfo.ui.theme.AppBackground
import de.florian500.familyinfo.ui.theme.FamilyInfoTheme
import de.florian500.familyinfo.ui.theme.PanelBackground
import de.florian500.familyinfo.ui.theme.PanelBorder
import de.florian500.familyinfo.ui.theme.TextPrimary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FamilyInfoTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(AppBackground),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                            .background(PanelBackground, shape = RoundedCornerShape(8.dp))
                            .border(width = 1.dp, color = PanelBorder, shape = RoundedCornerShape(8.dp))
                            .padding(24.dp),
                    ) {
                        Text(text = "FamilyInfo", color = TextPrimary)
                    }
                }
            }
        }
    }
}

