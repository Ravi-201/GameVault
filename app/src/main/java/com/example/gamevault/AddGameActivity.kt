package com.example.gamevault

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File

class AddGameActivity : AppCompatActivity() {

    private lateinit var gameCoverImage: ImageView
    private var selectedImageUri: Uri? = null

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private val galleryLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                selectedImageUri = uri
                gameCoverImage.setImageURI(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_game)

        gameCoverImage = findViewById(R.id.gameCoverImage)

        val headerText = findViewById<TextView>(R.id.headerText)
        val selectCoverButton = findViewById<Button>(R.id.selectCoverButton)
        val gameTitleInput = findViewById<EditText>(R.id.gameTitleInput)
        val genreInput = findViewById<EditText>(R.id.genreInput)
        val platformSpinner = findViewById<Spinner>(R.id.platformSpinner)
        val statusSpinner = findViewById<Spinner>(R.id.statusSpinner)
        val completionSeekBar = findViewById<SeekBar>(R.id.completionSeekBar)
        val completionText = findViewById<TextView>(R.id.completionText)
        val favoriteCheckBox = findViewById<CheckBox>(R.id.favoriteCheckBox)
        val saveGameButton = findViewById<Button>(R.id.saveGameButton)
        val cancelButton = findViewById<Button>(R.id.cancelButton)

        // Platform options
        val platforms = arrayOf(
            "PC", "PlayStation 5", "PlayStation 4",
            "Xbox", "Nintendo Switch", "Mobile"
        )
        val platformAdapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_item, platforms
        )
        platformAdapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )
        platformSpinner.adapter = platformAdapter

        // Status options
        val statuses = arrayOf(
            "Not Started", "Playing", "Completed", "On Hold", "Dropped"
        )
        val statusAdapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_item, statuses
        )
        statusAdapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )
        statusSpinner.adapter = statusAdapter

        // ---- Edit mode: fill the form with the existing game ----
        val editId: String? = intent.getStringExtra("docId")
        val existingCoverPath: String = intent.getStringExtra("coverPath") ?: ""

        if (editId != null) {
            headerText.text = "EDIT GAME"
            saveGameButton.text = "SAVE CHANGES"

            gameTitleInput.setText(intent.getStringExtra("title") ?: "")
            genreInput.setText(intent.getStringExtra("genre") ?: "")

            val platformIndex = platforms.indexOf(intent.getStringExtra("platform"))
            if (platformIndex >= 0) platformSpinner.setSelection(platformIndex)

            val statusIndex = statuses.indexOf(intent.getStringExtra("status"))
            if (statusIndex >= 0) statusSpinner.setSelection(statusIndex)

            val completion = intent.getIntExtra("completion", 0)
            completionSeekBar.progress = completion
            completionText.text = "COMPLETION: $completion%"

            favoriteCheckBox.isChecked = intent.getBooleanExtra("favorite", false)

            if (existingCoverPath.isNotEmpty() && File(existingCoverPath).exists()) {
                val options = BitmapFactory.Options()
                options.inSampleSize = 2
                val bitmap = BitmapFactory.decodeFile(existingCoverPath, options)
                if (bitmap != null) gameCoverImage.setImageBitmap(bitmap)
            }
        }

        // Gallery picker
        selectCoverButton.setOnClickListener {
            galleryLauncher.launch("image/*")
        }

        // Completion percentage
        completionSeekBar.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(
                    seekBar: SeekBar?, progress: Int, fromUser: Boolean
                ) {
                    completionText.text = "COMPLETION: $progress%"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            }
        )

        // Save (add new, or update existing)
        saveGameButton.setOnClickListener {
            val title = gameTitleInput.text.toString().trim()
            val genre = genreInput.text.toString().trim()

            if (title.isEmpty()) {
                gameTitleInput.error = "Please enter a game title"
                return@setOnClickListener
            }

            if (genre.isEmpty()) {
                genreInput.error = "Please enter a genre"
                return@setOnClickListener
            }

            val uid = auth.currentUser?.uid
            if (uid == null) {
                Toast.makeText(this, "You are not logged in", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            saveGameButton.isEnabled = false

            // Keep the old cover unless a new one was picked
            val newUri = selectedImageUri
            val newCoverPath: String? =
                if (newUri != null) copyImageToInternalStorage(newUri) else null
            if (newUri != null && newCoverPath == null) {
                Toast.makeText(
                    this,
                    "Could not read the selected image, keeping the old cover",
                    Toast.LENGTH_SHORT
                ).show()
            }
            val coverPath: String = newCoverPath ?: existingCoverPath

            val game = hashMapOf<String, Any>(
                "title" to title,
                "platform" to platformSpinner.selectedItem.toString(),
                "genre" to genre,
                "status" to statusSpinner.selectedItem.toString(),
                "completion" to completionSeekBar.progress,
                "favorite" to favoriteCheckBox.isChecked,
                "coverPath" to coverPath
            )

            val gamesRef = db.collection("users")
                .document(uid)
                .collection("games")

            val task = if (editId != null) {
                gamesRef.document(editId).update(game)
            } else {
                game["createdAt"] = System.currentTimeMillis()
                gamesRef.add(game)
            }

            task
                .addOnSuccessListener {
                    // Only now is it safe to remove the old cover file
                    if (newCoverPath != null && existingCoverPath.isNotEmpty()) {
                        File(existingCoverPath).delete()
                    }
                    val message = if (editId != null) "Game updated!" else "Game saved!"
                    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                    finish()
                }
                .addOnFailureListener { e ->
                    // Saving failed: remove the new image so it doesn't pile up
                    if (newCoverPath != null) {
                        File(newCoverPath).delete()
                    }
                    saveGameButton.isEnabled = true
                    Toast.makeText(
                        this,
                        "Failed to save: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
        }

        // Cancel button
        cancelButton.setOnClickListener {
            finish()
        }
    }

    // Shrinks the picked image (max 1024px) and saves it in the app's private
    // storage. Returns the saved file path, or null if it fails.
    private fun copyImageToInternalStorage(uri: Uri): String? {
        return try {
            // 1. Read only the image size
            val bounds = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }

            // 2. Pick a sample size so the largest side is about 1024px
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 1024 ||
                bounds.outHeight / (sample * 2) >= 1024
            ) {
                sample *= 2
            }

            // 3. Decode the smaller bitmap
            val options = BitmapFactory.Options()
            options.inSampleSize = sample
            val bitmap = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return null

            // 4. Save it as a compressed JPEG
            val file = File(filesDir, "cover_${System.currentTimeMillis()}.jpg")
            file.outputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output)
            }
            file.absolutePath
        } catch (e: Exception) {
            null
        }
    }
}