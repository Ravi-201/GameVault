package com.example.gamevault

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.io.File

class DashboardActivity : AppCompatActivity() {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private lateinit var gameCountText: TextView
    private lateinit var completedCountText: TextView
    private lateinit var emptyText: TextView
    private lateinit var searchInput: EditText
    private lateinit var gamesRecycler: RecyclerView
    private lateinit var adapter: GameAdapter

    // Every game loaded from Firestore; the adapter shows a filtered copy of it
    private var allGames: List<Game> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dashboard)

        val usernameText = findViewById<TextView>(R.id.usernameText)
        val addGameButton = findViewById<Button>(R.id.addGameButton)
        val logoutButton = findViewById<Button>(R.id.logoutButton)

        gameCountText = findViewById(R.id.gameCountText)
        completedCountText = findViewById(R.id.completedCountText)
        emptyText = findViewById(R.id.emptyText)
        searchInput = findViewById(R.id.searchInput)
        gamesRecycler = findViewById(R.id.gamesRecycler)

        usernameText.text = "Welcome, ${auth.currentUser?.email ?: "Gamer"}!"

        // RecyclerView setup
        adapter = GameAdapter(
            onClick = { game -> openEditScreen(game) },
            onLongClick = { game -> confirmDelete(game) }
        )
        gamesRecycler.layoutManager = LinearLayoutManager(this)
        gamesRecycler.adapter = adapter

        // Live search: filter the list while the user types
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        addGameButton.setOnClickListener {
            startActivity(Intent(this, AddGameActivity::class.java))
        }

        logoutButton.setOnClickListener {
            auth.signOut()
            Toast.makeText(this, "Logged out successfully", Toast.LENGTH_SHORT).show()

            val intent = Intent(this, LoginActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }
    }

    // Reload the list every time we come back (e.g. after saving a game)
    override fun onResume() {
        super.onResume()
        loadGames()
    }

    private fun loadGames() {
        val uid = auth.currentUser?.uid ?: return

        db.collection("users")
            .document(uid)
            .collection("games")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener { snapshot ->
                allGames = snapshot.documents.map { doc ->
                    Game(
                        docId = doc.id,
                        title = doc.getString("title") ?: "",
                        platform = doc.getString("platform") ?: "",
                        genre = doc.getString("genre") ?: "",
                        status = doc.getString("status") ?: "",
                        completion = (doc.getLong("completion") ?: 0L).toInt(),
                        favorite = doc.getBoolean("favorite") ?: false,
                        coverPath = doc.getString("coverPath") ?: ""
                    )
                }

                gameCountText.text = allGames.size.toString()
                completedCountText.text = allGames.count { it.status == "Completed" }.toString()
                applyFilter()
            }
            .addOnFailureListener { e ->
                Toast.makeText(
                    this,
                    "Could not load games: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    // Shows only the games that match the search text (title or genre)
    private fun applyFilter() {
        val query = searchInput.text.toString().trim()

        val filtered = if (query.isEmpty()) {
            allGames
        } else {
            allGames.filter {
                it.title.contains(query, ignoreCase = true) ||
                        it.genre.contains(query, ignoreCase = true)
            }
        }

        adapter.submitList(filtered)

        if (filtered.isEmpty()) {
            emptyText.visibility = View.VISIBLE
            emptyText.text = if (allGames.isEmpty()) {
                "Your collection is empty.\nStart adding your favorite games!"
            } else {
                "No games match your search."
            }
        } else {
            emptyText.visibility = View.GONE
        }
    }

    // Tap a game: open the form in edit mode with the game's data
    private fun openEditScreen(game: Game) {
        val intent = Intent(this, AddGameActivity::class.java)
        intent.putExtra("docId", game.docId)
        intent.putExtra("title", game.title)
        intent.putExtra("platform", game.platform)
        intent.putExtra("genre", game.genre)
        intent.putExtra("status", game.status)
        intent.putExtra("completion", game.completion)
        intent.putExtra("favorite", game.favorite)
        intent.putExtra("coverPath", game.coverPath)
        startActivity(intent)
    }

    // Long-press a game: ask before deleting
    private fun confirmDelete(game: Game) {
        AlertDialog.Builder(this)
            .setTitle("Delete game?")
            .setMessage("Remove \"${game.title}\" from your collection?")
            .setPositiveButton("Delete") { _, _ -> deleteGame(game) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deleteGame(game: Game) {
        val uid = auth.currentUser?.uid ?: return

        db.collection("users")
            .document(uid)
            .collection("games")
            .document(game.docId)
            .delete()
            .addOnSuccessListener {
                // Also remove the cover image file so it doesn't waste storage
                if (game.coverPath.isNotEmpty()) {
                    File(game.coverPath).delete()
                }
                Toast.makeText(this, "Game deleted", Toast.LENGTH_SHORT).show()
                loadGames()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Delete failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }
}