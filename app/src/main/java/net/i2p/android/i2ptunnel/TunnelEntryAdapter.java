package net.i2p.android.i2ptunnel;

import android.content.Context;
import android.os.Build;
//import android.support.v4.util.Pair;
import androidx.core.util.Pair;
//import android.support.v4.view.ViewCompat;
import androidx.core.view.ViewCompat;
//import android.support.v7.widget.RecyclerView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.DiffUtil;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import net.i2p.android.router.R;
import net.i2p.android.util.FragmentUtils;

import java.util.ArrayList;
import java.util.List;

/**
 *  Contains the List of TunnelEntries.
 *  There's two of these, one for client tunnels and
 *  one for server tunnels.
 *  Created by the TunnelListFragment.
 */
public class TunnelEntryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private final Context mCtx;
    private final boolean mClientTunnels;
    private final TunnelListFragment.OnTunnelSelectedListener mListener;
    private final FragmentUtils.TwoPaneProvider mTwoPane;
    private List<TunnelEntry> mTunnels;
    private List<Row> rows = new ArrayList<>();

    // TunnelEntry reads a live controller. Snapshot the displayed values before
    // its state changes, or old and new entries will always compare equal.
    private static final class Row {
        final TunnelEntry entry;
        final String name, description, link;
        final int status;

        Row(TunnelEntry entry) {
            this.entry = entry;
            name = entry.getName();
            description = entry.getDescription();
            link = entry.getTunnelLink(false);
            status = entry.getStatus();
        }
    }
    /**
     * The current activated item position. Only used on tablets.
     */
    private int mActivatedPosition = -1;

    public static class SimpleViewHolder extends RecyclerView.ViewHolder {
        public SimpleViewHolder(View itemView) {
            super(itemView);
        }
    }

    public static class TunnelViewHolder extends RecyclerView.ViewHolder {
        public final ImageView status;
        public final TextView name;
        public final TextView description;
        public final TextView interfacePort;

        public TunnelViewHolder(View itemView) {
            super(itemView);

            status = (ImageView) itemView.findViewById(R.id.tunnel_status);
            name = (TextView) itemView.findViewById(R.id.tunnel_name);
            description = (TextView) itemView.findViewById(R.id.tunnel_description);
            interfacePort = (TextView) itemView.findViewById(R.id.tunnel_interface_port);
        }
    }

    public TunnelEntryAdapter(Context context, boolean clientTunnels,
                              TunnelListFragment.OnTunnelSelectedListener listener,
                              FragmentUtils.TwoPaneProvider twoPane) {
        super();
        mCtx = context;
        mClientTunnels = clientTunnels;
        mListener = listener;
        mTwoPane = twoPane;
    }

    public void setTunnels(List<TunnelEntry> tunnels) {
        List<Row> old = rows;
        List<Row> next = new ArrayList<>();
        if (tunnels != null) {
            for (TunnelEntry entry : tunnels)
                next.add(new Row(entry));
        }
        mTunnels = tunnels;
        rows = next;
        if (old.isEmpty() || next.isEmpty()) {
            // The adapter displays one placeholder row for an empty list.
            if (next.isEmpty()) clearActivatedPosition();
            notifyDataSetChanged();
            return;
        }
        DiffUtil.DiffResult changes = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            public int getOldListSize() { return old.size(); }
            public int getNewListSize() { return next.size(); }
            public boolean areItemsTheSame(int i, int j) {
                return old.get(i).entry.getController() == next.get(j).entry.getController();
            }
            public boolean areContentsTheSame(int i, int j) {
                Row a = old.get(i);
                Row b = next.get(j);
                return a.entry.getId() == b.entry.getId() && a.status == b.status &&
                        a.name.equals(b.name) && a.description.equals(b.description) &&
                        a.link.equals(b.link);
            }
        });
        if (mActivatedPosition >= 0 && mActivatedPosition < old.size())
            mActivatedPosition = changes.convertOldPositionToNew(mActivatedPosition);
        changes.dispatchUpdatesTo(this);
    }

    public void addTunnel(TunnelEntry tunnel) {
        List<TunnelEntry> next = mTunnels == null ? new ArrayList<>() : new ArrayList<>(mTunnels);
        next.add(tunnel);
        setTunnels(next);
    }

    public TunnelEntry getTunnel(int position) {
        if (mTunnels == null || position < 0 || position >= mTunnels.size())
            return null;

        return mTunnels.get(position);
    }

    public void setActivatedPosition(int position) {
        mActivatedPosition = position;
    }

    public int getActivatedPosition() {
        return mActivatedPosition;
    }

    public void clearActivatedPosition() {
        mActivatedPosition = -1;
    }

    @Override
    public int getItemViewType(int position) {
        if (mTunnels == null)
            return R.string.router_not_running;
        else if (mTunnels.isEmpty())
            return R.layout.listitem_empty;
        else
            return R.layout.listitem_i2ptunnel;
    }

    // Create new views (invoked by the layout manager)
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        int vt = viewType;
        if (viewType == R.string.router_not_running)
            vt = R.layout.listitem_empty;

        View v = LayoutInflater.from(parent.getContext())
                .inflate(vt, parent, false);
        switch (viewType) {
            case R.layout.listitem_i2ptunnel:
                return new TunnelViewHolder(v);
            default:
                return new SimpleViewHolder(v);
        }
    }

    private void setClipboard(Context context, String text) {
        if(android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.HONEYCOMB) {
            android.text.ClipboardManager clipboard = (android.text.ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setText(text);
        } else {
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            android.content.ClipData clip = android.content.ClipData.newPlainText("Copied Text", text);
            clipboard.setPrimaryClip(clip);
        }
    }

    // Replace the contents of a view (invoked by the layout manager)
    @Override
    public void onBindViewHolder(RecyclerView.ViewHolder holder, final int position) {
        switch (holder.getItemViewType()) {
            case R.string.router_not_running:
                ((TextView) holder.itemView).setText(
                        mCtx.getString(R.string.i2ptunnel_not_initialized));
                break;

            case R.layout.listitem_empty:
                ((TextView) holder.itemView).setText(mClientTunnels ?
                        R.string.no_configured_client_tunnels :
                        R.string.no_configured_server_tunnels);
                break;

            case R.layout.listitem_i2ptunnel:
                final TunnelViewHolder tvh = (TunnelViewHolder) holder;
                final Row row = rows.get(position);
                final TunnelEntry tunnel = row.entry;

                tvh.status.setImageDrawable(tunnel.getStatusIcon(row.status));
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.JELLY_BEAN)
                    tvh.status.setBackgroundDrawable(tunnel.getStatusBackground(row.status));
                else
                    tvh.status.setBackground(tunnel.getStatusBackground(row.status));
                ViewCompat.setTransitionName(tvh.status,
                        "status" + tunnel.getId());

                tvh.name.setText(row.name);
                tvh.description.setText(row.description);
                tvh.interfacePort.setText(row.link);

                tvh.itemView.setSelected(mTwoPane.isTwoPane() && position == mActivatedPosition);
                tvh.itemView.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        int current = tvh.getBindingAdapterPosition();
                        if (current == RecyclerView.NO_POSITION) return;
                        int oldPosition = mActivatedPosition;
                        mActivatedPosition = current;
                        if (oldPosition >= 0 && oldPosition < getItemCount())
                            notifyItemChanged(oldPosition);
                        notifyItemChanged(current);
                        Pair<View, String> statusPair = Pair.create(
                                (View)tvh.status,
                                ViewCompat.getTransitionName(tvh.status));
                        Pair<View, String>[] pairs = new Pair[]{ statusPair};
                        mListener.onTunnelSelected(tunnel.getId(), pairs);
                        view.invalidate();
                    }
                });
                tvh.itemView.setOnLongClickListener(new View.OnLongClickListener() {
                    //@Override
                    public boolean onLongClick(View view) {
                        setClipboard(mCtx, tunnel.getDestHashBase32());
                        Toast clipboardMessage = Toast.makeText(mCtx, R.string.copied_base32_system_notification_title, Toast. LENGTH_LONG);
                        clipboardMessage.setGravity(Gravity.TOP, 0, 0); //optional
                        clipboardMessage.show();
                        view.invalidate();
                        return true;

                    }
                });
                break;

            default:
                break;
        }

    }

    // Return the size of the dataset (invoked by the layout manager)
    @Override
    public int getItemCount() {
        if (mTunnels == null || mTunnels.isEmpty())
            return 1;

        return mTunnels.size();
    }
}
