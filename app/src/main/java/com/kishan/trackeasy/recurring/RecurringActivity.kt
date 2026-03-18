//package com.kishan.trackeasy.recurring
//
//import android.content.Intent
//import android.os.Bundle
//import androidx.activity.ComponentActivity
//import androidx.activity.compose.setContent
//import androidx.compose.foundation.layout.*
//import androidx.compose.material3.Button
//import androidx.compose.material3.Text
//import androidx.compose.material3.Card
//import androidx.compose.material3.MaterialTheme
//import androidx.compose.runtime.*
//import androidx.compose.ui.Alignment
//import androidx.compose.ui.Modifier
//import androidx.compose.ui.unit.dp
//import com.kishan.trackeasy.ui.theme.TrackEasyTheme
//
//class RecurringActivity : ComponentActivity() {
//    override fun onCreate(savedInstanceState: Bundle?) {
//        super.onCreate(savedInstanceState)
//        setContent {
//            TrackEasyTheme {
//                RecurringEntryScreen(
//                    onCreate = {
//                        startActivity(Intent(this, AddRecurringActivity::class.java))
//                    },
//                    onView = {
//                        startActivity(Intent(this, RecurringListActivity::class.java))
//                    }
//                )
//            }
//        }
//    }
//}
//
//@Composable
//fun RecurringEntryScreen(onCreate: () -> Unit, onView: () -> Unit) {
//    Column(
//        modifier = Modifier
//            .fillMaxSize()
//            .padding(20.dp),
//        verticalArrangement = Arrangement.Center,
//        horizontalAlignment = Alignment.CenterHorizontally
//    ) {
//        Card(
//            modifier = Modifier
//                .fillMaxWidth()
//                .height(120.dp)
//                .padding(bottom = 12.dp),
//            shape = MaterialTheme.shapes.medium
//        ) {
//            Box(contentAlignment = Alignment.Center) {
//                Column(horizontalAlignment = Alignment.CenterHorizontally) {
//                    Text("Create Recurring", style = MaterialTheme.typography.titleLarge)
//                    Spacer(modifier = Modifier.height(8.dp))
//                    Button(onClick = onCreate) { Text("Create") }
//                }
//            }
//        }
//
//        Card(
//            modifier = Modifier
//                .fillMaxWidth()
//                .height(120.dp),
//            shape = MaterialTheme.shapes.medium
//        ) {
//            Box(contentAlignment = Alignment.Center) {
//                Column(horizontalAlignment = Alignment.CenterHorizontally) {
//                    Text("View Your Recurrings", style = MaterialTheme.typography.titleLarge)
//                    Spacer(modifier = Modifier.height(8.dp))
//                    Button(onClick = onView) { Text("View") }
//                }
//            }
//        }
//    }
//}
