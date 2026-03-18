//package com.kishan.trackeasy.recurring
//
//import android.content.Intent
//import android.os.Bundle
//import android.util.Log
//import android.widget.Toast
//import androidx.activity.ComponentActivity
//import androidx.activity.compose.setContent
//import androidx.compose.foundation.layout.*
//import androidx.compose.foundation.lazy.LazyColumn
//import androidx.compose.foundation.lazy.items
//import androidx.compose.material3.*
//import androidx.compose.runtime.*
//import androidx.compose.ui.Modifier
//import androidx.compose.ui.unit.dp
//import com.kishan.trackeasy.ui.theme.TrackEasyTheme
//import com.google.firebase.auth.FirebaseAuth
//import com.google.firebase.firestore.FirebaseFirestore
//import com.google.firebase.firestore.MetadataChanges
//import com.google.firebase.firestore.ListenerRegistration
//import kotlinx.coroutines.launch
//import java.util.*
//
//class RecurringListActivity : ComponentActivity() {
//
//    override fun onCreate(savedInstanceState: Bundle?) {
//        super.onCreate(savedInstanceState)
//        setContent {
//            TrackEasyTheme {
//                RecurringListScreen(
//                    onEdit = { id ->
//                        val intent = Intent(this, AddRecurringActivity::class.java)
//                        intent.putExtra(AddRecurringActivity.EXTRA_RECURRING_ID, id)
//                        startActivity(intent)
//                    },
//                    onClose = { finish() }
//                )
//            }
//        }
//    }
//}
//
//@OptIn(ExperimentalMaterial3Api::class)
//@Composable
//fun RecurringListScreen(onEdit: (String) -> Unit, onClose: () -> Unit) {
//    val auth = FirebaseAuth.getInstance()
//    val uid = auth.currentUser?.uid
//    val db = FirebaseFirestore.getInstance()
//    val scope = rememberCoroutineScope()
//
//    var isLoading by remember { mutableStateOf(true) }
//    var recurrings by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
//    var listener by remember { mutableStateOf<ListenerRegistration?>(null) }
//
//    // Real-time listener
//    LaunchedEffect(uid) {
//        listener?.remove()
//        if (uid == null) {
//            isLoading = false
//            return@LaunchedEffect
//        }
//        isLoading = true
//        try {
//            listener = db.collection("users").document(uid)
//                .collection("recurrings")
//                .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
//                .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
//                    if (error != null) {
//                        Log.e("RecurringList", "Listener error: ${error.message}", error)
//                        return@addSnapshotListener
//                    }
//                    if (snapshot == null) {
//                        recurrings = emptyList()
//                        isLoading = false
//                        return@addSnapshotListener
//                    }
//                    val list = snapshot.documents.mapNotNull { doc ->
//                        val map = doc.data ?: return@mapNotNull null
//                        map + mapOf("__id" to doc.id)
//                    }
//                    recurrings = list
//                    isLoading = false
//                }
//        } catch (e: Exception) {
//            Log.e("RecurringList", "Failed to add listener: ${e.message}", e)
//            isLoading = false
//        }
//    }
//
//    DisposableEffect(Unit) {
//        onDispose {
//            try { listener?.remove() } catch (_: Exception) {}
//        }
//    }
//
//    Scaffold(topBar = {
//        TopAppBar(title = { Text("Your Recurrings") }, navigationIcon = {
//            IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, contentDescription = null) }
//        })
//    }) { padding ->
//        if (isLoading) {
//            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = androidx.compose.ui.Alignment.Center) {
//                CircularProgressIndicator()
//            }
//        } else {
//            val active = recurrings.filter { (it["status"] as? String ?: "active") == "active" }
//            val paused = recurrings.filter { (it["status"] as? String ?: "active") != "active" }
//
//            LazyColumn(
//                Modifier
//                    .fillMaxSize()
//                    .padding(padding)
//                    .padding(12.dp),
//                verticalArrangement = Arrangement.spacedBy(10.dp)
//            ) {
//                item { Text("Running", style = MaterialTheme.typography.titleLarge) }
//                items(active) { item ->
//                    RecurringRow(item = item, onEdit = onEdit, onDelete = { id ->
//                        // Delete with confirmation dialog handled inside RecurringRow via callback
//                        scope.launch {
//                            try {
//                                val uidNow = FirebaseAuth.getInstance().currentUser?.uid ?: return@launch
//                                FirebaseFirestore.getInstance().collection("users").document(uidNow)
//                                    .collection("recurrings").document(id).delete().await()
//                                Toast.makeText(LocalContext.current, "Deleted", Toast.LENGTH_SHORT).show()
//                            } catch (e: Exception) {
//                                Log.e("RecurringList", "Delete failed: ${e.message}", e)
//                                Toast.makeText(LocalContext.current, "Delete failed: ${e.message}", Toast.LENGTH_LONG).show()
//                            }
//                        }
//                    })
//                }
//
//                item { Spacer(Modifier.height(10.dp)); Text("Paused", style = MaterialTheme.typography.titleLarge) }
//                items(paused) { item ->
//                    RecurringRow(item = item, onEdit = onEdit, onDelete = { id ->
//                        scope.launch {
//                            try {
//                                val uidNow = FirebaseAuth.getInstance().currentUser?.uid ?: return@launch
//                                FirebaseFirestore.getInstance().collection("users").document(uidNow)
//                                    .collection("recurrings").document(id).delete().await()
//                                Toast.makeText(LocalContext.current, "Deleted", Toast.LENGTH_SHORT).show()
//                            } catch (e: Exception) {
//                                Log.e("RecurringList", "Delete failed: ${e.message}", e)
//                                Toast.makeText(LocalContext.current, "Delete failed: ${e.message}", Toast.LENGTH_LONG).show()
//                            }
//                        }
//                    })
//                }
//            }
//        }
//    }
//}
//
//@Composable
//fun RecurringRow(item: Map<String, Any>, onEdit: (String) -> Unit, onDelete: (String) -> Unit) {
//    val id = item["__id"] as? String ?: ""
//    val title = item["title"] as? String ?: "Untitled"
//    val amount = (item["amount"] as? Number)?.toDouble() ?: 0.0
//    val freq = item["recurringFrequency"] as? String ?: item["recurringFreq"] as? String ?: ""
//    val status = item["status"] as? String ?: "active"
//    var showConfirmDelete by remember { mutableStateOf(false) }
//
//    Card(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
//        Row(modifier = Modifier
//            .fillMaxWidth()
//            .padding(12.dp),
//            horizontalArrangement = Arrangement.SpaceBetween
//        ) {
//            Column(Modifier.weight(1f)) {
//                Text(title, style = MaterialTheme.typography.titleMedium)
//                Text("$freq • ₹${String.format(Locale.getDefault(), "%.2f", amount)}", style = MaterialTheme.typography.bodyMedium)
//                Text(status.capitalize(Locale.getDefault()), style = MaterialTheme.typography.bodySmall)
//            }
//            Column {
//                TextButton(onClick = { onEdit(id) }) { Text("Edit") }
//                TextButton(onClick = { showConfirmDelete = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
//            }
//        }
//    }
//
//    if (showConfirmDelete) {
//        AlertDialog(
//            onDismissRequest = { showConfirmDelete = false },
//            title = { Text("Delete recurring?") },
//            text = { Text("This will permanently delete the recurring template. This cannot be undone.") },
//            confirmButton = {
//                TextButton(onClick = {
//                    showConfirmDelete = false
//                    onDelete(id)
//                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
//            },
//            dismissButton = {
//                TextButton(onClick = { showConfirmDelete = false }) { Text("Cancel") }
//            }
//        )
//    }
//}
