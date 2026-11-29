package com.mintech.parkwiseapp.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.mintech.parkwiseapp.services.AppLogger
import com.mintech.parkwiseapp.services.ParkingLocationManager
import com.mintech.parkwiseapp.services.PinnedParkingLocation
import com.mintech.parkwiseapp.ui.theme.*
import kotlinx.coroutines.launch
import java.util.Locale

fun hasLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
}

@SuppressLint("MissingPermission")
@Composable
fun PinLocationScreen(
    onBack: () -> Unit,
    onLocationPinned: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val fusedLocationClient = remember { LocationServices.getFusedLocationProviderClient(context) }

    var isPermissionGranted by remember { mutableStateOf(hasLocationPermission(context)) }
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    var currentLocation by remember { mutableStateOf<Location?>(null) }
    var resolvedAddress by remember { mutableStateOf("") }
    var isLoadingLocation by remember { mutableStateOf(false) }
    var locationErrorMessage by remember { mutableStateOf<String?>(null) }

    // Existing saved pin
    val existingPin = remember { ParkingLocationManager.getPinnedLocation(context) }
    var parkingDetails by remember { mutableStateOf(existingPin?.parkingDetails ?: "") }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        AppLogger.logEvent("screen_view", mapOf("screen_name" to "PinLocationScreen"))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarseGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (fineGranted || coarseGranted) {
            isPermissionGranted = true
            permissionDeniedOnce = false
            AppLogger.logEvent("location_permission_granted")
        } else {
            isPermissionGranted = false
            permissionDeniedOnce = true
            AppLogger.logEvent("location_permission_denied")
        }
    }

    fun fetchCurrentLocation() {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val isGpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)

        if (!isGpsEnabled) {
            locationErrorMessage = "Location/GPS is disabled on your device. Please turn it on in Settings."
            isLoadingLocation = false
            return
        }

        isLoadingLocation = true
        locationErrorMessage = null

        val cancellationTokenSource = CancellationTokenSource()
        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cancellationTokenSource.token)
            .addOnSuccessListener { location ->
                if (location != null) {
                    currentLocation = location
                    isLoadingLocation = false
                    coroutineScope.launch {
                        resolvedAddress = ParkingLocationManager.resolveAddress(
                            context,
                            location.latitude,
                            location.longitude
                        )
                    }
                } else {
                    // Try last location fallback
                    fusedLocationClient.lastLocation.addOnSuccessListener { lastLoc ->
                        if (lastLoc != null) {
                            currentLocation = lastLoc
                            isLoadingLocation = false
                            coroutineScope.launch {
                                resolvedAddress = ParkingLocationManager.resolveAddress(
                                    context,
                                    lastLoc.latitude,
                                    lastLoc.longitude
                                )
                            }
                        } else {
                            isLoadingLocation = false
                            locationErrorMessage = "Could not fetch current GPS location. Please try again."
                        }
                    }.addOnFailureListener {
                        isLoadingLocation = false
                        locationErrorMessage = "Could not fetch location: ${it.localizedMessage}"
                    }
                }
            }
            .addOnFailureListener { exception ->
                isLoadingLocation = false
                locationErrorMessage = exception.localizedMessage ?: "Failed to acquire GPS location."
            }
    }

    LaunchedEffect(isPermissionGranted) {
        if (isPermissionGranted) {
            fetchCurrentLocation()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.offset(x = (-12).dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Pin Car Location",
                    color = PrimaryApp,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Subtitle
            Text(
                text = "Save where you parked your car so you can easily navigate back later.",
                color = OnSurfaceVariant,
                fontSize = 14.sp
            )

            Spacer(modifier = Modifier.height(24.dp))

            if (!isPermissionGranted) {
                // Permission Request Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceLow, RoundedCornerShape(24.dp))
                        .border(1.dp, PrimaryApp.copy(alpha = 0.2f), RoundedCornerShape(24.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .background(SurfaceHigh, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = PrimaryApp,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Location Permission Required",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Parkwice needs location access to pinpoint your vehicle's parking coordinates.",
                        color = OnSurfaceVariant,
                        fontSize = 14.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = {
                            AppLogger.logEvent("request_location_permission_clicked")
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(backgroundColor = PrimaryApp)
                    ) {
                        Text(
                            text = "Grant Location Permission",
                            color = SurfaceLowest,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (permissionDeniedOnce) {
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(
                            onClick = {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                                context.startActivity(intent)
                            }
                        ) {
                            Text("Open App Settings", color = PrimaryApp, fontSize = 14.sp)
                        }
                    }
                }
            } else {
                // Permission is granted: Location Status Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceLow, RoundedCornerShape(24.dp))
                        .border(1.dp, PrimaryApp.copy(alpha = 0.2f), RoundedCornerShape(24.dp))
                        .padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(SurfaceHigh, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MyLocation,
                                contentDescription = null,
                                tint = if (currentLocation != null) PrimaryApp else OnSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (currentLocation != null) "Detected Location" else "Locating...",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (currentLocation != null) {
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "%.5f° N, %.5f° E",
                                        currentLocation!!.latitude,
                                        currentLocation!!.longitude
                                    ),
                                    color = OnSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        if (!isLoadingLocation && currentLocation != null) {
                            IconButton(
                                onClick = { fetchCurrentLocation() },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Refresh GPS",
                                    tint = PrimaryApp,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    if (isLoadingLocation) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceLowest, RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = PrimaryApp,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Acquiring accurate GPS coordinates...",
                                color = OnSurfaceVariant,
                                fontSize = 13.sp
                            )
                        }
                    }

                    if (resolvedAddress.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceLowest, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Place,
                                contentDescription = null,
                                tint = PrimaryApp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = resolvedAddress,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (locationErrorMessage != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceLowest, RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = locationErrorMessage ?: "",
                                color = ErrorApp,
                                fontSize = 13.sp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row {
                                Button(
                                    onClick = { fetchCurrentLocation() },
                                    colors = ButtonDefaults.buttonColors(backgroundColor = SurfaceHigh),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Text("Retry", color = PrimaryApp, fontSize = 13.sp)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                TextButton(
                                    onClick = {
                                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                    }
                                ) {
                                    Text("Device Settings", color = OnSurfaceVariant, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Parking details input
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceLow, RoundedCornerShape(24.dp))
                        .border(1.dp, PrimaryApp.copy(alpha = 0.1f), RoundedCornerShape(24.dp))
                        .padding(20.dp)
                ) {
                    Text(
                        text = "Additional Parking Details",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Specify your floor, parking spot number, or pillar",
                        color = OnSurfaceVariant,
                        fontSize = 12.sp
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    TextField(
                        value = parkingDetails,
                        onValueChange = { parkingDetails = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceLowest),
                        placeholder = {
                            Text(
                                "e.g., Basement 2, Spot B-14, near Pillar C",
                                color = OnSurfaceVariant.copy(alpha = 0.6f),
                                fontSize = 14.sp
                            )
                        },
                        colors = TextFieldDefaults.textFieldColors(
                            backgroundColor = SurfaceLowest,
                            focusedIndicatorColor = PrimaryApp,
                            unfocusedIndicatorColor = Color.Transparent,
                            textColor = Color.White,
                            cursorColor = PrimaryApp
                        ),
                        maxLines = 3
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Pin Location Button
                Button(
                    onClick = {
                        val loc = currentLocation ?: return@Button
                        isSaving = true
                        AppLogger.logEvent("pin_location_confirmed")

                        val addressToSave = resolvedAddress.ifEmpty {
                            String.format(Locale.US, "%.5f, %.5f", loc.latitude, loc.longitude)
                        }

                        val pinned = PinnedParkingLocation(
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            parkingDetails = parkingDetails.trim(),
                            address = addressToSave,
                            timestamp = System.currentTimeMillis()
                        )

                        ParkingLocationManager.savePinnedLocation(context, pinned)
                        Toast.makeText(context, "Car location pinned successfully!", Toast.LENGTH_SHORT).show()
                        isSaving = false
                        onLocationPinned()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = PrimaryApp,
                        disabledBackgroundColor = PrimaryApp.copy(alpha = 0.4f)
                    ),
                    enabled = currentLocation != null && !isLoadingLocation && !isSaving
                ) {
                    if (isSaving || isLoadingLocation) {
                        CircularProgressIndicator(
                            color = SurfaceLowest,
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isSaving) "Saving..." else "Locating Car...",
                            color = SurfaceLowest,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Place,
                            contentDescription = null,
                            tint = SurfaceLowest,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (existingPin != null) "Update Pinned Location" else "Pin Location",
                            color = SurfaceLowest,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // If existing pin is present, show clear pin option
                if (existingPin != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = {
                            AppLogger.logEvent("clear_pinned_location_clicked")
                            ParkingLocationManager.clearPinnedLocation(context)
                            Toast.makeText(context, "Car location unpinned", Toast.LENGTH_SHORT).show()
                            onBack()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, ErrorApp.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(backgroundColor = Color.Transparent)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = null,
                            tint = ErrorApp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Clear Current Pin",
                            color = ErrorApp,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}
