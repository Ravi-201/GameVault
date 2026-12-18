package com.example.gamevault

import android.graphics.BitmapFactory
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.io.File

// Shows the list of games on the dashboard using a RecyclerView.
class GameAdapter(
    private val onClick: (Game) -> Unit,
    private val onLongClick: (Game) -> Unit
) : RecyclerView.Adapter<GameAdapter.GameViewHolder>() {

    private var games: List<Game> = emptyList()

    fun submitList(newGames: List<Game>) {
        games = newGames
        notifyDataSetChanged()
    }

    class GameViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cover: ImageView = view.findViewById(R.id.coverImage)
        val title: TextView = view.findViewById(R.id.titleText)
        val info: TextView = view.findViewById(R.id.infoText)
        val status: TextView = view.findViewById(R.id.statusText)
        val progress: ProgressBar = view.findViewById(R.id.completionBar)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GameViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_game, parent, false)
        return GameViewHolder(view)
    }

    override fun getItemCount(): Int = games.size

    override fun onBindViewHolder(holder: GameViewHolder, position: Int) {
        val game = games[position]

        holder.title.text = if (game.favorite) "\u2605 ${game.title}" else game.title
        holder.info.text = "${game.platform}  \u2022  ${game.genre}"
        holder.status.text = "${game.status}  \u2022  ${game.completion}%"
        holder.progress.progress = game.completion

        // Cover image (scaled down so the list stays light on memory)
        var loaded = false
        if (game.coverPath.isNotEmpty() && File(game.coverPath).exists()) {
            val options = BitmapFactory.Options()
            options.inSampleSize = 4
            val bitmap = BitmapFactory.decodeFile(game.coverPath, options)
            if (bitmap != null) {
                holder.cover.setImageBitmap(bitmap)
                loaded = true
            }
        }
        if (!loaded) {
            holder.cover.setImageResource(android.R.drawable.ic_menu_gallery)
        }

        holder.itemView.setOnClickListener { onClick(game) }
        holder.itemView.setOnLongClickListener {
            onLongClick(game)
            true
        }
    }
}