package net.i2p.android.router.addressbook;

import android.content.Context;
import androidx.annotation.NonNull;
//import android.support.v7.widget.RecyclerView;
import androidx.recyclerview.widget.AsyncListDiffer;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;
import java.util.Collections;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import net.i2p.android.router.R;
import net.i2p.android.util.AlphanumericHeaderAdapter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AddressEntryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> implements
        AlphanumericHeaderAdapter.SortedAdapter {
    // Stable for the adapter lifetime, including while a search hides a row.
    private final Map<String, Long> hostIds = new HashMap<>();
    private Context mCtx;
    private AddressbookFragment.OnAddressSelectedListener mListener;
    // Include the placeholder in the diff so transitions to/from one row
    // produce valid RecyclerView insert/remove positions.
    private static final AddressEntry STOPPED = new AddressEntry("", null);
    private static final AddressEntry EMPTY = new AddressEntry("", null);
    private final AsyncListDiffer<AddressEntry> rows = new AsyncListDiffer<>(this,
            new DiffUtil.ItemCallback<AddressEntry>() {
                @Override
                public boolean areItemsTheSame(AddressEntry a, AddressEntry b) {
                    if (a == STOPPED || a == EMPTY || b == STOPPED || b == EMPTY)
                        return a == b;
                    return a.getHostName().equals(b.getHostName());
                }

                @Override
                public boolean areContentsTheSame(AddressEntry a, AddressEntry b) {
                    // Empty-state text can depend on the active search.
                    return a != EMPTY && java.util.Objects.equals(a.getDestination(), b.getDestination());
                }
            });

    public static class SimpleViewHolder extends RecyclerView.ViewHolder {
        public SimpleViewHolder(View itemView) {
            super(itemView);
        }
    }

    public static class AddressViewHolder extends RecyclerView.ViewHolder {
        public TextView hostName;

        public AddressViewHolder(View itemView) {
            super(itemView);

            hostName = (TextView) itemView.findViewById(R.id.host_name);
        }
    }

    public AddressEntryAdapter(Context context,
                               AddressbookFragment.OnAddressSelectedListener listener) {
        super();
        mCtx = context;
        mListener = listener;
        setHasStableIds(true); // Required by StickyHeadersBuilder.
        rows.submitList(Collections.singletonList(STOPPED));
    }

    public void setAddresses(List<AddressEntry> addresses) {
        setAddresses(addresses, null);
    }

    void setAddresses(List<AddressEntry> addresses, Runnable committed) {
        if (addresses == null || addresses.isEmpty())
            rows.submitList(Collections.singletonList(addresses == null ? STOPPED : EMPTY), committed);
        else
            rows.submitList(addresses, committed);
    }

    public AddressEntry getAddress(int position) {
        List<AddressEntry> current = rows.getCurrentList();
        if (position < 0 || position >= current.size())
            return null;
        AddressEntry entry = current.get(position);
        return entry == STOPPED || entry == EMPTY ? null : entry;
    }

    @NonNull
    @Override
    public String getSortString(int position) {
        AddressEntry address = getAddress(position);
        if (address == null)
            return "";

        return address.getHostName();
    }

    @Override
    public int getItemViewType(int position) {
        AddressEntry entry = rows.getCurrentList().get(position);
        if (entry == STOPPED)
            return R.string.router_not_running;
        else if (entry == EMPTY)
            return R.layout.listitem_empty;
        else
            return R.layout.listitem_address;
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
            case R.layout.listitem_address:
                return new AddressViewHolder(v);
            default:
                return new SimpleViewHolder(v);
        }
    }

    // Replace the contents of a view (invoked by the layout manager)
    @Override
    public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
        switch (holder.getItemViewType()) {
            case R.string.router_not_running:
                ((TextView) holder.itemView).setText(
                        mCtx.getString(R.string.router_not_running));
                break;

            case R.layout.listitem_empty:
                ((TextView) holder.itemView).setText(
                        mCtx.getString(R.string.addressbook_is_empty));
                break;

            case R.layout.listitem_address:
                final AddressEntry address = getAddress(position);
                AddressViewHolder avh = (AddressViewHolder) holder;
                avh.hostName.setText(address.getHostName());

                avh.itemView.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        mListener.onAddressSelected(address.getHostName());
                    }
                });
                break;

            default:
                break;
        }
    }

    @Override
    public long getItemId(int position) {
        AddressEntry entry = rows.getCurrentList().get(position);
        if (entry == STOPPED) return -2;
        if (entry == EMPTY) return -3;
        String host = entry.getHostName();
        Long id = hostIds.get(host);
        if (id == null) {
            id = (long) hostIds.size();
            hostIds.put(host, id);
        }
        return id;
    }

    // Return the size of the dataset (invoked by the layout manager)
    @Override
    public int getItemCount() {
        return rows.getCurrentList().size();
    }
}
