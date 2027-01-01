package com.urujlabs.unplain.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.urujlabs.unplain.core.Setup

/** What a setup holds, line by line. */
@Composable private fun Inside(s: Setup) = Card { s.inside().forEach { (n, v) -> Row(Modifier.fillMaxWidth().padding(16.dp, 6.dp), Arrangement.spacedBy(12.dp)) { Text(n, Modifier.weight(1f), 16.sp); Text(v, Modifier.weight(1f), 15.sp, LocalSkin.current.dim) } } }

/** Gives the whole setup away. It says what goes along before anything leaves. */
@Composable fun GivePage(s: Setup, code: String, qr: ImageBitmap?, copy: () -> Unit, send: () -> Unit, read: () -> Unit, picture: () -> Unit, camera: () -> Unit, load: (Setup) -> Unit, back: () -> Unit) = FullPage("Share your setup", back) { val k = LocalSkin.current; var text by remember { mutableStateOf("") }; var bad by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(bottom = 24.dp)) {
        Row(Modifier.padding(16.dp, 4.dp), Arrangement.spacedBy(8.dp)) { Pill("Send it", send, glyph = Glyphs.SHARE, main = true); Pill("Copy the code", copy) }
        if (qr != null) Box(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Alignment.Center) { Image(qr, "QR code of your setup", Modifier.widthIn(max = 330.dp).fillMaxWidth().aspectRatio(1f).clip(k.small)) } else Note("Your setup is too long for a QR picture, so it goes as a small text file or a code.")
        Text("What goes along", Modifier.padding(16.dp, 14.dp, 16.dp, 4.dp), 15.sp, k.say); Inside(s)
        Note("Never your apps, hidden apps, places, Wi-Fi names or anything you did. The code is made on this phone and nothing is uploaded.")
        Text("Load a setup", Modifier.padding(16.dp, 18.dp, 16.dp, 6.dp), 15.sp, k.say); Field(text, { t -> text = t; val n = Setup.find(t); if (n != null) { text = ""; bad = false; load(n) } else bad = t.length > 30 }, "Paste a setup code", Modifier.padding(horizontal = 16.dp)); if (bad) Note("That isn't a whole setup code. It starts with UNPLAIN1.")
        Scroller(Modifier.padding(vertical = 10.dp)) { Pill("Scan with the camera", camera); Pill("From a picture", picture); Pill("From a file", read, glyph = Glyphs.LOAD) }
    } }

/** Someone else's setup, before it is put on. */
@Composable fun LoadPage(s: Setup, home: ImageBitmap?, yes: () -> Unit, back: () -> Unit) = FullPage("Load this setup?", back) { val k = LocalSkin.current; Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
    home?.let { Box(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Alignment.Center) { Image(it, "How home will look", Modifier.size(150.dp, 318.dp).clip(k.card).border(1.5.dp, k.soft2, k.card), contentScale = ContentScale.Crop) } }
    Inside(s); Note("Your apps, folders and places stay as they are. Undo brings all of your old setup back."); Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), Arrangement.spacedBy(8.dp)) { Pill("Not now", back, Modifier.weight(1f)); Pill("Load it", yes, Modifier.weight(1f), main = true) } } }
