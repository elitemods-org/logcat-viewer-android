package com.logcatviewer.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.logcatviewer.mobile.ui.theme.Accent
import com.logcatviewer.mobile.ui.theme.Bg
import com.logcatviewer.mobile.ui.theme.Border
import com.logcatviewer.mobile.ui.theme.BorderStrong
import com.logcatviewer.mobile.ui.theme.Card
import com.logcatviewer.mobile.ui.theme.Input
import com.logcatviewer.mobile.ui.theme.Muted
import com.logcatviewer.mobile.ui.theme.MutedDim
import com.logcatviewer.mobile.ui.theme.TextPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackagePickerScreen(vm: LogcatViewModel) {
    var selection by remember { mutableStateOf(vm.selectedPackages.toSet()) }
    var query by remember { mutableStateOf("") }

    BackHandler { vm.closePackagePicker() }

    val filtered = remember(vm.packages.toList(), query) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) {
            vm.packages.toList()
        } else {
            vm.packages.filter {
                it.label.lowercase().contains(needle) ||
                    it.packageName.lowercase().contains(needle)
            }
        }
    }

    Scaffold(
        containerColor = Bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg),
                navigationIcon = {
                    IconButton(onClick = vm::closePackagePicker) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel")
                    }
                },
                title = {
                    Text("Applications", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                },
                actions = {
                    TextButton(onClick = { vm.applyPackageSelection(selection.toList()) }) {
                        Text("Apply", color = Accent, fontWeight = FontWeight.Bold)
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp),
                color = Input,
                border = BorderStroke(1.dp, BorderStrong),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = {
                        Text("Search applications…", color = MutedDim, fontSize = 13.sp)
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = Muted)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = Input,
                        unfocusedContainerColor = Input,
                    ),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { selection = emptySet() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = selection.isEmpty(),
                    onCheckedChange = { selection = emptySet() },
                )
                Spacer(Modifier.width(4.dp))
                Column(Modifier.weight(1f)) {
                    Text("All packages", color = TextPrimary, fontSize = 13.sp)
                    Text(
                        "No app filter — this is very noisy",
                        color = MutedDim,
                        fontSize = 10.5.sp,
                    )
                }
            }
            HorizontalDivider(color = Border)

            if (vm.packagesLoading) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(items = filtered, key = { it.packageName }) { app ->
                    val checked = app.packageName in selection
                    ListItem(
                        headlineContent = {
                            Text(
                                app.label,
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (checked) FontWeight.Bold else FontWeight.Normal,
                            )
                        },
                        supportingContent = {
                            Text(
                                app.packageName,
                                color = MutedDim,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        },
                        leadingContent = {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selection = if (checked) {
                                        selection - app.packageName
                                    } else {
                                        selection + app.packageName
                                    }
                                },
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            selection = if (checked) {
                                selection - app.packageName
                            } else {
                                selection + app.packageName
                            }
                        },
                    )
                }
            }

            HorizontalDivider(color = Border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (selection.isEmpty()) "All packages selected"
                    else "${selection.size} app(s) selected",
                    color = Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "Remote :remote processes are included",
                    color = MutedDim,
                    fontSize = 9.5.sp,
                )
            }
        }
    }
}
