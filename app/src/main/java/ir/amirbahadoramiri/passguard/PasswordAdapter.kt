package ir.amirbahadoramiri.passguard

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView

class PasswordAdapter(
    private val onCopy: (PasswordEntry) -> Unit,
    private val onDelete: (PasswordEntry) -> Unit,
    private val onEdit: (PasswordEntry) -> Unit
) : RecyclerView.Adapter<PasswordAdapter.ViewHolder>() {

    private val items = mutableListOf<PasswordEntry>()
    private val revealed = mutableSetOf<Long>()

    fun submit(list: List<PasswordEntry>) {
        items.clear()
        items.addAll(list)
        revealed.retainAll(list.map { it.id }.toSet())
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_password, parent, false)
        return ViewHolder(view)
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val isRevealed = item.id in revealed
        val context = holder.itemView.context

        holder.label.text = item.label
        holder.password.text = if (isRevealed) {
            CryptoHelper.decrypt(item.password).ifEmpty { context.getString(R.string.decrypt_failed) }
        } else {
            MASK
        }
        holder.password.textDirection = if (isRevealed) View.TEXT_DIRECTION_LTR else View.TEXT_DIRECTION_RTL
        holder.eye.setImageResource(
            if (isRevealed) R.drawable.ic_visibility_off else R.drawable.ic_visibility
        )
        holder.eye.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(
                context,
                if (isRevealed) R.color.chakra_teal_solid else R.color.chakra_fg_subtle
            )
        )
        holder.eye.contentDescription = context.getString(
            if (isRevealed) R.string.hide_password else R.string.show_password
        )

        holder.eye.setOnClickListener {
            if (!revealed.remove(item.id)) revealed.add(item.id)
            notifyItemChanged(holder.bindingAdapterPosition)
        }
        holder.copy.setOnClickListener { onCopy(item) }
        holder.edit.setOnClickListener { onEdit(item) }
        holder.delete.setOnClickListener { onDelete(item) }
    }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val label: TextView = view.findViewById(R.id.itemLabel)
        val password: TextView = view.findViewById(R.id.itemPassword)
        val eye: ImageButton = view.findViewById(R.id.itemEye)
        val copy: ImageButton = view.findViewById(R.id.itemCopy)
        val edit: ImageButton = view.findViewById(R.id.itemEdit)
        val delete: ImageButton = view.findViewById(R.id.itemDelete)
    }

    private companion object {
        const val MASK = "••••••••••••"
    }
}
