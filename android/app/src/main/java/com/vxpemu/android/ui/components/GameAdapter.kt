package com.vxpemu.android.ui.components

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.vxpemu.android.R
import com.vxpemu.android.data.GameEntry

class GameAdapter(
    private val onGameClick: (GameEntry) -> Unit,
) : ListAdapter<GameEntry, GameAdapter.GameViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GameViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_game, parent, false)
        return GameViewHolder(view)
    }

    override fun onBindViewHolder(holder: GameViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class GameViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val card = view as MaterialCardView
        private val icon = view.findViewById<ImageView>(R.id.game_icon)
        private val title = view.findViewById<TextView>(R.id.game_title)
        private val subtitle = view.findViewById<TextView>(R.id.game_subtitle)

        init {
            card.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) onGameClick(getItem(position))
            }
        }

        fun bind(game: GameEntry) {
            title.text = game.displayName
            subtitle.text = game.subtitle
            if (game.icon != null) icon.setImageBitmap(game.icon)
            else icon.setImageResource(R.drawable.ic_game_placeholder)
            card.contentDescription = "${game.displayName}. ${game.subtitle}"
        }
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<GameEntry>() {
            override fun areItemsTheSame(oldItem: GameEntry, newItem: GameEntry): Boolean = oldItem.key == newItem.key
            override fun areContentsTheSame(oldItem: GameEntry, newItem: GameEntry): Boolean = oldItem == newItem
        }
    }
}
