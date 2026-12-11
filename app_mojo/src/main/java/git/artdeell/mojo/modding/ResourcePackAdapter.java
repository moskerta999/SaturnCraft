package git.artdeell.mojo.modding;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import git.artdeell.mojo.R;

public class ResourcePackAdapter extends RecyclerView.Adapter<ResourcePackAdapter.ViewHolder> {
    public interface OnDeleteClickListener {
        void onDeleteClick(ResourcePackItem item);
    }

    private final List<ResourcePackItem> items = new ArrayList<>();
    private final OnDeleteClickListener deleteListener;

    public ResourcePackAdapter(OnDeleteClickListener deleteListener) {
        this.deleteListener = deleteListener;
    }

    public void setItems(List<ResourcePackItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_resource_pack, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ResourcePackItem item = items.get(position);
        holder.titleText.setText(item.name);
        if (item.description != null && !item.description.isEmpty()) {
            holder.descText.setText(item.description);
            holder.descText.setVisibility(View.VISIBLE);
        } else {
            holder.descText.setText(R.string.resourcepack_no_description);
            holder.descText.setVisibility(View.VISIBLE);
        }

        if (item.icon != null) {
            holder.iconView.setImageBitmap(item.icon);
        } else {
            holder.iconView.setImageResource(R.drawable.ic_px_image);
        }

        holder.deleteButton.setOnClickListener(v -> {
            if (deleteListener != null) {
                deleteListener.onDeleteClick(item);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ImageView iconView;
        final TextView titleText;
        final TextView descText;
        final ImageButton deleteButton;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            iconView = itemView.findViewById(R.id.resourcepack_icon);
            titleText = itemView.findViewById(R.id.resourcepack_name);
            descText = itemView.findViewById(R.id.resourcepack_description);
            deleteButton = itemView.findViewById(R.id.resourcepack_delete_button);
        }
    }
}
