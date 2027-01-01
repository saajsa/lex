package com.legumlex.client.feature.associate

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.feature.auth.Entry
import com.legumlex.client.ahc.theme.Inter

/** Mock 17: the line on the app's sign-in page for juniors and clerks, in the entry window's own colours. */
@Composable
fun AssociateLine(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Entry.Rule).clickable(onClick = onClick).height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(Entry.Ink))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text("I Work With A Counsel", color = Entry.Ink, fontFamily = Inter, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("Juniors and clerks sign in here", color = Entry.Ink, fontFamily = Inter, fontSize = 12.sp)
        }
        Icon(Icons.Outlined.ChevronRight, null, Modifier.padding(end = 10.dp), tint = Entry.Ink)
    }
}
