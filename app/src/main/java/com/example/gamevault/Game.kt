package com.example.gamevault

// One game in the user's collection (a document in Firestore: users/{uid}/games/{docId})
data class Game(
    val docId: String,
    val title: String,
    val platform: String,
    val genre: String,
    val status: String,
    val completion: Int,
    val favorite: Boolean,
    val coverPath: String
)