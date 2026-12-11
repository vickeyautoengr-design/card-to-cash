package com.cardtocash.core.firebase

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.tasks.await

object FirebaseClient {
    const val REGION = "asia-south1"

    val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    val functions: FirebaseFunctions by lazy { FirebaseFunctions.getInstance(REGION) }

    suspend fun callFunction(name: String, data: Map<String, Any?> = emptyMap()): Any? {
        val result = functions.getHttpsCallable(name).call(data).await()
        return result.getData()
    }
}
