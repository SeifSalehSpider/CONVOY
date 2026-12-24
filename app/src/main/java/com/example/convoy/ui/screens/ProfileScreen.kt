package com.example.convoy.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.convoy.repository.ProfileAvatarStore
import com.example.convoy.repository.ProfileRules
import com.example.convoy.viewmodel.AuthViewModel

private val ProfileBg = Color(0xFF0F172A)
private val ProfileCard = Color(0xFF1E293B)
private val ProfileAccent = Color(0xFF38BDF8)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: AuthViewModel,
    onBackClick: () -> Unit,
    onSignedOut: () -> Unit
) {
    val user by viewModel.currentUser.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val message by viewModel.message.collectAsState()
    val isError by viewModel.isError.collectAsState()
    val context = LocalContext.current

    // Re-seed fields whenever the account changes (e.g. after Facebook link/recovery).
    var username by remember(user?.userId, user?.username) { mutableStateOf(user?.username.orEmpty()) }
    var vehicleInfo by remember(user?.userId, user?.vehicleInfo) { mutableStateOf(user?.vehicleInfo.orEmpty()) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val avatarPath = user?.profileImage.orEmpty()
    val avatarBitmap = remember(avatarPath) {
        if (avatarPath.isBlank() || avatarPath.startsWith("http", ignoreCase = true)) null
        else ProfileAvatarStore.loadBitmap(avatarPath)
    }
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.setProfileImage(context.applicationContext, uri)
    }

    LaunchedEffect(Unit) { viewModel.clearMessage() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("My Profile", fontWeight = FontWeight.Bold, color = Color.White) },
                navigationIcon = {
                    IconButton(onClick = {
                        viewModel.clearMessage()
                        onBackClick()
                    }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ProfileBg)
            )
        },
        containerColor = ProfileBg
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // --- Identity card -------------------------------------------------
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = ProfileCard),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0284C7)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (avatarBitmap != null) {
                                Image(
                                    bitmap = avatarBitmap.asImageBitmap(),
                                    contentDescription = "Profile photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = user?.username?.take(1)?.uppercase() ?: "D",
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                text = user?.username?.ifBlank { "Driver" } ?: "Driver",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                            Text(
                                text = if (user?.isAnonymous == true) "Guest account" else "Linked account",
                                color = if (user?.isAnonymous == true) Color(0xFFFBBF24) else Color(0xFF34D399),
                                fontSize = 13.sp
                            )
                            Text(
                                text = "ID: ${user?.userId?.take(18) ?: "—"}",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isLoading,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Icon(
                                Icons.Default.PhotoCamera,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (avatarPath.isBlank()) "Add photo" else "Change photo", fontSize = 13.sp)
                        }
                        if (avatarPath.isNotBlank()) {
                            TextButton(
                                onClick = { viewModel.removeProfileImage(context.applicationContext) },
                                enabled = !isLoading
                            ) {
                                Text("Remove photo", color = Color(0xFFEF4444), fontSize = 13.sp)
                            }
                        }
                    }
                    if (avatarPath.isNotBlank() && avatarBitmap == null) {
                        Text(
                            "Your current photo comes from your linked account. Pick a photo to set a custom one.",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            // --- Profile fields -------------------------------------------------
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = ProfileCard),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Driver details", color = Color.White, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = username,
                        onValueChange = {
                            username = it
                            viewModel.clearMessage()
                        },
                        label = { Text("Driver Name / Handle") },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = ProfileAccent) },
                        singleLine = true,
                        colors = profileFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = vehicleInfo,
                        onValueChange = {
                            vehicleInfo = it
                            viewModel.clearMessage()
                        },
                        label = { Text("Vehicle (e.g. Red SUV)") },
                        leadingIcon = { Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = ProfileAccent) },
                        singleLine = true,
                        colors = profileFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { viewModel.updateProfile(username, vehicleInfo) },
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Save Profile", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }

            // --- Account security / linking ------------------------------------
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = ProfileCard),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Account & recovery", color = Color.White, fontWeight = FontWeight.Bold)
                    val linked = user?.linkedProviders?.filter { it.isNotBlank() }.orEmpty()
                    Text(
                        text = if (linked.isEmpty()) "No social account linked yet"
                        else "Linked: " + linked.joinToString(", ") { ProfileRules.providerLabel(it) },
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp
                    )
                    if (viewModel.facebookAvailable) {
                        if (user?.hasFacebookLinked == true) {
                            Text(
                                "✓ Facebook is linked. You can recover this account on any device with 'Continue with Facebook'.",
                                color = Color(0xFF34D399),
                                fontSize = 13.sp
                            )
                        } else {
                            OutlinedButton(
                                onClick = {
                                    context.findActivity()?.let { activity ->
                                        viewModel.linkWithFacebook(activity)
                                    }
                                },
                                enabled = !isLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Link Facebook (keeps your account & convoys)", fontSize = 14.sp)
                            }
                        }
                    } else {
                        Text(
                            "Facebook linking is not enabled in this build. Add google-services.json and facebook.properties to enable it (see README).",
                            color = Color(0xFFFBBF24),
                            fontSize = 12.sp
                        )
                    }
                }
            }

            if (message != null) {
                Text(
                    text = message!!,
                    color = if (isError) Color(0xFFEF4444) else Color(0xFF34D399),
                    fontSize = 14.sp
                )
            }

            // --- Session actions ------------------------------------------------
            OutlinedButton(
                onClick = { showSignOutDialog = true },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFE2E8F0))
            ) {
                Icon(Icons.Default.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out", fontWeight = FontWeight.SemiBold)
            }

            TextButton(
                onClick = { showDeleteDialog = true },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Delete Account & Data", color = Color(0xFFEF4444), fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = ProfileCard,
            title = { Text("Sign out?", color = Color.White) },
            text = {
                Text(
                    "You will return to the login screen. Your guest session on this device will be cleared.",
                    color = Color(0xFFCBD5E1)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showSignOutDialog = false
                    viewModel.signOut(onSignedOut)
                }) { Text("Sign Out", color = Color(0xFFEF4444)) }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) { Text("Cancel", color = Color(0xFF94A3B8)) }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = ProfileCard,
            title = { Text("Delete account?", color = Color.White) },
            text = {
                Text(
                    "This permanently deletes your account, profile photo, the convoys you own or belong to (leadership is transferred first if you are a leader) and your messages, road reports and checkpoints. This cannot be undone.",
                    color = Color(0xFFCBD5E1)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    viewModel.deleteAccount(context.findActivity(), onDeleted = onSignedOut)
                }) { Text("Delete", color = Color(0xFFEF4444)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel", color = Color(0xFF94A3B8)) }
            }
        )
    }
}

@Composable
private fun profileFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ProfileAccent,
    unfocusedBorderColor = Color(0xFF64748B),
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedLabelColor = ProfileAccent,
    unfocusedLabelColor = Color(0xFF94A3B8)
)
